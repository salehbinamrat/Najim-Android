package com.najim.android.auth

import com.najim.android.network.DiscoveryState
import org.junit.Assert.*
import org.junit.Test
import java.net.URI
import java.security.MessageDigest

class NajmChapCallbackTest {
    private val wifi = DiscoveryState.Ready(7L, "10.0.0.1")
    private val nonce = byteArrayOf(0xef.toByte(), 13, 0xd8.toByte(), 11, 17, 0x9c.toByte(), 101,
        0xa5.toByte(), 0xc3.toByte(), 0xab.toByte(), 98, 0xa6.toByte(), 91, 125, 0xfd.toByte(), 0xce.toByte())
    private val octal = nonce.joinToString("") { "%5C" + (it.toInt() and 255).toString(8).padStart(3, '0') }
    private fun reply(s: String, code: Int = 200) = ExchangeResult.Received(code, s.toByteArray())
    private val out = reply("""{"action":"onStatusQuery","logged_in":"no"}""")
    private val active = reply("""{"action":"onStatusQuery","logged_in":"yes","username":"0012"}""")
    private val ack = reply("""{"action":"onLoginStart","logged_in":"no"}""")
    private fun challenge(id: String = "%5C371", value: String = octal) =
        reply("""{"action":"onChapChallenge","enabled":true,"id":"$id","challenge":"$value"}""")
    private fun expected(password: String) = MessageDigest.getInstance("MD5")
        .digest(byteArrayOf(0xf9.toByte()) + password.toByteArray(Charsets.US_ASCII) + nonce)
        .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }

    @Test fun referenceEscapedChallengesAreByteExact() {
        for (response in listOf(challenge(), challenge("%5c371", octal.lowercase()),
                challenge("%5C%5C371", octal.replace("%5C", "%5C%5C")),
                challenge("%F9", nonce.joinToString("") { "%" + (it.toInt() and 255).toString(16).padStart(2,'0') }))) {
            val parsed = requireNotNull(NajmCallback.chapChallenge(response))
            assertEquals(expected(""), parsed.response(""))
            assertEquals(expected("202020"), parsed.response("202020"))
        }
    }

    @Test fun malformedOrDisabledChallengeNeverAccepted() {
        for (id in listOf("%5C378","%5C400","%5C3","%GG","%5C","%F9%00","é"))
            assertNull(NajmCallback.chapChallenge(challenge(id)))
        assertNull(NajmCallback.chapChallenge(challenge(value = octal.dropLast(6))))
        assertNull(NajmCallback.chapChallenge(challenge(value = octal + "%5C000")))
        assertNull(NajmCallback.chapChallenge(reply("""{"action":"onChapChallenge","enabled":false}""")))
        assertNull(NajmCallback.chapChallenge(reply("""{"action":"onChapChallenge","enabled":"true","id":"%F9","challenge":"$octal"}""")))
        assertNull(NajmCallback.chapChallenge(reply("""{"action":"onChapChallenge","enabled":true,"id":"%F9","challenge":"$octal","id":"%01"}""")))
    }

    @Test fun explicitChapUsesFreshChallengeAndExactlyOneDigestPost() {
        for (password in listOf(null, "202020")) {
            val calls = mutableListOf<String>()
            val reads = ArrayDeque(listOf(out, active))
            val flow = NajmCallbackFlow({ calls.add("STATUS"); reads.removeFirst() }, { _, request ->
                calls.add("POST")
                assertEquals(LoginProtocol.HTTP_CHAP, request.protocol)
                assertEquals("username=0012&password=" + expected(password.orEmpty()), request.formBody)
                ack
            }, { wifi }, LoginProtocol.HTTP_CHAP, true, {},
                readChallenge = { calls.add("CHALLENGE"); challenge() })
            assertEquals(GatewayLoginResult.LEGACY_MATCHING_SESSION, flow.login(wifi, "0012", password))
            assertEquals(listOf("STATUS","CHALLENGE","POST","STATUS"), calls)
        }
    }

    @Test fun invalidChallengeCannotPostOrDowngrade() {
        for (response in listOf(challenge("%GG"), reply("""{"action":"onChapChallenge","enabled":false}"""),
                ExchangeResult.TransportFailure, reply("",404))) {
            val flow = NajmCallbackFlow({ out }, { _, _ -> error("must not post") }, { wifi },
                LoginProtocol.HTTP_CHAP, true, {}, readChallenge = { response })
            val expected = if (response is ExchangeResult.Received) GatewayLoginResult.UNSUPPORTED_PORTAL
                else GatewayLoginResult.TRANSPORT_UNAVAILABLE
            assertEquals(expected, flow.login(wifi, "0012", null))
        }
    }

    @Test fun changedNetworkDuringChallengeCannotPost() {
        var current: DiscoveryState = wifi
        val flow = NajmCallbackFlow({ out }, { _, _ -> error("must not post") }, { current },
            LoginProtocol.HTTP_CHAP, true, {}, readChallenge = {
                current = wifi.copy(networkId = 8L)
                challenge()
            })
        assertEquals(GatewayLoginResult.NETWORK_CHANGED, flow.login(wifi,"0012",null))
    }

    @Test fun existingSessionAndMissingConsentNeverFetchChallenge() {
        val activeFlow = NajmCallbackFlow({ active }, { _, _ -> error("must not post") }, { wifi },
            LoginProtocol.HTTP_CHAP, true, {}, readChallenge = { error("must not fetch") })
        assertEquals(GatewayLoginResult.ALREADY_CONNECTED, activeFlow.login(wifi,"0012",null))
        val denied = NajmCallbackFlow({ error("must not read") }, { _, _ -> error("must not post") }, { wifi },
            LoginProtocol.HTTP_CHAP, false, {}, readChallenge = { error("must not fetch") })
        assertEquals(GatewayLoginResult.INSECURE_HTTP_NOT_APPROVED, denied.login(wifi,"0012",null))
    }

    @Test fun fixedChallengeEndpointAndPlaintextRejected() {
        val urls = mutableListOf<String>()
        val transport = GatewayTransport({ true }, { _, endpoint ->
            urls.add(endpoint.toString())
            null
        }, LoginProtocol.HTTP_CHAP, true, wallMillis = { 123L })
        assertEquals(ExchangeResult.NetworkChanged, transport.readCallbackChallenge(wifi))
        val forged = Preparation.Ready(wifi.networkId, URI("http://10.0.0.1/login"),
            "username=0012&password=plaintext", LoginProtocol.HTTP_CHAP)
        assertEquals(ExchangeResult.UnsupportedEndpoint, transport.submitCallback(wifi, forged))
        val prepared = LoginRequest.prepare(wifi,wifi,"0012",null,LoginProtocol.HTTP_CHAP,true,
            NajmCallback.chapChallenge(challenge())) as Preparation.Ready
        assertEquals(ExchangeResult.NetworkChanged, transport.submitCallback(wifi,prepared))
        assertEquals(listOf("http://10.0.0.1/login?var=najmChap&t=123",
            "http://10.0.0.1/login?var=callBack"), urls)
        val pap = GatewayTransport({ true }, { _, _ -> error("must not open") }, LoginProtocol.HTTP_PAP,true)
        assertEquals(ExchangeResult.UnsupportedEndpoint,pap.readCallbackChallenge(wifi))
        val denied = GatewayTransport({ true }, { _, _ -> error("must not open") }, LoginProtocol.HTTP_CHAP,false)
        assertEquals(ExchangeResult.UnsupportedEndpoint,denied.readCallbackChallenge(wifi))
    }
}
