package com.najim.android.storage

import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** One process-wide FIFO storage worker, bounded across Activity recreations.
 * Never run disk work on the caller thread and never silently discard accepted work.
 * Controllers translate rejection into visible failure.
 */
internal object StorageWorker {
    const val MAX_QUEUED = 4

    fun create(): ThreadPoolExecutor = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS,
        ArrayBlockingQueue<Runnable>(MAX_QUEUED),
        ThreadPoolExecutor.AbortPolicy()
    )
}
