package com.najim.android.ocr

import org.junit.Assert.*
import org.junit.Test

class FrameLeasePoolTest {
    @Test fun newScannerWaitsForOldFrameToDrain() {
        val pool = FrameLeasePool()
        val old = requireNotNull(pool.acquire())
        assertNull(pool.acquire())
        pool.release(old)
        val next = requireNotNull(pool.acquire())
        pool.release(old)
        assertNull(pool.acquire())
        pool.release(next)
        assertNotNull(pool.acquire())
    }

    @Test fun unrelatedLeaseCannotReleaseActiveFrame() {
        val pool = FrameLeasePool()
        val other = FrameLeasePool()
        val current = requireNotNull(pool.acquire())
        pool.release(requireNotNull(other.acquire()))
        assertNull(pool.acquire())
        pool.release(current)
        assertNotNull(pool.acquire())
    }

    @Test fun concurrentCameraSessionsAdmitOneLease() {
        val pool = FrameLeasePool()
        val executor = java.util.concurrent.Executors.newFixedThreadPool(4)
        try {
            val results = List(12) {
                executor.submit(java.util.concurrent.Callable { pool.acquire() })
            }.map { it.get(5, java.util.concurrent.TimeUnit.SECONDS) }
            assertEquals(1, results.count { it != null })
            pool.release(requireNotNull(results.first { it != null }))
            assertNotNull(pool.acquire())
        } finally {
            executor.shutdownNow()
        }
    }

    @Test fun sharedImageBudgetSerializesCameraAndGalleryUntilRelease() {
        val pool = RecognitionImageBudget.pool
        val camera = requireNotNull(pool.acquire())
        try {
            assertNull(pool.acquire())
        } finally { pool.release(camera) }
        val gallery = requireNotNull(pool.acquire())
        try {
            pool.release(camera)
            assertNull(pool.acquire())
        } finally { pool.release(gallery) }
        val next = requireNotNull(pool.acquire())
        pool.release(next)
    }
}
