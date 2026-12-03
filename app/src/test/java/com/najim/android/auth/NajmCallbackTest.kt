package com.najim.android.auth

import com.najim.android.network.DiscoveryState
import org.junit.Assert.*
import org.junit.Test

class NajmCallbackTest {
    private val wifi = DiscoveryState.Ready(7L, "10.0.0.1")
    private fun reply(json: String, code: Int = 200) = ExchangeResult.Received(code, json.toByteArray())
    private val out = reply("""{"logged_in":"no","action":"onStatusQuery"}""")
    private val ack = reply("""{"logged_in":"no","action":"onLoginStart"}""")
    private fun active(user: String = "0012") = reply("""{"logged_in":"yes","username":"$user","bytes_in":"123","bytes_out":"456","remain_bytes_total":"1024","session_time_left":"01:02:03","uptime":"5m","action":"onStatusQuery"}""")

    @Test fun actualTemplateFieldsAndExactIdentity() {
        val status = NajmCallback.status(active("00%31%32"), true) as SessionStatus.Active
        assertEquals("0012", status.account.username)
        assertEquals(123L, status.account.metrics.uploaded?.exactBytes)
        assertEquals(456L, status.account.metrics.downloaded?.exactBytes)
        assertEquals(1024L, status.account.metrics.remainingTotal?.exactBytes)
        assertEquals(3723L, status.account.metrics.timeLeftSeconds)
        assertEquals(300L, status.account.metrics.uptimeSeconds)
        assertTrue(status.legacy)
    }

    @Test fun malformedOrDuplicateJsonCannotConfirm() {
        for (json in listOf("""{"logged_in":"yes","username":"0012","action":"onStatusQuery","logged_in":"no"}""",
            """{"logged_in":"yes","username":"0012","action":"onStatusQuery"} extra""",
            """{"logged_in":"yes","username":"0012","action":"onLoggedIn"}"""))
            assertNull(NajmCallback.status(reply(json), true))
        for (user in listOf("00%ZZ12", "00%E2%80%8B12", "00+12", "00%FF12"))
            assertEquals(SessionStatus.Unknown, NajmCallback.status(active(user), true))
    }

    @Test fun usernameOnlyAndPasswordModesUseSinglePostAndIndependentConfirmation() {
        for (password in listOf(null, "pass")) {
            val reads = ArrayDeque(listOf(out, out, active()))
            var posts = 0
            val flow = NajmCallbackFlow({ reads.removeFirst() }, { _, request ->
                posts++
                assertEquals(if (password == null) "username=0012" else "username=0012&password=pass", request.formBody)
                ack
            }, { wifi }, LoginProtocol.HTTP_PAP, true, {})
            assertEquals(GatewayLoginResult.LEGACY_MATCHING_SESSION, flow.login(wifi, "0012", password))
            assertEquals(1, posts)
            assertTrue(reads.isEmpty())
        }
    }

    @Test fun activeSessionNeverPosts() {
        val flow = NajmCallbackFlow({ active() }, { _, _ -> error("must not post") }, { wifi },
            LoginProtocol.HTTP_PAP, true)
        assertEquals(GatewayLoginResult.ALREADY_CONNECTED, flow.login(wifi, "0012", null))
    }

    @Test fun wrongAccountAndLostResponseNeverConfirmOrRetry() {
        for (post in listOf(ack, ExchangeResult.TransportFailure)) {
            var posts = 0
            var reads = 0
            val flow = NajmCallbackFlow({ if (++reads == 1) out else active("other") },
                { _, _ -> posts++; post }, { wifi }, LoginProtocol.HTTP_PAP, true, {})
            assertEquals(GatewayLoginResult.ACCOUNT_MISMATCH,
                flow.login(wifi, "0012", null))
            assertEquals(1, posts)
        }
    }

    @Test fun originalErrorPreferredOverTranslatedError() {
        val error = reply("""{"logged_in":"no","error_orig":"RADIUS%20timeout","error":"account%20expired","action":"onLoginError"}""", 403)
        assertEquals(GatewayLoginResult.ROUTER_RADIUS_TIMEOUT, NajmCallback.rejection(error))
    }

