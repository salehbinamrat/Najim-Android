package com.najim.android.feedback

/** Candidates must be prefiltered to installed offline Arabic voices by the caller.
 * A provider rejection or exception must not prevent trying the next eligible voice.
 * Activation must include verification of the actual active voice.
 */
internal object LocalVoiceSelection {
    fun <T> activate(candidates: List<T>, selectAndVerify: (T) -> Boolean): Boolean {
        for (candidate in candidates) {
            if (runCatching { selectAndVerify(candidate) }.getOrDefault(false)) return true
        }
        return false
    }
}
