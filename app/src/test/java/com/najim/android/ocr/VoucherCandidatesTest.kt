package com.najim.android.ocr

import org.junit.Assert.*
import org.junit.Test

class VoucherCandidatesTest {
    private fun candidate(vararg lines: String, bounds: ScanBounds = ScanBounds()): String? =
        (VoucherCandidates.extract(lines.toList(), bounds) as? ScanSuggestion.Candidate)?.value

    @Test fun preservesLeadingZeros() = assertEquals("000123", candidate("000123"))
    @Test fun arabicIndicDigitsNormalized() = assertEquals("001234", candidate("٠٠١٢٣٤"))
    @Test fun persianDigitsNormalized() = assertEquals("001234", candidate("۰۰۱۲۳۴"))
    @Test fun mixedDigitScriptsNormalized() = assertEquals("012345", candidate("0١۲3٤5"))
    @Test fun explicitEnglishLabel() = assertEquals("000123", candidate("Voucher code: 000123"))
    @Test fun explicitArabicLabel() = assertEquals("000123", candidate("رقم الكرت: ٠٠٠١٢٣"))
    @Test fun noJoiningGroupsOrLines() {
        assertNull(candidate("12 3456"))
        assertNull(candidate("12", "34"))
        assertNull(candidate("1234-5678"))
    }
    @Test fun noLetterToDigitGuessing() {
        assertNull(candidate("00O123"))
        assertNull(candidate("AB123456"))
        assertNull(candidate("123456I"))
    }
    @Test fun noDatesAmountsOrPhoneLabels() {
        for (line in listOf("2026/11/27", "5000 YER", "Price: 1000", "Phone: 777123456",
            "السعر: 5000")) assertNull(candidate(line))
    }
    @Test fun distinctNumbersAreAmbiguousEvenIfOneLabeled() =
        assertEquals(ScanSuggestion.Ambiguous, VoucherCandidates.extract(listOf("123456", "PIN: 654321")))
    @Test fun repeatedSameValueIsOneSuggestion() = assertEquals("123456", candidate("123456", "PIN: ١٢٣٤٥٦"))
    @Test fun boundsDoNotTruncate() {
        assertNull(candidate("123456789", bounds = ScanBounds(4, 8)))
        assertEquals("123", candidate("123", bounds = ScanBounds(3, 3)))
    }
    @Test fun excessiveInputIsRejected() {
        assertEquals(ScanSuggestion.Ambiguous, VoucherCandidates.extract(List(257) { "123456" }))
        assertEquals(ScanSuggestion.Ambiguous, VoucherCandidates.extract(listOf("1".repeat(513))))
    }
    @Test fun invalidBoundsRejected() {
        for ((min, max) in listOf(0 to 4, 8 to 4, 1 to 129)) {
            assertThrows(IllegalArgumentException::class.java) { ScanBounds(min, max) }
        }
    }
    @Test fun candidateDoesNotExposeSecretInToString() =
        assertEquals("Candidate(redacted)", VoucherCandidates.extract(listOf("123456")).toString())
    @Test fun invisibleControlNotSilentlyRemoved() = assertNull(candidate("123\u200B456"))
    @Test fun noCandidateForBlankInput() = assertEquals(ScanSuggestion.None, VoucherCandidates.extract(listOf("", " ")))

    @Test fun additionalExplicitLabelsPreserveExactDigits() {
        for (line in listOf("Card number: 000123", "Voucher no.: 000123",
            "رقم البطاقة: ٠٠٠١٢٣", "رمز البطاقة：۰۰۰۱۲۳", "Card code: 000123"))
            assertEquals(line, "000123", candidate(line))
    }

    @Test fun damagedExplicitLabelCannotBeIgnoredBesideBareNumber() {
        for (damaged in listOf("PIN: 12 3456", "PIN: 00O123", "رقم الكرت: 12",
            "Voucher code:", "Card number: 1234-5678", "رقم البطاقة: 00\u200B1234")) {
            for (lines in listOf(listOf(damaged, "765432"), listOf("765432", damaged)))
                assertEquals(damaged, ScanSuggestion.Ambiguous, VoucherCandidates.extract(lines))
        }
    }

    @Test fun splitOrOversizedNumericLineCompetesRatherThanTruncating() {
        for (damaged in listOf("12 3456", "1234-5678", "1234–5678", "1".repeat(33),
            "123\u200B456", "123\uD834\uDD73456", "123\uFFFD456")) {
            assertEquals(damaged, ScanSuggestion.Ambiguous,
                VoucherCandidates.extract(listOf("765432", damaged)))
        }
    }

    @Test fun edgeControlsNeverSilentlyTrimmed() {
        for (line in listOf("\t000123", "000123\n", "PIN:\t000123", "000123\u0000")) {
            assertNull(line, candidate(line))
            assertEquals(ScanSuggestion.Ambiguous, VoucherCandidates.extract(listOf("765432", line)))
        }
        assertEquals("000123", candidate(" 000123\u00A0"))
    }

    @Test fun unrelatedLabelsAndShortNumbersDoNotOverrideValidCandidate() {
        assertEquals("000123", candidate("رقم الكرت: ٠٠٠١٢٣", "Price: 5000", "Phone: 777123456",
            "2026/11/27", "12", "Welcome", "Password: 123456"))
    }

    @Test fun damagedLinesAloneDoNotProduceCandidate() {
        assertEquals(ScanSuggestion.None, VoucherCandidates.extract(listOf("PIN: 00O123", "1234-5678")))
        assertEquals(ScanSuggestion.None, VoucherCandidates.extract(listOf("12", "34")))
    }

}
