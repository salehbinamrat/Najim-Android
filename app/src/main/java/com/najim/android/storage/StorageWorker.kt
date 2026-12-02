package com.najim.android.storage

import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Single process-wide storage lane across Activity recreation.
 * Reject overload instead of running I/O on the caller or retaining unlimited old owners.
 */
internal object StorageWorker {
    const val MAX_QUEUED = 8

    fun create(): ThreadPoolExecutor = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS,
        ArrayBlockingQueue<Runnable>(MAX_QUEUED),
        ThreadPoolExecutor.AbortPolicy()
    )
}
