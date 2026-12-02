package com.najim.android.storage

import java.io.IOException
import java.io.InputStream

/** Bounded read of an already-open regular vault file. Caller closes the stream.
 * Ciphertext remains subject to normal authenticated decryption and schema checks.
 */
internal object VaultEnvelopeReader {
    @Throws(IOException::class)
    fun read(input: InputStream, size: Long): ByteArray {
        if (size !in 0L..VaultLimits.MAX_ENVELOPE.toLong()) throw IOException("Invalid vault size")
        val bytes = ByteArray(size.toInt())
        var offset = 0
        while (offset < bytes.size) {
            val count = input.read(bytes, offset, bytes.size - offset)
            if (count <= 0 || count > bytes.size - offset) throw IOException("Incomplete vault read")
            offset += count
        }
        // Reject a file that grew or whose reported size was inaccurate.
        if (input.read() != -1) throw IOException("Unexpected vault length")
        return bytes
    }
}
