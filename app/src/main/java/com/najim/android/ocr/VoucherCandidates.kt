package com.najim.android.ocr

import com.najim.android.domain.VoucherInput

/** Suggestions only. Never silently correct, concatenate or submit a credential. */
internal sealed interface ScanSuggestion {
    data object None : ScanSuggestion
    data object Ambiguous : ScanSuggestion
    data object Unstable : ScanSuggestion
    data object Unsupported : ScanSuggestion
    class Candidate(val value: String) : ScanSuggestion {
        override fun toString() = "Candidate(redacted)"
    }
}

internal data class ScanBounds(val min: Int = 4, val max: Int = 32) {
    init { require(min in 1..128 && max in min..128) }
}

internal object VoucherCandidates {
    private val digits = Regex("[0-9]+")
    // Match only a complete recognized label, not a substring of a price or phone label.
    private val labeled = Regex(
        """(?:voucher(?:\s+(?:code|number|no\.?))?|card\s+(?:code|number)|pin|code|username|رقم\s+الكرت|رمز\s+الكرت|رقم\s+البطاقة|رمز\s+البطاقة|اسم\s+المستخدم)(?:\s*[:：]\s*(.*)|\s*)""",
        RegexOption.IGNORE_CASE
    )

    /** A split, oversized or contaminated numeric-looking line is competing
     * evidence, not something to concatenate or silently discard beside a candidate.
     * Ordinary date/price/phone labels and unrelated text remain ignored.
     */
    private fun suspiciousNumeric(line: String, bounds: ScanBounds): Boolean {
        if (line.count { it in '0'..'9' } < bounds.min) return false
        return line.codePointsCompatAll { point ->
            point in 48..57 || Character.isWhitespace(point) || Character.isSpaceChar(point) ||
                Character.isISOControl(point) || Character.getType(point) == Character.FORMAT.toInt() ||
                point == 0xFFFD || point in setOf(0x2D, 0x2010, 0x2011, 0x2013, 0x2014)
        }
    }

    private fun String.codePointsCompatAll(predicate: (Int) -> Boolean): Boolean {
        var index = 0
        while (index < length) {
            val point = Character.codePointAt(this, index)
            if (!predicate(point)) return false
            index += Character.charCount(point)
        }
        return true
    }

    fun extract(lines: List<String>, bounds: ScanBounds = ScanBounds()): ScanSuggestion {
        // Reject excessive OCR output instead of truncating it into a misleading candidate.
        if (lines.size > 256 || lines.any { it.length > 512 }) return ScanSuggestion.Ambiguous
        val candidates = linkedSetOf<String>()
        var competing = false
        for (raw in lines) {
            // Trim only ordinary layout spaces, never tabs/controls/format characters.
            val line = VoucherInput.normalize(raw).trim { it == ' ' || it == '\u00A0' }
            val label = labeled.matchEntire(line)
            val value = if (digits.matches(line)) line else label?.groupValues?.get(1)
            if (value != null && digits.matches(value) &&
                value.length in bounds.min..bounds.max &&
                !VoucherInput.hasInvalidCharacters(line, rejectFormat = true) &&
                VoucherInput.validate(value).error == null) {
                candidates.add(value)
            } else if (label != null || suspiciousNumeric(line, bounds)) {
                competing = true
            }
            if (candidates.size > 1 || (competing && candidates.isNotEmpty()))
                return ScanSuggestion.Ambiguous
        }
        return candidates.singleOrNull()?.let { ScanSuggestion.Candidate(it) } ?: ScanSuggestion.None
    }
}

/** One scanner session. Independent consecutive frames must agree before suggesting a number. */
internal class ScanStability(private val requiredFrames: Int = 3) {
    init { require(requiredFrames in 2..10) }
    private var previous: String? = null
    private var count = 0

    fun accept(suggestion: ScanSuggestion): ScanSuggestion {
        if (suggestion !is ScanSuggestion.Candidate) {
            reset()
            return suggestion
        }
        if (suggestion.value == previous) count = (count + 1).coerceAtMost(requiredFrames)
        else {
            previous = suggestion.value
            count = 1
        }
        return if (count >= requiredFrames) ScanSuggestion.Candidate(suggestion.value)
            else ScanSuggestion.Unstable
    }

    fun reset() {
        previous = null
        count = 0
    }
}
