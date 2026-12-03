package com.najim.android.auth

import com.najim.android.network.DiscoveryState

/**
 * One bounded recovery read before a mutation, inspired by the portal's own
 * repeated status queries. Never call for a login/logout submission, CHAP
 * challenge or post-submission confirmation. No protocol/endpoint switching.
 */
internal object PortalPreflightRead {
    fun callback(
        selected: DiscoveryState.Ready,
        current: () -> DiscoveryState,
        read: (DiscoveryState.Ready) -> ExchangeResult,
        pause: (Long) -> Unit = { Thread.sleep(it) },
        nowMillis: () -> Long = { System.nanoTime() / 1_000_000L }
    ): ExchangeResult {
        if (current() != selected) return ExchangeResult.NetworkChanged
        val started = nowMillis()
        val first = read(selected)
        if (current() != selected || first == ExchangeResult.NetworkChanged)
            return ExchangeResult.NetworkChanged
        if (first != ExchangeResult.TransportFailure) return first
        // A fast failure may be transient. Do not double a full socket timeout.
        if (nowMillis() - started >= 2_000L) return first
        try {
            pause(300L)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            return ExchangeResult.NetworkChanged
        }
        if (current() != selected) return ExchangeResult.NetworkChanged
        if (nowMillis() - started >= 2_000L) return first
        val second = read(selected)
        return if (current() != selected) ExchangeResult.NetworkChanged else second
    }
}
