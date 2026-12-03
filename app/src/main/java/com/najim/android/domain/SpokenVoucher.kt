package com.najim.android.domain

/** Accept digit strings or individually spoken Arabic/English digits only.
 * Never infer a number from a sentence, confidence score, or conflicting alternatives.
 */
internal object SpokenVoucher {
    private val digits = mapOf(
        "صفر" to "0", "واحد" to "1", "واحدة" to "1",
        "اثنان" to "2", "اثنين" to "2", "إثنين" to "2", "إثنان" to "2",
        "اتنين" to "2", "إتنين" to "2", "اثنتان" to "2", "اثنتين" to "2", "إثنتان" to "2", "إثنتين" to "2",
        "ثلاثة" to "3", "ثلاث" to "3", "ثلاثه" to "3",
        "أربعة" to "4", "اربعة" to "4", "أربعه" to "4", "اربعه" to "4",
        "خمسة" to "5", "خمسه" to "5", "ستة" to "6", "سته" to "6",
        "سبعة" to "7", "سبعه" to "7", "ثمانية" to "8", "ثمانيه" to "8",
        "ثمان" to "8", "ثماني" to "8", "تسعة" to "9", "تسعه" to "9",
        "zero" to "0", "one" to "1", "two" to "2", "three" to "3", "four" to "4",
        "five" to "5", "six" to "6", "seven" to "7", "eight" to "8", "nine" to "9"
    )
    fun candidate(alternatives: List<String>): String? {
        if (alternatives.isEmpty() || alternatives.size > 5) return null
        return alternatives.map { parse(it) ?: return null }.distinct().singleOrNull()
    }
    /** Alternatives are never chosen automatically. The user must select one.
     * Ignore invalid transcripts without inferring digits from them.
     */
    fun reviewOptions(alternatives: List<String>): List<String> {
        if (alternatives.isEmpty() || alternatives.size > 5 ||
            alternatives.any { it.length > 512 }) return emptyList()
        return alternatives.mapNotNull(::parse).distinct()
    }
    private fun parse(raw: String): String? {
        if (raw.length > 512 || VoucherInput.hasInvalidCharacters(raw, rejectFormat = true)) return null
        val tokens = VoucherInput.normalize(raw).trim(' ', '\u00A0')
            .lowercase(java.util.Locale.ROOT).split(Regex("[ \\u00A0]+"))
        val number = buildString {
            for (token in tokens) {
                if (token.isEmpty()) return null
                if (token.all { it in '0'..'9' }) append(token)
                else {
                    // Strip only ordinary Arabic vowel marks on Arabic word tokens.
                    // Numeric tokens and mixed scripts remain subject to strict parsing.
                    val word = if (token.all { it in 'ء'..'ي' || it in '\u064B'..'\u0652' })
                        token.filterNot { it in '\u064B'..'\u0652' } else token
                    append(digits[word] ?: return null)
                }
            }
        }
        return number.takeIf { it.length in 4..32 }
    }
}


/** A review belongs to one completed recognition, not equal text from another attempt.
 * Only explicit selection of a displayed option is accepted. No raw transcript retained.
 */
internal class SpokenReview private constructor(val options: List<String>) {
    fun select(current: SpokenReview?, index: Int): String? =
        if (current === this) options.getOrNull(index) else null

    override fun toString(): String = "SpokenReview(redacted)"

    companion object {
        fun from(alternatives: List<String>): SpokenReview? =
            SpokenVoucher.reviewOptions(alternatives).takeIf { it.isNotEmpty() }?.let(::SpokenReview)
    }
}
