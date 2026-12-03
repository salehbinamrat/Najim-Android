package com.najim.android.auth

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** Rounded display values are not exact byte counters. */
internal data class DataAmount(val reported: String, val exactBytes: Long?)

internal data class SessionMetrics(
    val uploaded: DataAmount? = null,
    val downloaded: DataAmount? = null,
    val remainingTotal: DataAmount? = null,
    val remainingUpload: DataAmount? = null,
    val remainingDownload: DataAmount? = null,
    val uptimeSeconds: Long? = null,
    val timeLeftSeconds: Long? = null,
    val remainingTotalUnlimited: Boolean = false,
    val timeLeftUnlimited: Boolean = false
)

internal object StatusFields {
    private val hiddenStyle = Regex("""(?:^|;)\s*(?:display\s*:\s*none|visibility\s*:\s*hidden)\b""", RegexOption.IGNORE_CASE)
    private val amount = Regex("""([0-9]{1,19})(?:\.([0-9]{1,3}))?\s*(B|KB|MB|GB|TB|KiB|MiB|GiB|TiB|بايت|كيلو ?بايت|ميجا ?بايت|ميغا ?بايت|جيجا ?بايت|غيغا ?بايت|تيرا ?بايت)?""", RegexOption.IGNORE_CASE)
    private val duration = Regex("""(?:([0-9]{1,9})w)?(?:([0-9]{1,9})d)?(?:([0-9]{1,9})h)?(?:([0-9]{1,9})m)?(?:([0-9]{1,9})s)?""")
    private const val MAX_SECONDS = 3_155_760_000L

    private fun locallyVisible(element: Element): Boolean =
        element.tagName() !in setOf("script", "style", "template", "noscript", "textarea") &&
            !element.hasAttr("hidden") && !element.attr("aria-hidden").trim().equals("true", ignoreCase = true) &&
            !hiddenStyle.containsMatchIn(element.attr("style"))

    fun visible(element: Element): Boolean =
        locallyVisible(element) && element.parents().all(::locallyVisible)

    /** Conservative evidence text: reject concealed descendants rather than joining their text.
     * External stylesheets and arbitrary CSS are not evaluated by this parser.
     */
    fun visibleEvidence(element: Element): Boolean =
        visible(element) && element.getAllElements().all(::locallyVisible)

    fun rows(doc: Document, preserveValue: Boolean = false): List<Pair<String, String>> =
        doc.select("tr").filter(::visible).mapNotNull { row ->
            val cells = row.children().toList()
            if (cells.size != 2 || cells.any { it.tagName() !in setOf("td", "th") || !visibleEvidence(it) ||
                    it.select("[style]").any { child -> child !== it } }) null
            else {
                val value = if (preserveValue) cells[1].wholeText().trim { it in " \t\r\n" }
                    else cells[1].text().trim()
                val label = if (preserveValue) cells[0].wholeText().trim { it in " \t\r\n" }
                    else cells[0].text().trim()
                label.trimEnd(':').lowercase(java.util.Locale.ROOT) to value
            }
        }

