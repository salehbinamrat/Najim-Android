package com.najim.android.feedback

import com.najim.android.auth.DataAmount
import com.najim.android.auth.SessionDisplay
import com.najim.android.auth.SessionMetrics

/** Typed metrics only; no account, raw page strings, or credential data. */
internal object SessionSpeech {
    private val amountPattern = Regex("""([0-9]{1,19}(?:\.[0-9]{1,3})?) (B|KB|MB|GB|TB|KiB|MiB|GiB|TiB|PiB|EiB)""")
    private val units = mapOf("B" to "بايت", "KB" to "كيلوبايت", "MB" to "ميجابايت",
        "GB" to "جيجابايت", "TB" to "تيرابايت", "KiB" to "كيبي بايت",
        "MiB" to "ميبي بايت", "GiB" to "جيبي بايت", "TiB" to "تيبي بايت",
        "PiB" to "بيبي بايت", "EiB" to "إكسي بايت")
    private fun amount(value: DataAmount?): String {
        val match = SessionDisplay.amount(value)?.let(amountPattern::matchEntire) ?: return "غير متاح"
        val number = match.groupValues[1]
        val unit = match.groupValues[2]
        if (number.substringBefore('.').toLongOrNull() == null ||
            (unit == "B" && (value?.exactBytes == null || '.' in number))) return "غير متاح"
        // Converted byte counters and router-reported scaled units are rounded displays.
        val prefix = if (unit == "B") "" else "نحو "
        return prefix + number + " " + units.getValue(unit)
    }
    private fun duration(value: Long?): String {
        if (value == null || value !in 0..3_155_760_000L) return "غير متاح"
        return "${value / 3600} ساعة و ${value % 3600 / 60} دقيقة و ${value % 60} ثانية"
    }
    fun summary(metrics: SessionMetrics, legacy: Boolean = false): String = listOf(
        if (legacy) "بيانات آخر تحديث عبر اتصال غير مشفر، لا يمكن تأكيد هوية البوابة"
        else "بيانات آخر تحديث للجلسة",
        "الرصيد المتبقي: " + if (metrics.remainingTotalUnlimited && metrics.remainingTotal == null)
            "غير محدود" else amount(metrics.remainingTotal),
        "المتبقي للتنزيل: " + amount(metrics.remainingDownload),
        "المتبقي للرفع: " + amount(metrics.remainingUpload),
        "الوقت المتبقي: " + if (metrics.timeLeftUnlimited && metrics.timeLeftSeconds == null)
            "غير محدود" else duration(metrics.timeLeftSeconds?.takeIf { it > 0L }),
        "مدة الاتصال: " + duration(metrics.uptimeSeconds),
        "إجمالي الاستهلاك: " + amount(SessionDisplay.total(metrics)),
        "التنزيل: " + amount(metrics.downloaded),
        "الرفع: " + amount(metrics.uploaded)
    ).joinToString(". ")
}
