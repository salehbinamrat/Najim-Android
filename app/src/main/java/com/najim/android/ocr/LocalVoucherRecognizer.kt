package com.najim.android.ocr

import android.os.Looper
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors

internal sealed interface RecognitionResult {
    data object Busy : RecognitionResult
    data object Failed : RecognitionResult
    data object Closed : RecognitionResult
    data class Lighting(val quality: FrameLighting) : RecognitionResult
    class Read(val suggestion: ScanSuggestion) : RecognitionResult {
        override fun toString() = "RecognitionResult.Read(redacted)"
    }
}

/**
 * On-device OCR (bundled in Full, Play services model in Lite) or bundled QR recognition. Owner calls and completion use the main thread;
 * bounded candidate extraction runs on a separate serial worker.
 * Caller owns image lifetime and must release it in onFinished, even after close().
 * No camera permission, disk persistence, remote request or auto-login here.
 */
internal class LocalVoucherRecognizer(
    mode: ScanMode, private val bounds: ScanBounds = ScanBounds()
) : AutoCloseable {
    // Lite devices may lack a usable Play services implementation. Keep manual
    // entry/QR usable and report recognition failure, not an Activity crash.
    private val textReader = if (mode == ScanMode.OCR) {
        try { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
        catch (_: RuntimeException) { null }
    } else null
    private val qrReader = if (mode == ScanMode.QR) {
        try {
            BarcodeScanning.getClient(
                BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
            )
        } catch (_: RuntimeException) { null }
    } else null

    private fun process(image: InputImage): Task<ScanSuggestion> {
        val text = textReader
        return if (text != null) text.process(image).continueWith(candidateWorker) { task ->
            val lines = ArrayList<String>()
            for (block in task.result.textBlocks) {
                for (line in block.lines) {
                    val value = line.text
                    if (lines.size == 256 || value.length > 512) return@continueWith ScanSuggestion.Ambiguous
                    lines.add(value)
                }
            }
            VoucherCandidates.extract(lines, bounds)
        } else requireNotNull(qrReader).process(image).continueWith(candidateWorker) { task ->
            val codes = task.result
            if (codes.size > 16) ScanSuggestion.Ambiguous
            else QrVoucherPolicy.extract(codes.map { barcode ->
                if (barcode.format == Barcode.FORMAT_QR_CODE) barcode.rawValue else null
            }, bounds)
        }
    }

    private fun closeEngine() {
        // A provider close failure cannot skip the caller's bitmap/lease cleanup.
        try { textReader?.close() } catch (_: RuntimeException) { }
        try { qrReader?.close() } catch (_: RuntimeException) { }
    }
    private var inFlight = false
    private var closed = false

    fun recognize(image: InputImage, onFinished: (RecognitionResult) -> Unit) {
        checkMainThread()
        if (closed) {
            onFinished(RecognitionResult.Closed)
            return
        }
        if (inFlight) {
            onFinished(RecognitionResult.Busy)
            return
        }
        inFlight = true
        val task = try {
            process(image)
        } catch (_: RuntimeException) {
            finish(RecognitionResult.Failed, onFinished)
            return
        }
        task.addOnCompleteListener { completed ->
            val result = if (closed) RecognitionResult.Closed
                else if (!completed.isSuccessful) RecognitionResult.Failed
                else try {
                    RecognitionResult.Read(completed.result)
                } catch (_: RuntimeException) {
                    RecognitionResult.Failed
                }
            finish(result, onFinished)
        }
    }

    private fun finish(result: RecognitionResult, callback: (RecognitionResult) -> Unit) {
        inFlight = false
        try {
            if (closed) closeEngine()
        } finally {
            callback(result)
        }
    }

    override fun close() {
        checkMainThread()
        if (closed) return
        closed = true
        if (!inFlight) closeEngine()
    }

    companion object {
        private val candidateWorker = Executors.newSingleThreadExecutor()
    }

    private fun checkMainThread() {
        check(Looper.myLooper() == Looper.getMainLooper()) { "OCR owner must use the main thread" }
    }
}
