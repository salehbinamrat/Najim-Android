package com.najim.android.auth

import java.io.IOException
import java.io.InputStream

/** Worker-only bounded response reader. No trust in Content-Length or available().
 * Read directly into the growing result buffer, keeping each read at most 4 KiB.
 * Probe at a capacity boundary before growing; discard oversized/failed bodies.
 * Temporary arrays are cleared best effort, not a guarantee of JVM memory erasure.
 */
internal object GatewayBodyReader {
    private const val CHUNK = 4096

    fun read(stream: InputStream, limit: Int, check: () -> Unit): ByteArray? {
        require(limit > 0 && limit <= GatewayTransport.MAX_RESPONSE_BYTES)
        var buffer = ByteArray(minOf(CHUNK, limit))
        val probe = ByteArray(1)
        var size = 0
        var handedOff = false
        try {
            while (true) {
                check()
                if (size == buffer.size) {
                    val count = stream.read(probe, 0, 1)
                    check()
                    if (count == -1) {
                        handedOff = true
                        return buffer
                    }
                    if (count != 1) throw IOException("Invalid stream read")
                    if (size == limit) return null
                    val previous = buffer
                    buffer = previous.copyOf(minOf(limit, previous.size * 2))
                    previous.fill(0)
                    buffer[size++] = probe[0]
                    probe.fill(0)
                } else {
                    val requested = minOf(CHUNK, buffer.size - size)
                    val count = stream.read(buffer, size, requested)
                    check()
                    if (count == -1) return buffer.copyOf(size)
                    if (count !in 1..requested) throw IOException("Invalid stream read")
                    size += count
                }
            }
        } finally {
            if (!handedOff) buffer.fill(0)
            probe.fill(0)
        }
    }
}
