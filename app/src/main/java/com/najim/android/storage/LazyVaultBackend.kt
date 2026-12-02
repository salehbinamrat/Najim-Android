package com.najim.android.storage

/** Construction performs no storage access. Cache only the backend handle, never
 * plaintext, ciphertext, key or a failed initialization. Called under the vault lock.
 */
internal class LazyVaultBackend(private val factory: () -> VaultBackend) : VaultBackend {
    private val backend: VaultBackend by lazy(LazyThreadSafetyMode.SYNCHRONIZED, factory)

    override fun read(): ByteArray? = backend.read()
    override fun replace(envelope: ByteArray) = backend.replace(envelope)
}
