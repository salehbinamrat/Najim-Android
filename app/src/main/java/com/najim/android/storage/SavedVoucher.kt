package com.najim.android.storage

import com.najim.android.auth.LoginProtocol
import com.najim.android.auth.SessionDisplay
import java.util.UUID
import java.security.MessageDigest

/** Presentation model deliberately excludes raw username and password. */
internal class SavedVoucher(
    val id: UUID, val profileId: UUID, val maskedAccount: String,
    val protocol: LoginProtocol,
    internal val revision: VaultRevision? = null
) {
    override fun toString() = "SavedVoucher(redacted)"

    companion object {
        fun from(record: VaultRecord, revision: VaultRevision? = null) =
            SavedVoucher(record.id, record.profileId,
                SessionDisplay.maskAccount(record.username), record.protocol, revision)
    }
}

internal class VaultCatalog(val profiles: List<NetworkProfile>, val cards: List<SavedVoucher>, val totalRecords: Int) {
    override fun toString() = "VaultCatalog(redacted)"
}


/** Fingerprint of authenticated ciphertext, not a digest of a guessable voucher or password.
 * In-memory selection precondition only; never persisted or exposed in UI/logs.
 */
internal class VaultRevision private constructor(private val digest: ByteArray) {
    fun matches(envelope: ByteArray?): Boolean = envelope != null &&
        MessageDigest.isEqual(digest, MessageDigest.getInstance("SHA-256").digest(envelope))

    override fun toString() = "VaultRevision(redacted)"

    companion object {
        fun from(envelope: ByteArray): VaultRevision =
            VaultRevision(MessageDigest.getInstance("SHA-256").digest(envelope))
    }
}
