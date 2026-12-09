package fi.vladi.tarkastussite

import java.text.Normalizer
import java.time.LocalDate

/** Display names are separate from UUID-based temporary cache files. */
internal object SiteExportName {
    private val forbidden = "/\\:*?\"<>|"

    private fun clean(value: String, byteLimit: Int): String {
        val normalized = Normalizer.normalize(value, Normalizer.Form.NFC)
        var used = 0
        return buildString {
            val points = normalized.codePoints().iterator()
            while (points.hasNext()) {
                val cp = points.nextInt()
                if (Character.getType(cp) == Character.FORMAT.toInt() ||
                    Character.getType(cp) == Character.SURROGATE.toInt()) continue
                val safe = when {
                    Character.isISOControl(cp) || Character.isWhitespace(cp) || Character.isSpaceChar(cp) -> ' '.code
                    cp <= Char.MAX_VALUE.code && cp.toChar() in forbidden -> '-'.code
                    else -> cp
                }
                if(safe == ' '.code && (isEmpty() || last() == ' ')) continue
                val size = when { safe < 0x80 -> 1; safe < 0x800 -> 2; safe < 0x10000 -> 3; else -> 4 }
                if (used + size > byteLimit) break
                appendCodePoint(safe)
                used += size
            }
        }.trim(' ', '.', '-')
    }

    fun create(project: String?, type: String, date: LocalDate, extension: String = "pdf"): String {
        require(extension in setOf("pdf", "xlsx", "zip"))
        val doc = clean(type, 95).ifEmpty { "Tarkastus" }
        val subject = clean(project.orEmpty(), 95)
        return listOf(subject, doc, date.toString()).filter { it.isNotEmpty() }.joinToString("_") + "." + extension
    }

    fun pdfCopy(name: String): String {
        val stem = if (name.endsWith(".pdf", ignoreCase = true)) name.dropLast(4) else name
        return clean(stem, 210).ifEmpty { "Tarkastus" } + ".pdf"
    }

    fun validSharedPdfName(name: String) = name == pdfCopy(name) && !CommonDrivePdf.temporaryPdf(name)

    fun availablePdfName(requested: String, exists: (String) -> Boolean): String {
        require(validSharedPdfName(requested))
        if (!exists(requested)) return requested
        val stem = requested.dropLast(4)
        for (number in 2..1000) {
            val suffix = " ($number)"
            val candidate = clean(stem, 210 - suffix.length) + suffix + ".pdf"
            if (!exists(candidate)) return candidate
        }
        error("Too many copies with the same name")
    }

    fun singleDay(dates: Iterable<String>, today: LocalDate): LocalDate =
        dates.toSet().singleOrNull()?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: today
}
