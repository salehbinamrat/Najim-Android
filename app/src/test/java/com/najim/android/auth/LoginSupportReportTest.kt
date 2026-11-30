package com.najim.android.auth

import org.junit.Assert.*
import org.junit.Test

class LoginSupportReportTest {
    @Test fun everyOutcomeHasOnlyFixedDiagnosticFields() {
        for (result in GatewayLoginResult.entries) {
            val report = LoginSupportReport.from(result)
            assertEquals(result, report.result)
            assertEquals(listOf("NAJIM-LOGIN/1", "result=" + result.name,
                "action=" + report.action.name), report.copyText().split('\n'))
            assertTrue(report.copyText().length < 160)
            assertTrue(report.copyText().all { it == '\n' || it in 'A'..'Z' ||
                it in 'a'..'z' || it in '0'..'9' || it in "_-=/ " })
        }
    }

    @Test fun ambiguousResultsRequireVerificationNotAnotherLogin() {
        for (result in listOf(GatewayLoginResult.SESSION_UNVERIFIED,
            GatewayLoginResult.BASELINE_UNKNOWN, GatewayLoginResult.ACCOUNT_MISMATCH,
            GatewayLoginResult.ALREADY_CONNECTED)) {
            assertEquals(LoginSupportAction.CHECK_SESSION, LoginSupportReport.from(result).action)
        }
        assertEquals(LoginSupportAction.CONTACT_SUPPORT,
            LoginSupportReport.from(GatewayLoginResult.REQUEST_REJECTED).action)
    }

    @Test fun connectivityAndRadiusFailuresNeverRecommendReplacingCard() {
        assertEquals(LoginSupportAction.CHECK_CONNECTION,
            LoginSupportReport.from(GatewayLoginResult.TRANSPORT_UNAVAILABLE).action)
        assertEquals(LoginSupportAction.WAIT_FOR_SERVER,
            LoginSupportReport.from(GatewayLoginResult.ROUTER_RADIUS_TIMEOUT).action)
        assertEquals(LoginSupportAction.CHECK_VALIDITY,
            LoginSupportReport.from(GatewayLoginResult.ROUTER_ACCOUNT_EXPIRED).action)
        assertEquals(LoginSupportAction.CHECK_ALLOWANCE,
            LoginSupportReport.from(GatewayLoginResult.ROUTER_DATA_LIMIT).action)
        assertEquals(LoginSupportAction.CHECK_ALLOWANCE,
            LoginSupportReport.from(GatewayLoginResult.ROUTER_TIME_LIMIT).action)
    }

    @Test fun networkAndSecurityGuidanceRemainDistinct() {
        assertEquals(LoginSupportAction.RESELECT_NETWORK,
            LoginSupportReport.from(GatewayLoginResult.NETWORK_CHANGED).action)
        assertEquals(LoginSupportAction.REVIEW_HTTP_CONSENT,
            LoginSupportReport.from(GatewayLoginResult.INSECURE_HTTP_NOT_APPROVED).action)
        assertEquals(LoginSupportAction.CHECK_PORTAL,
            LoginSupportReport.from(GatewayLoginResult.UNSUPPORTED_PORTAL).action)
        assertEquals(LoginSupportAction.CHECK_DEVICE_POLICY,
            LoginSupportReport.from(GatewayLoginResult.ROUTER_DEVICE_RESTRICTED).action)
    }

    @Test fun matchingEvidenceNeedsNoTroubleshootingNotice() {
        for (result in listOf(GatewayLoginResult.MATCHING_SESSION,
            GatewayLoginResult.LEGACY_MATCHING_SESSION)) {
            assertEquals(LoginSupportAction.NO_ACTION, LoginSupportReport.from(result).action)
        }
    }
}