    @Test fun noHttpConsentOrChapPlaintextSubmission() {
        val blocked = NajmCallbackFlow({ error("must not read") }, { _, _ -> error("must not post") },
            { wifi }, LoginProtocol.HTTP_PAP, false)
        assertEquals(GatewayLoginResult.INSECURE_HTTP_NOT_APPROVED, blocked.login(wifi, "0012", null))
        val chap = NajmCallbackFlow({ out }, { _, _ -> error("must not post") }, { wifi }, LoginProtocol.HTTP_CHAP, true)
        assertEquals(GatewayLoginResult.UNSUPPORTED_PORTAL, chap.login(wifi, "0012", null))
    }

    @Test fun htmlFallsBackOnlyBeforePostAndNetworkChangeStops() {
        val fallback = NajmCallbackFlow({ reply("<html>ordinary portal</html>") },
            { _, _ -> error("must not post") }, { wifi }, LoginProtocol.HTTP_PAP, true)
        assertNull(fallback.login(wifi, "0012", null))
        var current: DiscoveryState = wifi
        val changed = NajmCallbackFlow({ current = wifi.copy(networkId = 8); out },
            { _, _ -> error("must not post") }, { current }, LoginProtocol.HTTP_PAP, true)
        assertEquals(GatewayLoginResult.NETWORK_CHANGED, changed.login(wifi, "0012", null))
    }
    @Test fun malformedCallbackOrTransportFailureDoesNotFallBackToHtmlLogin() {
        val cases = listOf(
            reply("""{"logged_in":"no","action":"onStatusQuery","logged_in":"yes"}"""),
            reply("OK"), reply("""{"action":"onLoginStart","logged_in":"no"}"""),
            ExchangeResult.TransportFailure, ExchangeResult.ResponseTooLarge
        )
        for (response in cases) {
            val flow = NajmCallbackFlow({ response }, { _, _ -> error("must not post") },
                { wifi }, LoginProtocol.HTTP_PAP, true)
            assertFalse(NajmCallback.allowsTraditionalFallback(response))
            assertNotNull(flow.login(wifi, "0012", null))
        }
        assertTrue(NajmCallback.allowsTraditionalFallback(reply("<html>ordinary</html>")))
        assertTrue(NajmCallback.allowsTraditionalFallback(reply("", 404)))
    }

    @Test fun delayedStatusAndTransientReadFailureAllowOnlyReadRetries() {
        val reads = ArrayDeque(listOf(out, out, ExchangeResult.TransportFailure, out, out, active()))
        var posts = 0
        var time = 0L
        val flow = NajmCallbackFlow({ reads.removeFirst() }, { _, _ -> posts++; ack },
            { wifi }, LoginProtocol.HTTP_PAP, true, { time += it }, { time })
        assertEquals(GatewayLoginResult.LEGACY_MATCHING_SESSION, flow.login(wifi, "0012", null))
        assertEquals(1, posts)
        assertTrue(reads.isEmpty())
    }

    @Test fun confirmationBudgetDiscardsLateMatchingResponse() {
        var reads = 0
        var time = 0L
        val flow = NajmCallbackFlow({
            if (++reads == 1) out else { time = 18_000L; active() }
        }, { _, _ -> ack }, { wifi }, LoginProtocol.HTTP_PAP, true, {}, { time })
        assertEquals(GatewayLoginResult.SESSION_UNVERIFIED, flow.login(wifi, "0012", null))
        assertEquals(2, reads)
    }

    @Test fun changedNetworkDuringConfirmationDelayPreventsNextRead() {
        var current: DiscoveryState = wifi
        var reads = 0
        val flow = NajmCallbackFlow({ reads++; out }, { _, _ -> ack }, { current },
            LoginProtocol.HTTP_PAP, true, { current = wifi.copy(networkId = 8) })
        assertEquals(GatewayLoginResult.SESSION_UNVERIFIED, flow.login(wifi, "0012", null))
        assertEquals(2, reads)
    }

