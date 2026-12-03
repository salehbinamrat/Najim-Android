package com.najim.android.auth

import com.najim.android.network.DiscoveryState
import org.junit.Assert.*
import org.junit.Test

class GatewayLoginCoordinatorTest {
    private val wifi = DiscoveryState.Ready(7L, "10.0.0.1")
    private fun reply(text: String, code: Int = 200) = ExchangeResult.Received(code, text.toByteArray())
    private val out = reply("""{"action":"onStatusQuery","logged_in":"no"}""")
    private val active = reply("""{"action":"onStatusQuery","logged_in":"yes","username":"0012"}""")
    private val wrong = reply("""{"action":"onStatusQuery","logged_in":"yes","username":"0013"}""")
    private val challenge = reply("""{"action":"onChapChallenge","enabled":true,"id":"%01","challenge":"%02%02%02%02%02%02%02%02%02%02%02%02%02%02%02%02"}""")
    private val loggedOut = ExchangeResult.Received(302, byteArrayOf(), "/login")
    private val pap = """<form name="login" method="post" action="/login"><input name="username"><input name="password"></form>"""
    private val chap = """<form name="sendin" method="post" action="/login"><input type="hidden" name="username"><input type="hidden" name="password"></form>
        <script>function doLogin(){document.sendin.password.value = hexMD5('\200' + document.login.password.value + '\000\001\002\003\004\005\006\007\010\011\012\013\014\015\016\017');}</script>""" +
        pap.replace("method=\"post\"", "method=\"post\" onsubmit=\"return doLogin()\"")
    private val htmlActive = reply("<h1>Welcome, 0012!</h1><form action='/logout'></form>")

    private inner class Fixture(val mode: LoginProtocol, callback: List<ExchangeResult>,
        traditional: List<ExchangeResult> = emptyList(),
        val post: ExchangeResult = reply("OK"), val consent: Boolean = mode.requiresConsent) {
        val cb = ArrayDeque(callback)
        val html = ArrayDeque(traditional)
        val calls = mutableListOf<String>()
        var network: DiscoveryState = wifi
        var afterPost: () -> Unit = {}
        private fun submit(label: String, selected: DiscoveryState.Ready, request: Preparation.Ready): ExchangeResult {
            assertEquals(wifi, selected)
            assertEquals(mode, request.protocol)
            assertEquals(mode.scheme + "://10.0.0.1/login", request.endpoint.toString())
            calls.add(label)
            if (mode == LoginProtocol.HTTP_CHAP)
                assertTrue(Regex("username=0012&password=[0-9a-f]{32}").matches(request.formBody))
            afterPost()
            return post
        }
        fun run() = GatewayLoginCoordinator(
            { calls.add("CB_STATUS"); cb.removeFirst() },
            { selected, request -> submit("CB_POST", selected, request) },
            { calls.add("CHALLENGE"); challenge },
            { _, page -> calls.add(page.name); html.removeFirst() },
            { selected, request -> submit("HTML_POST", selected, request) },
            { network }, mode, consent, {}, { 0L }
        ).login(wifi, "0012", "1234")
    }

    private fun matching(mode: LoginProtocol) = if (mode.requiresConsent)
        GatewayLoginResult.LEGACY_MATCHING_SESSION else GatewayLoginResult.MATCHING_SESSION

    @Test fun bothContractsAcrossAllProtocolsUseExactlyOnePost() {
        for (mode in LoginProtocol.entries) {
            val f = Fixture(mode, listOf(out, active))
            assertEquals(matching(mode), f.run())
            val expected = if (mode == LoginProtocol.HTTP_CHAP)
                listOf("CB_STATUS","CHALLENGE","CB_POST","CB_STATUS")
            else listOf("CB_STATUS","CB_POST","CB_STATUS")
            assertEquals(expected, f.calls)
            val fallback = Fixture(mode, listOf(reply("<html>ordinary portal</html>")),
                listOf(loggedOut, reply(if (mode == LoginProtocol.HTTP_CHAP) chap else pap), htmlActive))
            assertEquals(matching(mode), fallback.run())
            assertEquals(listOf("CB_STATUS","STATUS","LOGIN","HTML_POST","STATUS"), fallback.calls)
        }
    }

    @Test fun callbackLostOrOversizedReplyNeedsIndependentExactAccount() {
        for (mode in LoginProtocol.entries) {
            for (post in listOf(ExchangeResult.TransportFailure, ExchangeResult.ResponseTooLarge)) {
                for ((status, expected) in listOf(active to matching(mode), wrong to GatewayLoginResult.ACCOUNT_MISMATCH,
                        reply("unrecognized") to GatewayLoginResult.SESSION_UNVERIFIED)) {
                    val f = Fixture(mode, listOf(out, status), post = post)
                    assertEquals(expected, f.run())
                    assertEquals(1, f.calls.count { it.endsWith("POST") })
                    assertTrue(f.html.isEmpty())
                    assertTrue(f.cb.isEmpty())
                }
            }
        }
    }

