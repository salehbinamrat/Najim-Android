package com.najim.android.auth

import com.najim.android.network.DiscoveryState

/** Selects a known portal contract, never changes protocol or repeats a credential POST. */
internal class GatewayLoginCoordinator(
    private val readCallback: (DiscoveryState.Ready) -> ExchangeResult,
    private val submitCallback: (DiscoveryState.Ready, Preparation.Ready) -> ExchangeResult,
    private val readChallenge: (DiscoveryState.Ready) -> ExchangeResult,
    private val readTraditional: (DiscoveryState.Ready, GatewayPage) -> ExchangeResult,
    private val submitTraditional: (DiscoveryState.Ready, Preparation.Ready) -> ExchangeResult,
    private val current: () -> DiscoveryState,
    private val protocol: LoginProtocol,
    private val consent: Boolean,
    private val pause: (Long) -> Unit = { Thread.sleep(it) },
    private val nowMillis: () -> Long = { System.nanoTime() / 1_000_000L }
) {
    fun login(selected: DiscoveryState.Ready, username: String, password: String?): GatewayLoginResult {
        val gate = LoginSubmissionGate()
        val callback = NajmCallbackFlow(readCallback, { network, request ->
            gate.submit { submitCallback(network, request) }
        }, current, protocol, consent, pause, nowMillis, readChallenge)
        callback.login(selected, username, password)?.let { return it }
        // A future change to the callback path must not enable fallback after a POST.
        if (gate.attempted) return GatewayLoginResult.SESSION_UNVERIFIED
        return GatewayLoginFlow(readTraditional, { network, request ->
            gate.submit { submitTraditional(network, request) }
        }, current, protocol, consent, pause, nowMillis).login(selected, username, password)
    }
}
