package com.najim.android.auth

import com.najim.android.network.DiscoveryState
import com.najim.android.network.NetworkActionScope
import org.junit.Assert.*
import org.junit.Test

class DiagnosticActionScopeTest {
    private val wifi = DiscoveryState.Ready(7L, "10.0.0.1")
    private val scope = NetworkActionScope(wifi, 3)
    private val result = LoginAttemptState.Finished(GatewayLoginResult.ROUTER_RADIUS_TIMEOUT)

    @Test fun exactDisplayedResultCanCopy() {
        assertTrue(DiagnosticActionScope.permits(scope, wifi, 3, true, result, result))
    }

    @Test fun equalButNewAttemptCannotCopyOldReport() {
        val other = LoginAttemptState.Finished(result.result)
        assertEquals(result, other)
        assertFalse(DiagnosticActionScope.permits(scope, wifi, 3, true, result, other))
    }

    @Test fun networkOrGenerationOrBackgroundRevokesCopy() {
        assertFalse(DiagnosticActionScope.permits(scope, wifi.copy(networkId = 8L), 3, true, result, result))
        assertFalse(DiagnosticActionScope.permits(scope, wifi, 4, true, result, result))
        assertFalse(DiagnosticActionScope.permits(scope, wifi, 3, false, result, result))
    }

    @Test fun replacedStatusSnapshotCannotCopyOldDiagnostics() {
        val old = SessionViewState.Snapshot(SessionStatus.Unknown, true)
        val next = SessionViewState.Snapshot(SessionStatus.Unknown, true)
        assertFalse(DiagnosticActionScope.permits(scope, wifi, 3, true, old, next))
    }
}