    @Test fun callbackExplicitErrorNeverFallsBackOrReadsStatusAfterPost() {
        val error = reply("""{"action":"onLoginError","logged_in":"no","error_orig":"invalid%20password"}""", 403)
        for (mode in LoginProtocol.entries) {
            val f = Fixture(mode,listOf(out),post=error)
            assertEquals(GatewayLoginResult.ROUTER_INVALID_PASSWORD,f.run())
            assertEquals("CB_POST",f.calls.last())
            assertEquals(1,f.calls.count { it.endsWith("POST") })
        }
    }

    @Test fun malformedBaselineNeverSelectsTraditionalContract() {
        for (mode in LoginProtocol.entries) {
            val f = Fixture(mode,listOf(reply("""{"action":"onStatusQuery","logged_in":"no","logged_in":"yes"}""")))
            assertEquals(GatewayLoginResult.BASELINE_UNKNOWN,f.run())
            assertEquals(listOf("CB_STATUS"),f.calls)
        }
    }

    @Test fun networkChangeAfterCallbackPostNeverReadsOrFallsBack() {
        for (mode in LoginProtocol.entries) {
            val f = Fixture(mode,listOf(out),post=ExchangeResult.ResponseTooLarge)
            f.afterPost = { f.network = wifi.copy(networkId = 8L) }
            assertEquals(GatewayLoginResult.SESSION_UNVERIFIED,f.run())
            assertEquals("CB_POST",f.calls.last())
        }
    }

    @Test fun deniedConsentStopsBeforeEitherContract() {
        for (mode in LoginProtocol.entries.filter { it.requiresConsent }) {
            val f = Fixture(mode,emptyList(),consent=false)
            assertEquals(GatewayLoginResult.INSECURE_HTTP_NOT_APPROVED,f.run())
            assertTrue(f.calls.isEmpty())
        }
    }

    @Test fun unavailableCallbackPreflightRecoversWithoutSecondPost() {
        for (mode in LoginProtocol.entries) {
            val f = Fixture(mode, listOf(ExchangeResult.TransportFailure, out, active))
            assertEquals(matching(mode), f.run())
            assertEquals(1, f.calls.count { it.endsWith("POST") })
            assertEquals(3, f.calls.count { it == "CB_STATUS" })
            assertTrue(f.cb.isEmpty())
        }
    }

    @Test fun repeatedPreflightFailureDoesNotSwitchContractOrPost() {
        val f = Fixture(LoginProtocol.HTTP_PAP,
            listOf(ExchangeResult.TransportFailure, ExchangeResult.TransportFailure))
        assertEquals(GatewayLoginResult.TRANSPORT_UNAVAILABLE, f.run())
        assertEquals(listOf("CB_STATUS", "CB_STATUS"), f.calls)
    }

    @Test fun traditionalPreflightRecoveryStillRequiresExplicitLogoutAndForm() {
        val f = Fixture(LoginProtocol.HTTP_PAP, listOf(reply("<html>ordinary portal</html>")),
            listOf(ExchangeResult.TransportFailure, loggedOut, reply(pap), htmlActive))
        assertEquals(GatewayLoginResult.LEGACY_MATCHING_SESSION, f.run())
        assertEquals(listOf("CB_STATUS", "STATUS", "STATUS", "LOGIN", "HTML_POST", "STATUS"), f.calls)
    }

    @Test fun gateConsumesBeforeSubmissionEvenOnFailure() {
        val gate = LoginSubmissionGate()
        assertFalse(gate.attempted)
        assertEquals(ExchangeResult.TransportFailure,gate.submit {
            assertTrue(gate.attempted)
            ExchangeResult.TransportFailure
        })
        assertEquals(ExchangeResult.UnsupportedEndpoint,gate.submit { error("second POST") })
    }

    @Test fun postPolicyAllowsOnlyAmbiguousOrSuccessfulReplies() {
        for (code in listOf(200,204,302,399)) assertTrue(LoginPostPolicy.canVerify(reply("",code)))
        for (code in listOf(100,400,401,403,429,500)) assertFalse(LoginPostPolicy.canVerify(reply("",code)))
        assertTrue(LoginPostPolicy.canVerify(ExchangeResult.TransportFailure))
        assertTrue(LoginPostPolicy.canVerify(ExchangeResult.ResponseTooLarge))
        assertFalse(LoginPostPolicy.canVerify(ExchangeResult.NetworkChanged))
        assertFalse(LoginPostPolicy.canVerify(ExchangeResult.UnsupportedEndpoint))
    }
}