    @Test fun repeatedNegativeStatusStopsAtFiveReadsWithoutResending() {
        var reads = 0
        var posts = 0
        val flow = NajmCallbackFlow({ reads++; out }, { _, _ -> posts++; ack },
            { wifi }, LoginProtocol.HTTP_PAP, true, {})
        assertEquals(GatewayLoginResult.SESSION_UNVERIFIED, flow.login(wifi, "0012", null))
        assertEquals(6, reads)
        assertEquals(1, posts)
    }
    @Test fun uploadedPortalClockFormatsAndStatusFields() {
        val response = reply("""{"logged_in":"yes","username":"0012","bytes_in":"0","bytes_out":"456","remain_bytes_total":"1024","session_time_left":"1:2:3","uptime":"5:9","action":"onStatusQuery"}""")
        val status = NajmCallback.status(response, true) as SessionStatus.Active
        assertEquals(3723L, status.account.metrics.timeLeftSeconds)
        assertEquals(309L, status.account.metrics.uptimeSeconds)
        assertEquals(0L, status.account.metrics.uploaded?.exactBytes)
    }
    @Test fun uploadedPortalAcceptsEquivalentLoginFlagsButNotUnknownValues() {
        for (flag in listOf("\"yes\"", "\"YES\"", "\"true\"", "true", "1", "\"1\"")) {
            val result = NajmCallback.status(reply("""{"logged_in":$flag,"username":"0012","action":"onStatusQuery"}"""), true)
            assertTrue(result is SessionStatus.Active)
        }
        for (flag in listOf("\"no\"", "\"false\"", "false", "0", "\"0\"")) {
            assertEquals(SessionStatus.LoggedOut, NajmCallback.status(reply("""{"logged_in":$flag,"action":"onStatusQuery"}"""), true))
        }
        assertEquals(SessionStatus.Unknown, NajmCallback.status(reply("""{"logged_in":"maybe","action":"onStatusQuery"}"""), true))
        assertNull(NajmCallback.status(reply("""{"logged_in":true,"username":1,"action":"onStatusQuery"}"""), true))
    }

    @Test fun ambiguousPostResponseStillRequiresIndependentMatchingStatus() {
        for (response in listOf(reply("<html>redirect</html>"), reply("", 302), ExchangeResult.TransportFailure)) {
            val reads = ArrayDeque(listOf(out, active()))
            var posts = 0
            val flow = NajmCallbackFlow({ reads.removeFirst() }, { _, _ -> posts++; response },
                { wifi }, LoginProtocol.HTTP_PAP, true, {})
            assertEquals(GatewayLoginResult.LEGACY_MATCHING_SESSION, flow.login(wifi, "0012", null))
            assertEquals(1, posts)
            assertTrue(reads.isEmpty())
        }
    }

    @Test fun explicitRejectionIsNotOverriddenBySubsequentStatus() {
        var reads = 0
        val flow = NajmCallbackFlow({ reads++; out },
            { _, _ -> reply("""{"logged_in":"no","error_orig":"invalid%20password","action":"onLoginError"}""", 403) },
            { wifi }, LoginProtocol.HTTP_PAP, true, {})
        assertEquals(GatewayLoginResult.ROUTER_INVALID_PASSWORD, flow.login(wifi, "0012", "wrong"))
        assertEquals(1, reads)
    }
    @Test fun recognizedTranslatedErrorWhenOriginalIsUnknown() {
        val response = reply("""{"logged_in":"no","action":"onLoginError","error_orig":"unrecognized","error":"radius%20timeout"}""", 403)
        assertEquals(GatewayLoginResult.ROUTER_RADIUS_TIMEOUT, NajmCallback.rejection(response))
    }

    @Test fun integerJsonCountersRemainExactAndKeepLeadingZeroIdentity() {
        val status = NajmCallback.status(reply("""{"action":"onStatusQuery","logged_in":true,"username":"0012","bytes_in":0,"bytes_out":9007199254740993,"remain_bytes_total":123,"uptime":61,"session_time_left":0}"""), true) as SessionStatus.Active
        assertEquals("0012", status.account.username)
        assertEquals(0L, status.account.metrics.uploaded?.exactBytes)
        assertEquals(9007199254740993L, status.account.metrics.downloaded?.exactBytes)
        assertEquals(123L, status.account.metrics.remainingTotal?.exactBytes)
        assertEquals(61L, status.account.metrics.uptimeSeconds)
        assertNull(status.account.metrics.timeLeftSeconds)
    }

    @Test fun overflowCounterDoesNotInventValueOrDiscardValidIdentity() {
        val status = NajmCallback.status(reply("""{"action":"onStatusQuery","logged_in":true,"username":"0012","bytes_in":9223372036854775808,"bytes_out":1}"""), false) as SessionStatus.Active
        assertNull(status.account.metrics.uploaded)
        assertEquals(1L, status.account.metrics.downloaded?.exactBytes)
        assertEquals("0012", status.account.username)
    }

