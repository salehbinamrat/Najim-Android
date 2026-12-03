package com.najim.android.auth

import com.najim.android.network.DiscoveryState

/** Pin the status contract that established the preflight identity for one logout.
 * Never use a different contract to confirm the result of a state-changing request.
 */
internal class SessionLogoutCoordinator(
    private val readCallback: (DiscoveryState.Ready) -> ExchangeResult,
    private val readTraditional: (DiscoveryState.Ready, GatewayPage) -> ExchangeResult,
    private val logoutCallback: (DiscoveryState.Ready) -> ExchangeResult,
    private val logoutTraditional: (DiscoveryState.Ready) -> ExchangeResult,
    private val current: () -> DiscoveryState,
    private val protocol: LoginProtocol,
    private val consent: Boolean
) {
    private enum class Contract { CALLBACK, TRADITIONAL }

    fun logout(selected: DiscoveryState.Ready, expectedAccount: String): LogoutResult {
        if (protocol.requiresConsent && !consent) return LogoutResult.CONSENT_REQUIRED
        var contract: Contract? = null
        val gate = LoginSubmissionGate()
        val traditional = SessionStatusFlow({ network, page ->
            if (gate.attempted) readTraditional(network, page)
            else GatewayReadRecovery.read(network, current, { readTraditional(network, page) })
        }, current, protocol, consent)
        fun callbackStatus(network: DiscoveryState.Ready, allowSelection: Boolean): SessionStatus {
            if (current() != network) return SessionStatus.NetworkChanged
            val reply = if (gate.attempted) readCallback(network)
                else GatewayReadRecovery.read(network, current, { readCallback(network) })
            if (current() != network || reply == ExchangeResult.NetworkChanged)
                return SessionStatus.NetworkChanged
            val parsed = NajmCallback.status(reply, protocol.requiresConsent)
            if (current() != network) return SessionStatus.NetworkChanged
            if (parsed != null) {
                if (allowSelection) contract = Contract.CALLBACK
                return parsed
            }
            if (allowSelection && NajmCallback.allowsTraditionalFallback(reply)) {
                contract = Contract.TRADITIONAL
                return traditional.refresh(network)
            }
            return if (reply is ExchangeResult.Received) SessionStatus.Unknown else SessionStatus.Unavailable
        }
        return SessionLogoutFlow(
            status = { network ->
                when (contract) {
                    Contract.CALLBACK -> callbackStatus(network, false)
                    Contract.TRADITIONAL -> traditional.refresh(network)
                    null -> callbackStatus(network, true)
                }
            },
            submit = { network ->
                gate.submit {
                    when (contract) {
                        Contract.CALLBACK -> logoutCallback(network)
                        Contract.TRADITIONAL -> logoutTraditional(network)
                        null -> ExchangeResult.UnsupportedEndpoint
                    }
                }
            },
            current = current,
            legacy = protocol.requiresConsent,
            consent = consent
        ).logout(selected, expectedAccount)
    }
}
