package com.najim.android.auth

/** RouterOS challenge octets must not be decoded as UTF-8 text. */
internal object ChapCallbackBytes {
    fun decode(value: String, expected: Int): ByteArray? {
        if (expected !in setOf(1, 16) || value.isEmpty() || value.length > 240) return null
        val encoded = ArrayList<Int>()
        var i = 0
        while (i < value.length) {
            val ch = value[i++]
            when {
                ch == '%' -> {
                    if (i + 1 >= value.length) return null
                    val hi = hex(value[i++]) ?: return null
                    val lo = hex(value[i++]) ?: return null
                    encoded.add(hi * 16 + lo)
                }
                ch == '+' -> encoded.add(32)
                ch.code in 32..126 -> encoded.add(ch.code)
                else -> return null
            }
        }
        val bytes = ArrayList<Int>()
        i = 0
        while (i < encoded.size) {
            val b = encoded[i++]
            if (b != 92) bytes.add(b)
            else {
                if (encoded.getOrNull(i) == 92) i++
                if (i + 2 >= encoded.size) return null
                var octal = 0
                repeat(3) {
                    val digit = encoded[i++] - 48
                    if (digit !in 0..7) return null
                    octal = octal * 8 + digit
                }
                if (octal > 255) return null
                bytes.add(octal)
            }
            if (bytes.size > expected) return null
        }
        return if (bytes.size == expected) bytes.map { it.toByte() }.toByteArray() else null
    }
    private fun hex(ch: Char): Int? = when (ch) {
        in '0'..'9' -> ch - '0'
        in 'a'..'f' -> ch - 'a' + 10
        in 'A'..'F' -> ch - 'A' + 10
        else -> null
    }
}