    @Test fun numericPrimitivesRestrictedToKnownCountersAndLoginFlags() {
        for (json in listOf(
            """{"action":"onStatusQuery","logged_in":true,"username":12}""",
            """{"action":"onStatusQuery","logged_in":2,"username":"0012"}""",
            """{"action":"onStatusQuery","logged_in":true,"username":"0012","bytes_in":true}""",
            """{"action":"onStatusQuery","logged_in":true,"username":"0012","bytes_in":01}""",
            """{"action":"onStatusQuery","logged_in":true,"username":"0012","bytes_in":1.5}""",
            """{"action":"onStatusQuery","logged_in":true,"username":"0012","unknown":3}""")) {
            assertNull(NajmCallback.status(reply(json), true))
        }
        assertNull(NajmCallback.chapChallenge(reply("""{"action":"onChapChallenge","enabled":1,"id":"%01","challenge":"%02"}""")))
    }


    @Test fun explicitGenericOriginalCannotBecomeTranslatedExpiry() {
        for (original in listOf("RADIUS%20Access-Reject", "authentication%20failed", "quota%20exceeded",
            "not%20enough%20credit", "%GG")) {
            val response = reply("""{"action":"onLoginError","logged_in":"no","error_orig":"$original","error":"account%20expired"}""", 403)
            assertEquals(original, GatewayLoginResult.REQUEST_REJECTED, NajmCallback.rejection(response))
        }
    }

    @Test fun contradictoryErrorEnvelopeNeverAllowsConfirmation() {
        for (flag in listOf("true", "\"maybe\"", "1")) {
            var reads = 0
            val flow = NajmCallbackFlow({ reads++; out }, { _, _ ->
                reply("""{"action":"onLoginError","logged_in":$flag,"error_orig":"account%20expired"}""")
            }, { wifi }, LoginProtocol.HTTP_PAP, true, {})
            assertEquals(GatewayLoginResult.REQUEST_REJECTED, flow.login(wifi, "0012", null))
            assertEquals(1, reads)
        }
    }

    @Test fun localizedCallbackMetricsAndExplicitDirectionalBalances() {
        val response = reply("""{"action":"onStatusQuery","logged_in":true,"username":"0012","bytes_in":"١٢٣","bytes_out":"٢٫٥ MB","remain_bytes_in":42,"remain_bytes_out":"۵۰ بايت","uptime":"١:٣٠","session_time_left":"٠"}""")
        val status = NajmCallback.status(response, true) as SessionStatus.Active
        val m = status.account.metrics
        assertEquals("0012", status.account.username)
        assertEquals(123L, m.uploaded?.exactBytes)
        assertEquals("2.5 MB", m.downloaded?.reported)
        assertEquals(42L, m.remainingUpload?.exactBytes)
        assertEquals(50L, m.remainingDownload?.exactBytes)
        assertNull(m.remainingTotal)
        assertEquals(90L, m.uptimeSeconds)
        assertNull(m.timeLeftSeconds)
    }

    @Test fun malformedDirectionalCounterDoesNotInventBalance() {
        val response = reply("""{"action":"onStatusQuery","logged_in":true,"username":"0012","remain_bytes_in":"١٠ ريال","remain_bytes_out":"٢ GB"}""")
        val m = (NajmCallback.status(response, false) as SessionStatus.Active).account.metrics
        assertNull(m.remainingUpload)
        assertEquals("2 GB", m.remainingDownload?.reported)
        assertNull(m.remainingTotal)
        assertEquals(SessionStatus.Unknown, NajmCallback.status(active("٠٠١٢"), true))
    }
    @Test fun explicitUnlimitedMatchesReferenceWithoutGuessingMissingValues() {
        for (raw in listOf("unlimited", "غير محدود", "UNLIMITED", "", "---", "0")) {
            val response = reply("""{"action":"onStatusQuery","logged_in":true,"username":"0012","remain_bytes_total":"$raw","session_time_left":"$raw","bytes_in":"123","bytes_out":"456"}""")
            val m = (NajmCallback.status(response, true) as SessionStatus.Active).account.metrics
            val expected = raw in listOf("unlimited", "غير محدود", "UNLIMITED")
            assertEquals(expected, m.remainingTotalUnlimited)
            assertEquals(expected, m.timeLeftUnlimited)
            assertEquals(if (raw == "0") 0L else null, m.remainingTotal?.exactBytes)
            assertNull(m.timeLeftSeconds)
            assertEquals(123L, m.uploaded?.exactBytes)
        }
        val m = (NajmCallback.status(reply("""{"action":"onStatusQuery","logged_in":true,"username":"0012"}"""), true) as SessionStatus.Active).account.metrics
        assertFalse(m.remainingTotalUnlimited)
        assertFalse(m.timeLeftUnlimited)
    }
}
