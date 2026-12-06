package fi.vladi.tarkastussite

internal object DashboardLabels{
    private val next=mapOf(
        "en" to "Next 7 days",
        "fi" to "Seuraavat 7 päivää",
        "sv" to "Kommande 7 dagar",
        "nb" to "Neste 7 dager",
        "da" to "De næste 7 dage",
        "et" to "Järgmised 7 päeva",
        "lv" to "Nākamās 7 dienas",
        "lt" to "Artimiausios 7 dienos",
        "ru" to "Ближайшие 7 дней",
        "fr" to "Les 7 prochains jours",
        "es" to "Próximos 7 días",
        "it" to "Prossimi 7 giorni",
        "de" to "Nächste 7 Tage",
        "pl" to "Najbliższe 7 dni",
        "pt" to "Próximos 7 dias",
        "cs" to "Následujících 7 dní",
        "ro" to "Următoarele 7 zile",
        "hu" to "Következő 7 nap",
        "el" to "Επόμενες 7 ημέρες",
        "sk" to "Nasledujúcich 7 dní",
        "bg" to "Следващите 7 дни",
        "hr" to "Sljedećih 7 dana",
        "sl" to "Naslednjih 7 dni",
        "uk" to "Наступні 7 днів",
        "is" to "Næstu 7 dagar"
    )
    fun upcoming(language:String)=next[language] ?: next.getValue("en")
    fun complete()=next.keys==Labels.names.keys && next.values.all(String::isNotBlank)
}
