package fi.vladi.tarkastussite

internal object SiteBackupLabels {
    private val titles = mapOf(
        "en" to "Personal backups",
        "fi" to "Henkilökohtaiset varmuuskopiot",
        "sv" to "Personliga säkerhetskopior",
        "nb" to "Personlige sikkerhetskopier",
        "da" to "Personlige sikkerhedskopier",
        "et" to "Isiklikud varukoopiad",
        "lv" to "Personīgās dublējumkopijas",
        "lt" to "Asmeninės atsarginės kopijos",
        "ru" to "Личные резервные копии",
        "fr" to "Sauvegardes personnelles",
        "es" to "Copias de seguridad personales",
        "it" to "Backup personali",
        "de" to "Persönliche Sicherungskopien",
        "pl" to "Osobiste kopie zapasowe",
        "pt" to "Cópias de segurança pessoais",
        "cs" to "Osobní zálohy",
        "ro" to "Copii de rezervă personale",
        "hu" to "Személyes biztonsági mentések",
        "el" to "Προσωπικά αντίγραφα ασφαλείας",
        "sk" to "Osobné zálohy",
        "bg" to "Лични резервни копия",
        "hr" to "Osobne sigurnosne kopije",
        "sl" to "Osebne varnostne kopije",
        "uk" to "Особисті резервні копії",
        "is" to "Persónuleg öryggisafrit"
    )
    val languages: Set<String> get() = titles.keys
    fun title(language: String): String = titles[language] ?: titles.getValue("en")
}
