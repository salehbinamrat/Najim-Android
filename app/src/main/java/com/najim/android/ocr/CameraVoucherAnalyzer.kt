package com.najim.android.ocr

import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

/**
 * CameraX worker copies only admitted frames and releases the ImageProxy before main-thread
 * recognition. The gate remains occupied until the result is processed or discarded.
 * Recognizer and stability state are main-thread owned; close() is main-thread only.
 */
internal class CameraVoucherAnalyzer(
    mode: ScanMode,
    private val publish: (RecognitionResult) -> Unit
) : ImageAnalysis.Analyzer, AutoCloseable {
    private val main = Handler(Looper.getMainLooper())
    private val recognizer = LocalVoucherRecognizer(mode)
    private val gate = FrameGate()
    private val stability = ScanStability()

    override fun analyze(image: ImageProxy) {
        if (!gate.tryStart(SystemClock.elapsedRealtime())) {
            closeRejected(image)
            return
        }
        val lease = cameraFrames.acquire()
        if (lease == null) {
            try { closeRejected(image) } finally { gate.finish() }
            return
        }
        var rotation = 0
        var quality = FrameLighting.UNKNOWN
        var imageReleased = true
        val bitmap = try {
            rotation = image.imageInfo.rotationDegrees
            require(ScanFramePolicy.accepts(image.width, image.height, rotation))
            if (gate.mayPublish()) {
                quality = lighting(image)
                if (quality == FrameLighting.TOO_DARK || quality == FrameLighting.TOO_BRIGHT) null
                else if (gate.mayPublish()) image.toBitmap() else null
            } else null
        } catch (_: RuntimeException) {
            null
        } finally {
            // A failed close must not strand the process-wide image lease.
            try { image.close() } catch (_: RuntimeException) { imageReleased = false }
        }
        if (!imageReleased) {
            bitmap?.recycle()
            if (!main.post { complete(RecognitionResult.Failed, lease) }) finish(lease)
            return
        }
        if (!gate.mayPublish()) {
            bitmap?.recycle()
            finish(lease)
            return
        }
        if (!main.post { recognizeCopied(bitmap, rotation, quality, lease) }) {
            bitmap?.recycle()
            finish(lease)
        }
    }

    private fun closeRejected(image: ImageProxy) {
        // No bitmap or shared lease belongs to this rejected frame.
        // A provider close failure must not escape the analyzer callback.
        try { image.close() } catch (_: RuntimeException) { }
    }

    private fun lighting(image: ImageProxy): FrameLighting = try {
        if (image.format != ImageFormat.YUV_420_888) FrameLighting.UNKNOWN
        else {
            val plane = image.planes.firstOrNull()
            if (plane == null) FrameLighting.UNKNOWN
            else FrameLightingPolicy.evaluate(plane.buffer, image.width, image.height,
                plane.rowStride, plane.pixelStride)
        }
    } catch (_: RuntimeException) {
        FrameLighting.UNKNOWN
    }

    private fun recognizeCopied(bitmap: Bitmap?, rotation: Int, quality: FrameLighting,
                                lease: FrameLeasePool.Lease) {
        if (!gate.mayPublish()) {
            bitmap?.recycle()
            finish(lease)
            return
        }
        if (quality == FrameLighting.TOO_DARK || quality == FrameLighting.TOO_BRIGHT) {
            bitmap?.recycle()
            complete(RecognitionResult.Lighting(quality), lease)
            return
        }
        if (bitmap == null) {
            complete(RecognitionResult.Failed, lease)
            return
        }
        val input = try {
            InputImage.fromBitmap(bitmap, rotation)
        } catch (_: RuntimeException) {
            bitmap.recycle()
            complete(RecognitionResult.Failed, lease)
            return
        }
        recognizer.recognize(input) { result ->
            bitmap.recycle()
            complete(result, lease)
        }
    }

    private fun finish(lease: FrameLeasePool.Lease) {
        cameraFrames.release(lease)
        gate.finish()
    }

    private fun complete(result: RecognitionResult, lease: FrameLeasePool.Lease) {
        try {
            if (!gate.mayPublish()) return
            val stable = if (result is RecognitionResult.Read) {
                RecognitionResult.Read(stability.accept(result.suggestion))
            } else {
                stability.reset()
                result
            }
            if (stable is RecognitionResult.Read && stable.suggestion is ScanSuggestion.Candidate) {
                gate.stop()
            }
            publish(stable)
        } finally {
            finish(lease)
        }
    }

    override fun close() {
        gate.stop()
        stability.reset()
        recognizer.close()
    }

    companion object {
        // One process-owned serial camera callback executor. CameraX KEEP_ONLY_LATEST
        // controls frame backpressure; no application-owned frame queue.
        val frameWorker = Executors.newSingleThreadExecutor()
        private val cameraFrames = RecognitionImageBudget.pool
    }
}