    fun parse(doc: Document): SessionMetrics {
        val rows = rows(doc, preserveValue = true)
        fun values(vararg labels: String) = rows.filter { it.first in labels }.map { it.second }
        fun part(index: Int, vararg labels: String): List<String> = values(*labels).map {
            val pieces = it.split('/')
            if (pieces.size == 2) pieces[index].trim() else ""
        }
        // Bare numeric values are bytes only under explicitly byte-labelled fields.
        fun explicitAmount(value: String): String =
            if (value.trim().any { it.isLetter() }) value else ""
        fun <T> unique(values: List<String>, parse: (String) -> T?): T? {
            if (values.isEmpty()) return null
            val parsed = values.map { parse(it) ?: return null }
            return parsed.distinct().singleOrNull()
        }
        val totalValues = values("remain-bytes-total") +
            values("remaining data", "الرصيد المتبقي", "البيانات المتبقية", "حجم البيانات المتبقي",
                "المتبقي من البيانات", "التحميل المتبقي").map(::explicitAmount)
        val timeValues = values("session-time-left", "session-time-left-secs",
            "time left", "الوقت المتبقي", "الزمن المتبقي", "المدة المتبقية") +
            part(1, "connected / left", "connected/left")
        return SessionMetrics(
            uploaded = unique(values("bytes-in") + part(0, "bytes up / down", "bytes up/down") +
                values("upload", "uploaded", "الرفع", "البيانات المرفوعة", "حجم الرفع").map(::explicitAmount), ::parseAmount),
            downloaded = unique(values("bytes-out") + part(1, "bytes up / down", "bytes up/down") +
                values("download", "downloaded", "التنزيل", "التحميل", "البيانات المحملة", "حجم التنزيل").map(::explicitAmount), ::parseAmount),
            remainingTotal = unique(totalValues, ::parseAmount),
            remainingUpload = unique(values("remain-bytes-in") + values("remaining upload").map(::explicitAmount), ::parseAmount),
            remainingDownload = unique(values("remain-bytes-out") + values("remaining download").map(::explicitAmount), ::parseAmount),
            uptimeSeconds = unique(values("uptime", "uptime-secs", "connected", "مدة الاتصال", "وقت الاتصال", "الوقت المستهلك", "مدة الاستخدام") +
                part(0, "connected / left", "connected/left"), ::parseDuration),
            timeLeftSeconds = unique(timeValues, ::parseDuration)?.takeIf { it > 0L },
            remainingTotalUnlimited = totalValues.isNotEmpty() && totalValues.all(::explicitUnlimited),
            timeLeftUnlimited = timeValues.isNotEmpty() && timeValues.all(::explicitUnlimited)
        )
    }

    // Normalize only numeric metric text, never account identifiers or credentials.
    // Do not strip grouping separators or invisible characters.
    private fun metricDigits(value: String): String = buildString(value.length) {
        for (ch in value) append(when (ch) {
            in '٠'..'٩' -> '0' + (ch - '٠')
            in '۰'..'۹' -> '0' + (ch - '۰')
            '٫' -> '.'
            else -> ch
        })
    }

    // Only an explicit unlimited marker is evidence. Empty, zero and "---" are not.
    internal fun explicitUnlimited(value: String): Boolean =
        value.trim().equals("unlimited", ignoreCase = true) || value.trim() == "غير محدود"

    internal fun parseAmount(value: String): DataAmount? {
        val match = amount.matchEntire(metricDigits(value.trim())) ?: return null
        val integer = match.groupValues[1].toLongOrNull() ?: return null
        val fractional = match.groupValues[2]
        val unit = match.groupValues[3]
        if (unit.isEmpty() || unit.equals("B", true) || unit == "بايت") {
            if (fractional.isNotEmpty()) return null
            return DataAmount("$integer B", integer)
        }
        val number = if (fractional.isEmpty()) "$integer" else "$integer.$fractional"
        val canonicalUnit = when (unit.replace(" ", "")) {
            "كيلوبايت" -> "KB"
            "ميجابايت", "ميغابايت" -> "MB"
            "جيجابايت", "غيغابايت" -> "GB"
            "تيرابايت" -> "TB"
            else -> unit.uppercase(java.util.Locale.ROOT).replace("IB", "iB")
        }
        return DataAmount("$number $canonicalUnit", null)
    }

    internal fun parseDuration(value: String): Long? {
        val raw = metricDigits(value.trim())
        if (raw.isEmpty()) return null
        if (raw.all { it in '0'..'9' }) return raw.toLongOrNull()?.takeIf { it <= MAX_SECONDS }
        // RouterOS templates may emit one or two digits after a colon.
        val clock = Regex("""[0-9]{1,9}:[0-9]{1,2}(?::[0-9]{1,2})?""")
        if (clock.matches(raw)) {
            val parts = raw.split(':').map { it.toLong() }
            if (parts.drop(1).any { it >= 60 }) return null
            val total = parts.fold(0L) { sum, value -> sum * 60 + value }
            return total.takeIf { it <= MAX_SECONDS }
        }
        val match = duration.matchEntire(raw) ?: return null
        val factors = listOf(604800L, 86400L, 3600L, 60L, 1L)
        var seconds = 0L
        for ((i, factor) in factors.withIndex()) {
            val count = match.groupValues[i + 1].ifEmpty { "0" }.toLong()
            seconds += count * factor
            if (seconds > MAX_SECONDS) return null
        }
        return seconds
    }
}
