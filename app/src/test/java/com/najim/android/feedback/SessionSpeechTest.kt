package com.najim.android.feedback

import com.najim.android.auth.DataAmount
import com.najim.android.auth.SessionMetrics
import org.junit.Assert.*
import org.junit.Test

class SessionSpeechTest {
    @Test fun readsTypedMetricsOnly() {
        val speech = SessionSpeech.summary(SessionMetrics(
            remainingTotal = DataAmount("not trusted", 1572864L),
            timeLeftSeconds = 3661L, downloaded = DataAmount("2.5 GB", null)))
        assertTrue(speech.contains("1.50 ميبي بايت"))
        assertTrue(speech.contains("1 ساعة و 1 دقيقة و 1 ثانية"))
        assertTrue(speech.contains("2.5 جيجابايت"))
        assertFalse(speech.contains("not trusted"))
    }
    @Test fun malformedAndMissingDataAreNotInventedOrSpoken() {
        val speech = SessionSpeech.summary(SessionMetrics(
            uploaded = DataAmount("account secret", null), uptimeSeconds = -1))
        assertFalse(speech.contains("account secret"))
        assertTrue(speech.contains("غير متاح"))
    }

    @Test fun roundedValuesAreMarkedAndExactZeroIsNotInventedTime() {
        val speech = SessionSpeech.summary(SessionMetrics(
            remainingTotal = DataAmount("0 B", 0),
            downloaded = DataAmount("2.5 GB", null),
            timeLeftSeconds = 0, uptimeSeconds = 0))
        assertTrue(speech.contains("الرصيد المتبقي: 0 بايت"))
        assertTrue(speech.contains("التنزيل: نحو 2.5 جيجابايت"))
        assertTrue(speech.contains("الوقت المتبقي: غير متاح"))
        assertTrue(speech.contains("مدة الاتصال: 0 ساعة و 0 دقيقة و 0 ثانية"))
        assertTrue(speech.contains("إجمالي الاستهلاك: غير متاح"))
    }

    @Test fun malformedByteAndOverflowValuesNeverSpoken() {
        for (reported in listOf("1.5 B", "12 B", "9999999999999999999 GB", "1 GB secret")) {
            val speech = SessionSpeech.summary(SessionMetrics(remainingTotal = DataAmount(reported, null)))
            assertTrue(reported, speech.contains("الرصيد المتبقي: غير متاح"))
        }
        val speech = SessionSpeech.summary(SessionMetrics(
            uploaded = DataAmount("ignored", Long.MAX_VALUE),
            downloaded = DataAmount("ignored", 1)))
        assertTrue(speech.contains("إجمالي الاستهلاك: غير متاح"))
    }

    @Test fun legacySummaryExplicitlyQualifiesEvidence() {
        val metrics = SessionMetrics(remainingTotal = DataAmount("ignored", 1024))
        val speech = SessionSpeech.summary(metrics, legacy = true)
        assertTrue(speech.contains("اتصال غير مشفر"))
        assertTrue(speech.contains("لا يمكن تأكيد هوية البوابة"))
        assertTrue(speech.contains("نحو 1.00 كيبي بايت"))
        assertFalse(SessionSpeech.summary(metrics).contains("غير مشفر"))
    }

    @Test fun readsExplicitDirectionalBalancesWithoutInventingTotal() {
        val speech = SessionSpeech.summary(SessionMetrics(
            remainingUpload = DataAmount("ignored", 42),
            remainingDownload = DataAmount("2 GB", null)))
        assertTrue(speech.contains("الرصيد المتبقي: غير متاح"))
        assertTrue(speech.contains("المتبقي للرفع: 42 بايت"))
        assertTrue(speech.contains("المتبقي للتنزيل: نحو 2 جيجابايت"))
    }
    @Test fun unlimitedQuotaSpokenOnlyWhenExplicit() {
        val speech = SessionSpeech.summary(SessionMetrics(remainingTotalUnlimited = true, timeLeftUnlimited = true))
        assertTrue(speech.contains("الرصيد المتبقي: غير محدود"))
        assertTrue(speech.contains("الوقت المتبقي: غير محدود"))
        assertFalse(SessionSpeech.summary(SessionMetrics()).contains("غير محدود"))
    }
}
