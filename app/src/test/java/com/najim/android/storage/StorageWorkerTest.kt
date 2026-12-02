package com.najim.android.storage

import java.util.concurrent.CountDownLatch
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class StorageWorkerTest {
    @Test fun storageLaneIsSerialBoundedAndRejectsWithoutCallerExecution() {
        val worker = StorageWorker.create()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val drained = CountDownLatch(StorageWorker.MAX_QUEUED)
        try {
            assertEquals(1, worker.corePoolSize)
            assertEquals(1, worker.maximumPoolSize)
            assertTrue(worker.rejectedExecutionHandler is ThreadPoolExecutor.AbortPolicy)
            assertEquals(StorageWorker.MAX_QUEUED, worker.queue.remainingCapacity())
            worker.execute {
                entered.countDown()
                release.await()
            }
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            repeat(StorageWorker.MAX_QUEUED) { worker.execute { drained.countDown() } }
            assertEquals(StorageWorker.MAX_QUEUED, worker.queue.size)
            assertThrows(RejectedExecutionException::class.java) {
                worker.execute { error("overload must not execute on caller") }
            }
            release.countDown()
            assertTrue(drained.await(5, TimeUnit.SECONDS))
        } finally {
            release.countDown()
            worker.shutdownNow()
            assertTrue(worker.awaitTermination(5, TimeUnit.SECONDS))
        }
    }
}
