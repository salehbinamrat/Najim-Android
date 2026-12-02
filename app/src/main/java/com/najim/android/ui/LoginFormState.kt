package com.najim.android.ui

import com.najim.android.auth.LoginProtocol
import com.najim.android.auth.LoginRequest
import com.najim.android.domain.VoucherInput
import com.najim.android.storage.NetworkProfile
import com.najim.android.storage.SaveChoice
import com.najim.android.storage.VaultRecord

/** Transient immutable form state. Never store in saved state, preferences or logs.
 * Every credential/protocol change revokes approvals synchronously.
 */
internal class LoginFormState private constructor(
    val username: String = "",
    val password: String = "",
    val usePassword: Boolean = false,
    val passwordVisible: Boolean = false,
    val protocol: LoginProtocol = LoginProtocol.HTTP_PAP,
    val consent: Boolean = false,
    val saveApproved: Boolean = false,
    val legacySaveApproved: Boolean = false
) {
    private fun copy(username: String = this.username, password: String = this.password,
                     usePassword: Boolean = this.usePassword,
                     passwordVisible: Boolean = this.passwordVisible,
                     protocol: LoginProtocol = this.protocol, consent: Boolean = this.consent,
                     saveApproved: Boolean = this.saveApproved,
                     legacySaveApproved: Boolean = this.legacySaveApproved) =
        LoginFormState(username, password, usePassword, passwordVisible, protocol,
            consent, saveApproved, legacySaveApproved)

    val validation get() = VoucherInput.validate(username)
    val validPassword get() = !usePassword ||
        (password.isNotEmpty() && LoginRequest.validPassword(password, protocol))

    fun clearApprovals(): LoginFormState =
        copy(passwordVisible = false, consent = false, saveApproved = false, legacySaveApproved = false)

    fun changeUsername(raw: String): LoginFormState {
        val value = VoucherInput.normalize(raw)
        return if (value == username) this else copy(username = value).clearApprovals()
    }

    fun changePassword(value: String): LoginFormState =
        if (!usePassword || value == password) this else copy(password = value).clearApprovals()

    fun changeMode(enabled: Boolean): LoginFormState =
        if (enabled == usePassword) copy(passwordVisible = false)
        else copy(usePassword = enabled, password = "").clearApprovals()

    fun changeProtocol(value: LoginProtocol): LoginFormState =
        if (protocol == value) this else copy(protocol = value).clearApprovals()

    fun togglePassword(): LoginFormState =
        if (usePassword) copy(passwordVisible = !passwordVisible) else this

    fun approveHttp(value: Boolean): LoginFormState =
        copy(consent = value && protocol.requiresConsent,
            legacySaveApproved = legacySaveApproved && value)

    fun approveSave(value: Boolean, profile: NetworkProfile?): LoginFormState =
        copy(saveApproved = value && profile != null, legacySaveApproved = false)

    fun approveLegacySave(value: Boolean): LoginFormState =
        copy(legacySaveApproved = value && saveApproved && protocol.requiresConsent && consent)

    fun acceptScan(code: String): LoginFormState =
        copy(username = VoucherInput.normalize(code), password = "").clearApprovals()

    fun load(record: VaultRecord): LoginFormState =
        LoginFormState(record.username, record.password.orEmpty(), record.password != null,
            protocol = record.protocol)

    fun canSubmit(profile: NetworkProfile?): Boolean =
        validation.error == null && validPassword && (!protocol.requiresConsent || consent) &&
            (!saveApproved || (profile != null && (!protocol.requiresConsent || legacySaveApproved)))

    fun submission(profile: NetworkProfile?): LoginSubmission? {
        if (!canSubmit(profile)) return null
        val choice = if (saveApproved) profile?.let { SaveChoice(it, legacySaveApproved) } else null
        return LoginSubmission(username, if (usePassword) password else null, protocol, consent, choice)
    }

    fun clearCredentials(): LoginFormState = copy(username = "", password = "").clearApprovals()

    override fun toString() = "LoginFormState(redacted)"

    companion object {
        fun empty() = LoginFormState()
    }
}

/** One immediate dispatch payload; never persisted. */
internal class LoginSubmission(val username: String, val password: String?,
                               val protocol: LoginProtocol, val consent: Boolean,
                               val saveChoice: SaveChoice?) {
    override fun toString() = "LoginSubmission(redacted)"
}
