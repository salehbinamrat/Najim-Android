package com.najim.android.storage

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class LazyVaultBackendTest {
    @Test fun constructionDoesNotTouchFactoryAndOperationsUseSameBackend() {
        var calls = 0
        var bytes: ByteArray? = null
        val lazy = LazyVaultBackend {
            calls++
            object : VaultBackend {
                override fun read() = bytes
                override fun replace(envelope: ByteArray) { bytes = envelope.copyOf() }
            }
        }
        assertEquals(0, calls)
        assertNull(lazy.read())
        lazy.replace(byteArrayOf(1, 2, 3))
        assertArrayEquals(byteArrayOf(1, 2, 3), lazy.read())
        assertEquals(1, calls)
        bytes = byteArrayOf(4)
        assertArrayEquals(byteArrayOf(4), lazy.read())
    }

    @Test fun failedInitializationDoesNotBecomeEmptyVaultOrPoisonFutureReads() {
        var calls = 0
        val lazy = LazyVaultBackend {
            if (++calls == 1) throw IOException("directory unavailable")
            object : VaultBackend {
                override fun read() = byteArrayOf(7)
                override fun replace(envelope: ByteArray) = error("must not replace")
            }
        }
        try {
            lazy.read()
            fail("must propagate initialization error")
        } catch (_: IOException) {}
        assertArrayEquals(byteArrayOf(7), lazy.read())
        assertEquals(2, calls)
    }
}
