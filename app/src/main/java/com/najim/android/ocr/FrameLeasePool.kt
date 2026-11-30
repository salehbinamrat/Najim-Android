package com.najim.android.ocr

import java.util.concurrent.atomic.AtomicReference

/** One image-processing allocation across scanner generations, including a closing scanner.
 * An obsolete release cannot clear a newer lease.
 */
internal class FrameLeasePool {
    class Lease internal constructor()
    private val owner = AtomicReference<Lease?>(null)

    fun acquire(): Lease? {
        val lease = Lease()
        return if (owner.compareAndSet(null, lease)) lease else null
    }

    fun release(lease: Lease) {
        owner.compareAndSet(lease, null)
    }
}

/** Shared across camera and gallery, including Activity recreation. */
internal object RecognitionImageBudget {
    val pool = FrameLeasePool()
}
