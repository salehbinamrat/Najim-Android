package com.najim.android.ui

import com.najim.android.auth.LoginProtocol
import com.najim.android.storage.NetworkProfile
import com.najim.android.storage.VaultRecord
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class LoginFormStateTest {
    private val profile = NetworkProfile(UUID.randomUUID(), "Network", "10.0.0.1")

    private fun approved() = LoginFormState.empty().changeUsername("٠٠١٢")
        .changeMode(true).changePassword("secret").approveHttp(true)
        .approveSave(true, profile).approveLegacySave(true)

    @Test fun approvalsAreRevokedSynchronouslyOnEachCredentialChange() {
        val original = approved()
        assertTrue(original.canSubmit(profile))
        for (changed in listOf(original.changeUsername("1234"), original.changePassword("other"),
                original.changeMode(false), original.changeProtocol(LoginProtocol.HTTPS_PAP))) {
            assertFalse(changed.consent)
            assertFalse(changed.saveApproved)
            assertFalse(changed.legacySaveApproved)
        }
    }

    @Test fun changingAwayAndBackDoesNotRestoreApproval() {
        val form = approved().changeUsername("1234").changeUsername("0012")
        assertEquals("0012", form.username)
        assertNull(form.submission(profile))
    }

    @Test fun scanAndSavedLoadAlwaysClearOldPasswordOrApprovals() {
        val scanned = approved().acceptScan("۰۰۱۳")
        assertEquals("0013", scanned.username)
        assertEquals("", scanned.password)
        assertTrue(scanned.usePassword)
        assertFalse(scanned.canSubmit(profile))
        val record = VaultRecord(UUID.randomUUID(), profile.id, profile.gateway,
            LoginProtocol.HTTP_CHAP, "0014", null)
        val loaded = approved().load(record)
        assertEquals("0014", loaded.username)
        assertFalse(loaded.usePassword)
        assertFalse(loaded.consent)
        assertFalse(loaded.saveApproved)
    }

    @Test fun legacySaveRequiresProfileHttpConsentAndIndependentApproval() {
        val form = LoginFormState.empty().changeUsername("0012")
        assertNull(form.approveHttp(true).approveSave(true, profile).submission(profile))
        val eligible = form.approveHttp(true).approveSave(true, profile).approveLegacySave(true)
        assertNotNull(eligible.submission(profile))
        assertNull(eligible.submission(null))
        assertFalse(eligible.approveHttp(false).legacySaveApproved)
        assertFalse(eligible.approveSave(false, profile).legacySaveApproved)
        assertFalse(form.approveSave(true, null).saveApproved)
    }

    @Test fun submissionPreservesExactPasswordAndLeadingZerosButRedactsLogs() {
        val form = approved().changePassword(" exact ").approveHttp(true)
            .approveSave(true, profile).approveLegacySave(true)
        val request = requireNotNull(form.submission(profile))
        assertEquals("0012", request.username)
        assertEquals(" exact ", request.password)
        assertSame(profile, request.saveChoice?.profile)
        assertTrue(request.saveChoice!!.legacyAcknowledged)
        assertEquals("LoginSubmission(redacted)", request.toString())
        assertEquals("LoginFormState(redacted)", form.toString())
        assertNull(form.clearApprovals().submission(profile))
        assertEquals("", form.clearCredentials().password)
    }

    @Test fun usernameOnlyAndHttpsDoNotRequireLegacyApproval() {
        val form = LoginFormState.empty().changeUsername("0012")
            .changeProtocol(LoginProtocol.HTTPS_PAP).approveSave(true, profile)
        val request = requireNotNull(form.submission(profile))
        assertNull(request.password)
        assertFalse(request.consent)
        assertFalse(request.saveChoice!!.legacyAcknowledged)
        assertFalse(form.changePassword("ignored").usePassword)
    }
}
