package com.najim.android.auth

/** Localized guidance is chosen by typed outcome, never by raw router text. */
internal enum class LoginSupportAction {
    CHECK_INPUT, RESELECT_NETWORK, REVIEW_HTTP_CONSENT, CHECK_SESSION,
    CHECK_PORTAL, CONTACT_SUPPORT, CHECK_CONNECTION, CHECK_ALLOWANCE,
    CHECK_VALIDITY, CHECK_OTHER_DEVICE, CHECK_DEVICE_POLICY, WAIT_FOR_SERVER,
    CHECK_PROFILE, NO_ACTION
}

/** Safe support envelope: excludes credentials, account, IP, network identity,
 * timestamps, raw response, selected protocol and device identifiers.
 * Reports the last classified outcome only, not a root-cause diagnosis.
 */
internal class LoginSupportReport private constructor(val result: GatewayLoginResult,
                                                       val action: LoginSupportAction) {
    fun copyText(): String = "NAJIM-LOGIN/1\nresult=" + result.name + "\naction=" + action.name

    companion object {
        fun from(result: GatewayLoginResult): LoginSupportReport {
            val action = when (result) {
                GatewayLoginResult.INVALID_INPUT,
                GatewayLoginResult.ROUTER_USER_NOT_FOUND,
                GatewayLoginResult.ROUTER_INVALID_PASSWORD,
                GatewayLoginResult.ROUTER_INVALID_CREDENTIALS -> LoginSupportAction.CHECK_INPUT
                GatewayLoginResult.NETWORK_CHANGED -> LoginSupportAction.RESELECT_NETWORK
                GatewayLoginResult.INSECURE_HTTP_NOT_APPROVED -> LoginSupportAction.REVIEW_HTTP_CONSENT
                GatewayLoginResult.ALREADY_CONNECTED, GatewayLoginResult.ACCOUNT_MISMATCH,
                GatewayLoginResult.BASELINE_UNKNOWN, GatewayLoginResult.SESSION_UNVERIFIED ->
                    LoginSupportAction.CHECK_SESSION
                GatewayLoginResult.UNSUPPORTED_PORTAL -> LoginSupportAction.CHECK_PORTAL
                GatewayLoginResult.REQUEST_REJECTED -> LoginSupportAction.CONTACT_SUPPORT
                GatewayLoginResult.TRANSPORT_UNAVAILABLE -> LoginSupportAction.CHECK_CONNECTION
                GatewayLoginResult.ROUTER_DATA_LIMIT, GatewayLoginResult.ROUTER_TIME_LIMIT ->
                    LoginSupportAction.CHECK_ALLOWANCE
                GatewayLoginResult.ROUTER_ACCOUNT_EXPIRED -> LoginSupportAction.CHECK_VALIDITY
                GatewayLoginResult.ROUTER_SESSION_LIMIT, GatewayLoginResult.ROUTER_ALREADY_LOGGED_IN ->
                    LoginSupportAction.CHECK_OTHER_DEVICE
                GatewayLoginResult.ROUTER_DEVICE_RESTRICTED -> LoginSupportAction.CHECK_DEVICE_POLICY
                GatewayLoginResult.ROUTER_RADIUS_TIMEOUT -> LoginSupportAction.WAIT_FOR_SERVER
                GatewayLoginResult.ROUTER_NO_VALID_PROFILE -> LoginSupportAction.CHECK_PROFILE
                GatewayLoginResult.MATCHING_SESSION, GatewayLoginResult.LEGACY_MATCHING_SESSION ->
                    LoginSupportAction.NO_ACTION
            }
            return LoginSupportReport(result, action)
        }
    }
}
