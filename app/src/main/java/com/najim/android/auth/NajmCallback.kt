package com.najim.android.auth

import com.najim.android.domain.VoucherInput
import com.najim.android.network.DiscoveryState
import java.net.URLDecoder

/** Narrow contract from Najmhotspot status.html/login.html, not general JSON or JavaScript. */
internal object NajmCallback {
    // The reference emits a flat object of string values, URL-escaped identity/error.
    // Reject duplicate fields, malformed escapes, trailing content and other shapes.
    private val member = Regex("""[ \t\r\n]*"([a-z_]+)"[ \t\r\n]*:[ \t\r\n]*(?:"([^"\\\x00-\x1f]*)"|(true|false|0|[1-9][0-9]{0,18}))[ \t\r\n]*([,}])""")

    private val numericMetrics = setOf("bytes_in", "bytes_out", "remain_bytes_total",
        "uptime", "session_time_left", "remain_bytes_in", "remain_bytes_out")

    private fun fields(response: ExchangeResult, codes: Set<Int>, challenge: Boolean = false,
                       statusMetrics: Boolean = false): Map<String, String>? {
        val received = response as? ExchangeResult.Received ?: return null
        if (received.statusCode !in codes || received.body.isEmpty() ||
            received.body.size > GatewayTransport.MAX_RESPONSE_BYTES) return null
        val text = (PortalText.decode(received.body) ?: return null).removePrefix("\uFEFF").trim()
        if (!text.startsWith("{") || '\uFFFD' in text) return null
        val values = linkedMapOf<String, String>()
        var cursor = 1
        repeat(16) {
            val match = member.matchAt(text, cursor) ?: return null
            val key = match.groupValues[1]
            val primitive = match.groups[3]?.value
            if (challenge && key == "enabled") {
                if (primitive !in setOf("true", "false")) return null
            } else if (primitive != null) {
                val valid = if (key == "logged_in") primitive in setOf("true", "false", "1", "0")
                    else statusMetrics && key in numericMetrics && primitive.all { it in '0'..'9' }
                if (!valid) return null
            }
            if (values.put(key, primitive ?: match.groupValues[2]) != null) return null
            cursor = match.range.last + 1
            if (match.groupValues[4] == "}") return values.takeIf { cursor == text.length }
        }
        return null
    }

    private fun decode(value: String): String? = try {
        URLDecoder.decode(value, "UTF-8").takeUnless { '\uFFFD' in it }
    } catch (_: IllegalArgumentException) { null }

    private fun loggedIn(value: String?): Boolean? = when (value?.lowercase(java.util.Locale.ROOT)) {
        "yes", "true", "1" -> true
        "no", "false", "0" -> false
        else -> null
    }

    fun chapChallenge(response: ExchangeResult): ChapChallenge? {
        val data = fields(response, setOf(200), challenge = true) ?: return null
        if (data.keys != setOf("action", "enabled", "id", "challenge") ||
            data["action"] != "onChapChallenge" || data["enabled"] != "true") return null
        val id = ChapCallbackBytes.decode(data.getValue("id"), 1) ?: return null
        val bytes = ChapCallbackBytes.decode(data.getValue("challenge"), 16) ?: return null
        return ChapChallenge(id.single().toInt() and 255, bytes)
    }

    fun status(response: ExchangeResult, legacy: Boolean): SessionStatus? {
        val data = fields(response, setOf(200), statusMetrics = true) ?: return null
        if (data["action"] != "onStatusQuery") return null
        if (loggedIn(data["logged_in"]) == false) {
            return if (data["username"].isNullOrEmpty()) SessionStatus.LoggedOut else SessionStatus.Unknown
        }
        if (loggedIn(data["logged_in"]) != true) return SessionStatus.Unknown
        val user = data["username"]?.let(::decode) ?: return SessionStatus.Unknown
        if (VoucherInput.validate(user).error != null || VoucherInput.normalize(user) != user)
            return SessionStatus.Unknown
        fun amount(key: String) = data[key]?.let(StatusFields::parseAmount)
        fun time(key: String) = data[key]?.let(StatusFields::parseDuration)
        return SessionStatus.Active(PortalPage.AccountStatus(user, SessionMetrics(
            uploaded = amount("bytes_in"), downloaded = amount("bytes_out"),
            remainingTotal = amount("remain_bytes_total"),
            remainingUpload = amount("remain_bytes_in"), remainingDownload = amount("remain_bytes_out"),
            uptimeSeconds = time("uptime"),
            timeLeftSeconds = time("session_time_left")?.takeIf { it > 0L },
            remainingTotalUnlimited = data["remain_bytes_total"]?.let(StatusFields::explicitUnlimited) == true,
            timeLeftUnlimited = data["session_time_left"]?.let(StatusFields::explicitUnlimited) == true
        )), legacy)
    }

