package com.najim.android.auth

import com.najim.android.network.DiscoveryState

/** Recover only a failed, credential-free GET, on the same selected Wi-Fi and
 * protocol. Never use this wrapper for login/logout mutations or automatically
 * switch portal contracts after an unavailable or malformed response. */
internal object GatewayReadRecovery {
    fun read(selected: DiscoveryState.Ready, current: () -> DiscoveryState,
             fetch: () -> ExchangeResult, pause: (Long) -> Unit = { Thread.sleep(it) }): ExchangeResult {
        if (current() != selected) return ExchangeResult.NetworkChanged
        val first = fetch()
        if (current() != selected || first == ExchangeResult.NetworkChanged)
            return ExchangeResult.NetworkChanged
        if (first != ExchangeResult.TransportFailure) return first
        try { pause(350L) } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            return ExchangeResult.NetworkChanged
        }
        if (current() != selected) return ExchangeResult.NetworkChanged
        val second = fetch()
        return if (current() == selected) second else ExchangeResult.NetworkChanged
    }
}
