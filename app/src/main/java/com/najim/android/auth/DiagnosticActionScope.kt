package com.najim.android.auth

import com.najim.android.network.DiscoveryState
import com.najim.android.network.NetworkActionScope

/** A copy action belongs to the exact displayed result, not merely equal contents. */
internal object DiagnosticActionScope {
    fun permits(scope: NetworkActionScope, current: DiscoveryState, generation: Int,
                foreground: Boolean, expected: Any, actual: Any): Boolean =
        expected === actual && scope.permits(current, generation, foreground)
}