    /** Only ordinary HTML/redirect or explicit unsupported endpoint may select
     * the traditional parser. A damaged callback or failed exchange is not evidence
     * that the callback contract is absent.
     */
    fun allowsTraditionalFallback(response: ExchangeResult): Boolean {
        val received = response as? ExchangeResult.Received ?: return false
        if (received.statusCode in setOf(301, 302, 303, 307, 308, 404, 405)) return true
        if (received.statusCode != 200 || received.body.isEmpty() ||
            received.body.size > GatewayTransport.MAX_RESPONSE_BYTES) return false
        val text = (PortalText.decode(received.body) ?: return false).removePrefix("\uFEFF").trimStart()
        return text.startsWith("<") && '\uFFFD' !in text
    }

    fun rejection(response: ExchangeResult): GatewayLoginResult? {
        val data = fields(response, setOf(200, 400, 401, 403)) ?: return null
        if (data["action"] != "onLoginError") return null
        // A contradictory error envelope is never positive evidence.
        if (loggedIn(data["logged_in"]) != false) return GatewayLoginResult.REQUEST_REJECTED
        val originalText = data["error_orig"].orEmpty().let(::decode)
            ?: return GatewayLoginResult.REQUEST_REJECTED
        if (RouterErrorParser.isExplicitGenericRejection(originalText))
            return GatewayLoginResult.REQUEST_REJECTED
        val original = RouterErrorParser.classifyExplicit(originalText)
        val translated = data["error"].orEmpty().let(::decode)
            ?.let(RouterErrorParser::classifyExplicit) ?: GatewayLoginResult.REQUEST_REJECTED
        // Reference considers both fields. Prefer a recognized original reason,
        // but allow an explicit translation when original is unrecognized.
        return if (original != GatewayLoginResult.REQUEST_REJECTED) original else translated
    }

    fun acknowledged(response: ExchangeResult): Boolean {
        val data = fields(response, setOf(200)) ?: return false
        return when (data["action"]) {
            "onLoginStart" -> loggedIn(data["logged_in"]) != null
            "onLoggedIn" -> loggedIn(data["logged_in"]) == true
            else -> false
        }
    }
}

