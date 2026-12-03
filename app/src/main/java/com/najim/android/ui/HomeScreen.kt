package com.najim.android.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.najim.android.R
import com.najim.android.auth.SessionViewState
import com.najim.android.network.DiscoveryState

@Composable
internal fun HomeScreen(network: DiscoveryState, refreshNetwork: () -> Unit,
                        session: SessionViewState, enabled: Boolean, navigationEnabled: Boolean,
                        refreshSession: (Boolean, Boolean) -> Boolean, clearSession: () -> Unit,
                        logoutSession: (SessionViewState.Snapshot, Boolean) -> Boolean,
                        readSessionAloud: (SessionViewState.Snapshot) -> Boolean,
                        diagnostics: List<com.najim.android.auth.GatewayDiagnostic>,
                        foreground: Boolean, poll: (SessionViewState.Snapshot) -> Boolean,
                        allowDiagnosticCopy: (SessionViewState.Snapshot, List<com.najim.android.auth.GatewayDiagnostic>) -> Boolean,
                        openLogin: () -> Unit) {
    val showLogin = HotspotHomePolicy.showLogin(session)
    // A hotspot starts with its main action, not technical gateway diagnostics.
    if (showLogin) Button(onClick = openLogin, enabled = navigationEnabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(stringResource(R.string.hotspot_login_action))
    }
    SessionCard(network, session, enabled = enabled,
        refresh = refreshSession, clear = clearSession, logout = logoutSession,
        readAloud = readSessionAloud, diagnostics = diagnostics, foreground = foreground, poll = poll,
        allowDiagnosticCopy = allowDiagnosticCopy)
    NetworkCard(network, enabled, refreshNetwork)
}

@Composable
private fun NetworkCard(network: DiscoveryState, enabled: Boolean, refresh: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.network_title), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium)
            val message = when (network) {
                DiscoveryState.NoWifi -> R.string.network_no_wifi
                DiscoveryState.AmbiguousWifi -> R.string.network_ambiguous
                DiscoveryState.NoGateway -> R.string.network_no_gateway
                DiscoveryState.AmbiguousGateway -> R.string.network_ambiguous_gateway
                DiscoveryState.VpnBlocked -> R.string.network_vpn_blocked
                DiscoveryState.Unavailable -> R.string.network_unavailable
                is DiscoveryState.Ready -> R.string.network_gateway
            }
            Text(stringResource(message), style = MaterialTheme.typography.titleMedium)
            if (network is DiscoveryState.Ready) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(network.gateway, style = MaterialTheme.typography.headlineSmall)
                }
                Text(stringResource(R.string.network_not_authenticated))
            }
            OutlinedButton(onClick = refresh, enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.network_refresh))
            }
        }
    }
}
