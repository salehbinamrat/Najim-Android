package com.najim.android.domain

import org.junit.Assert.*
import org.junit.Test

class SpokenVoucherTest {
    @Test fun ArabicAndEnglishDigitsKeepLeadingZeros() {
        assertEquals("001234", SpokenVoucher.candidate(listOf("صفر صفر واحد اثنين ثلاثة أربعة", "٠٠١٢٣٤")))
        assertEquals("0012", SpokenVoucher.candidate(listOf("zero zero one two", "۰۰۱۲")))
    }
    @Test fun conflictsAndSentencesAreRejected() {
        for (values in listOf(listOf("1234", "1235"), listOf("رقم الكرت 1234"),
            listOf("ألف ومئتان"), listOf("12-34"), listOf("12\u200b34"), listOf("12\n34"),
            listOf("123"), listOf("1".repeat(33)), listOf("1234", "unknown"))) {
            assertNull(SpokenVoucher.candidate(values))
        }
    }
    @Test fun noUnboundedAlternativesOrInput() {
        assertNull(SpokenVoucher.candidate(emptyList()))
        assertNull(SpokenVoucher.candidate(List(6) { "1234" }))
        assertNull(SpokenVoucher.candidate(listOf(" ".repeat(513) + "1234")))
    }
    @Test fun explicitReviewOffersDistinctValidAlternativesWithoutGuessing() {
        assertEquals(listOf("0012", "0013"),
            SpokenVoucher.reviewOptions(listOf("٠٠١٢", "zero zero one two", "0013", "unknown")))
        assertTrue(SpokenVoucher.reviewOptions(List(6) { "1234" }).isEmpty())
        assertTrue(SpokenVoucher.reviewOptions(listOf("1234", " ".repeat(513))).isEmpty())
    }

    @Test fun explicitArabicSpellingVariantsKeepLeadingZeros() {
        assertEquals("0023456789", SpokenVoucher.candidate(listOf(
            "صفر صفر إثنتين ثلاثه اربعه خمسه سته سبعه ثمانيه تسعه")))
        assertEquals("0028", SpokenVoucher.candidate(listOf("صفر صفر اثنتان ثماني")))
        assertEquals("0012", SpokenVoucher.candidate(listOf("zero\u00A0zero ONE TWO")))
    }

    @Test fun noHomophoneGuessingOrNumericExpansion() {
        for (line in listOf("oh oh one two", "zero zero won too", "double zero one two",
            "صفرين واحد اثنين", "صفر صفر اثنا عشر", "٠٠١٢\u202E", "12\uD834\uDD7334",
            "12\uFFFD34", "12\uD80034", "1234\t", "zero, zero one two"))
            assertNull(line, SpokenVoucher.candidate(listOf(line)))
    }

    @Test fun normalizationIndependentOfDeviceLocale() {
        val previous = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale("tr", "TR"))
            assertEquals("0069", SpokenVoucher.candidate(listOf("ZERO ZERO SIX NINE")))
        } finally { java.util.Locale.setDefault(previous) }
    }

    @Test fun reviewPreservesDistinctOptionsAndRequiresExplicitIndex() {
        val review = requireNotNull(SpokenReview.from(listOf("٠٠١٢", "zero zero one two", "0013", "unknown")))
        assertEquals(listOf("0012", "0013"), review.options)
        assertEquals("0013", review.select(review, 1))
        assertNull(review.select(review, -1))
        assertNull(review.select(review, 2))
        assertEquals("SpokenReview(redacted)", review.toString())
    }

    @Test fun staleReviewCannotSelectEvenIdenticalNewOptions() {
        val old = requireNotNull(SpokenReview.from(listOf("0012")))
        val next = requireNotNull(SpokenReview.from(listOf("0012")))
        assertNull(old.select(next, 0))
        assertNull(old.select(null, 0))
        assertEquals("0012", next.select(next, 0))
    }

    @Test fun noReviewForInvalidOrExcessiveTranscripts() {
        assertNull(SpokenReview.from(listOf("double zero one two", "123")))
        assertNull(SpokenReview.from(List(6) { "0012" }))
        assertNull(SpokenReview.from(listOf("0012", " ".repeat(513))))
    }
    @Test fun vocalizedArabicDigitsAndCommonDialectRemainExplicitReviewOptions() {
        val review = requireNotNull(SpokenReview.from(listOf("صِفْر صِفْر وَاحِد اِتْنِين", "٠٠١٣")))
        assertEquals(listOf("0012", "0013"), review.options)
        assertEquals("0012", review.select(review, 0))
    }

    @Test fun vowelMarksDoNotSanitizeMixedOrNumericTokens() {
        for (line in listOf("00\u064e12", "صِفْر صفر one\u064e two", "صفر صفر اثنا عشر", "صفر صفر واحـد اثنين"))
            assertNull(line, SpokenVoucher.candidate(listOf(line)))
    }
}