/** Null means the callback contract was not recognized BEFORE any credential POST. */
internal class NajmCallbackFlow(
    private val read: (DiscoveryState.Ready) -> ExchangeResult,
    private val submit: (DiscoveryState.Ready, Preparation.Ready) -> ExchangeResult,
    private val current: () -> DiscoveryState,
    private val protocol: LoginProtocol,
    private val consent: Boolean,
    private val pause: (Long) -> Unit = { Thread.sleep(it) },
    private val nowMillis: () -> Long = { System.nanoTime() / 1_000_000L },
    private val readChallenge: ((DiscoveryState.Ready) -> ExchangeResult)? = null
) {
    fun login(selected: DiscoveryState.Ready, username: String, password: String?): GatewayLoginResult? {
        val invalid = LoginRequest.validateInput(selected, current(), username, password, protocol, consent)
        if (invalid != null) return when (invalid) {
            PreparationError.NETWORK_CHANGED -> GatewayLoginResult.NETWORK_CHANGED
            PreparationError.INSECURE_HTTP_NOT_APPROVED -> GatewayLoginResult.INSECURE_HTTP_NOT_APPROVED
            else -> GatewayLoginResult.INVALID_INPUT
        }
        val baseline = PortalPreflightRead.callback(selected, current, read, pause, nowMillis)
        if (current() != selected || baseline == ExchangeResult.NetworkChanged) return GatewayLoginResult.NETWORK_CHANGED
        val initialStatus = NajmCallback.status(baseline, protocol.requiresConsent)
        if (current() != selected) return GatewayLoginResult.NETWORK_CHANGED
        when (initialStatus) {
            null -> return when {
                NajmCallback.allowsTraditionalFallback(baseline) -> null
                baseline !is ExchangeResult.Received -> GatewayLoginResult.TRANSPORT_UNAVAILABLE
                else -> GatewayLoginResult.BASELINE_UNKNOWN
            }
            is SessionStatus.Active -> return GatewayLoginResult.ALREADY_CONNECTED
            SessionStatus.LoggedOut -> Unit
            else -> return GatewayLoginResult.BASELINE_UNKNOWN
        }
        val challenge = if (protocol == LoginProtocol.HTTP_CHAP) {
            val fetch = readChallenge ?: return GatewayLoginResult.UNSUPPORTED_PORTAL
            val response = fetch(selected)
            if (current() != selected || response == ExchangeResult.NetworkChanged)
                return GatewayLoginResult.NETWORK_CHANGED
            if (response !is ExchangeResult.Received) return GatewayLoginResult.TRANSPORT_UNAVAILABLE
            NajmCallback.chapChallenge(response) ?: return GatewayLoginResult.UNSUPPORTED_PORTAL
        } else null
        val prepared = LoginRequest.prepare(selected, current(), username, password, protocol, consent, challenge)
        if (prepared !is Preparation.Ready) return GatewayLoginResult.NETWORK_CHANGED
        // CHAP must send a digest even for an empty password; PAP omits absent passwords.
        val request = if (password == null && protocol != LoginProtocol.HTTP_CHAP)
            Preparation.Ready(prepared.networkId, prepared.endpoint,
                prepared.formBody.substringBefore("&password="), protocol) else prepared
        val posted = submit(selected, request)
        if (current() != selected) return GatewayLoginResult.SESSION_UNVERIFIED
        NajmCallback.rejection(posted)?.let {
            return if (current() == selected) it else GatewayLoginResult.SESSION_UNVERIFIED
        }
        // Never POST again. An ambiguous 2xx/3xx response or lost reply may
        // follow a successful login. Independent matching status is still required.
        if (!LoginPostPolicy.canVerify(posted)) return GatewayLoginResult.SESSION_UNVERIFIED
        val started = nowMillis()
        // Allow delayed RouterOS accounting and transient read failures, but never
        // retry the credential POST. The deadline is cooperative, not a socket timer.
        for (delay in listOf(0L, 400L, 950L, 1500L, 2000L)) {
            if (current() != selected || nowMillis() - started + delay >= CONFIRM_BUDGET_MS)
                return GatewayLoginResult.SESSION_UNVERIFIED
            if (delay > 0) try { pause(delay) } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return GatewayLoginResult.SESSION_UNVERIFIED
            }
            if (current() != selected || nowMillis() - started >= CONFIRM_BUDGET_MS)
                return GatewayLoginResult.SESSION_UNVERIFIED
            val response = read(selected)
            val observed = NajmCallback.status(response, protocol.requiresConsent)
            if (current() != selected || response == ExchangeResult.NetworkChanged ||
                nowMillis() - started >= CONFIRM_BUDGET_MS) return GatewayLoginResult.SESSION_UNVERIFIED
            if (response == ExchangeResult.TransportFailure) continue
            when (observed) {
                is SessionStatus.Active -> return if (observed.account.username != VoucherInput.normalize(username))
                    GatewayLoginResult.ACCOUNT_MISMATCH
                else if (protocol.requiresConsent) GatewayLoginResult.LEGACY_MATCHING_SESSION
                else GatewayLoginResult.MATCHING_SESSION
                SessionStatus.LoggedOut -> Unit
                else -> return GatewayLoginResult.SESSION_UNVERIFIED
            }
        }
        return GatewayLoginResult.SESSION_UNVERIFIED
    }

    private companion object {
        const val CONFIRM_BUDGET_MS = 18_000L
    }
}
