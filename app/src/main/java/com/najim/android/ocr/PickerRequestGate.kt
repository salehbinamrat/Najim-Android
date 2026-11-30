package com.najim.android.ocr

/** One outstanding system picker callback. Cancellation revokes the result but
 * does not free the callback slot until the original picker returns.
 * Owner thread only; never persisted.
 */
internal class PickerRequestGate {
    private var pending = false
    private var valid = false

    fun begin(): Boolean {
        if (pending) return false
        pending = true
        valid = true
        return true
    }

    fun invalidate() { valid = false }

    fun complete(): Boolean {
        if (!pending) return false
        val accepted = valid
        pending = false
        valid = false
        return accepted
    }
}
