package fi.vladi.tarkastussite

import android.content.Context
import org.json.JSONObject

/** Device preference only: deliberately outside the settings and project ZIP. */
internal object SiteGuidePreference {
    const val PREFS = "site_guide"
    const val DONT_SHOW = "dont_show_again"

    fun isSuppressed(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(DONT_SHOW, false)

    fun suppress(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(DONT_SHOW, true).apply()
    }
}

/** A native, local reader. These assets contain plain text, never HTML or external loads. */
internal object SiteGuide {
    private val chapterIds = listOf("start", "profile", "calendar", "diary", "time", "plan", "cost",
        "stock", "safety", "pdf", "backup", "drive", "account")

    data class Chapter(val id: String, val heading: String, val paragraphs: List<String>)
    data class Manual(val title: String, val intro: String, val contents: String, val chapters: List<Chapter>)

    fun load(context: Context, language: String): Manual? {
        val locale = language.takeIf { it in Labels.names } ?: "en"
        return runCatching { read(context, locale) }.getOrNull()
            ?: if (locale == "en") null else runCatching { read(context, "en") }.getOrNull()
    }

    private fun read(context: Context, locale: String): Manual {
        val data = context.assets.open("site_manual/$locale.json").bufferedReader(Charsets.UTF_8)
            .use { JSONObject(it.readText()) }
        val chapters = data.getJSONArray("chapters")
        require(chapters.length() == chapterIds.size)
        fun text(key: Int) = Labels.text(locale, key)
        val parsed = chapterIds.mapIndexed { index, id ->
            val chapter = chapters.getJSONObject(index)
            require(chapter.getString("id") == id)
            val heading = if(id=="drive")CommonDrivePdf.openLabel(locale) else chapter.getString("heading")
            val paragraphs = when (id) {
                "backup" -> listOf(
                    "${text(3)} → ${SiteBackupLabels.title(locale)} → ${text(263)} (Premium)",
                    text(265),
                    "${text(3)} → ${SiteBackupLabels.title(locale)} → ${text(264)}",
                    text(266),
                    "${text(370)}: ${text(371)}"
                )
                "drive" -> {
                    val copy = DriveWorkspaceLabels.get(locale)
                    listOf(
                        "${text(3)} → Google Drive → ${copy.chooseFolder}",
                        text(365),
                        "${CommonDrivePdf.publishLabel(locale)}  ·  ${CommonDrivePdf.openLabel(locale)}",
                        CommonDrivePdf.scopeLabel(locale),
                        "${text(370)}: ${text(371)}"
                    )
                }
                else -> chapter.getJSONArray("body").let { array -> List(array.length()) { array.getString(it) } }
            }
            require(heading.isNotBlank() && paragraphs.isNotEmpty() && paragraphs.none(String::isBlank))
            Chapter(id, heading, paragraphs)
        }
        return Manual(data.getString("title"), data.getString("intro"), data.getString("contents"), parsed)
    }
}
