package com.najim.android.storage

import java.util.concurrent.CountDownLatch
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class StorageWorkerTest {
    @Test fun boundedWorkerRejectsOverflowAndCompletesAcceptedWorkInOrder() {
        val worker = StorageWorker.create()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val completed = CountDownLatch(StorageWorker.MAX_QUEUED)
        val order = mutableListOf<Int>()
        try {
            worker.execute {
                entered.countDown()
                release.await(10, TimeUnit.SECONDS)
            }
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            repeat(StorageWorker.MAX_QUEUED) { index ->
                worker.execute {
                    order.add(index)
                    completed.countDown()
                }
            }
            assertEquals(0, worker.queue.remainingCapacity())
            try {
                worker.execute { error("overflow must not execute") }
                fail("expected rejection")
            } catch (_: RejectedExecutionException) {}
            release.countDown()
            assertTrue(completed.await(5, TimeUnit.SECONDS))
            assertEquals((0 until StorageWorker.MAX_QUEUED).toList(), order)
        } finally {
            release.countDown()
            worker.shutdownNow()
        }
    }
}
