package fi.vladi.tarkastussite

internal object BackupLabels {
    private val savedLabels=mapOf(
        "en" to "Backup saved",
        "fi" to "Varmuuskopio tallennettu",
        "sv" to "Säkerhetskopian sparad",
        "nb" to "Sikkerhetskopien er lagret",
        "da" to "Sikkerhedskopien er gemt",
        "et" to "Varukoopia salvestatud",
        "lv" to "Dublējums saglabāts",
        "lt" to "Atsarginė kopija išsaugota",
        "ru" to "Резервная копия сохранена",
        "fr" to "Sauvegarde enregistrée",
        "es" to "Copia guardada",
        "it" to "Backup salvato",
        "de" to "Backup gespeichert",
        "pl" to "Kopia zapisana",
        "pt" to "Cópia guardada",
        "cs" to "Záloha uložena",
        "ro" to "Copie salvată",
        "hu" to "Biztonsági mentés elmentve",
        "el" to "Το αντίγραφο αποθηκεύτηκε",
        "sk" to "Záloha uložená",
        "bg" to "Копието е запазено",
        "hr" to "Sigurnosna kopija spremljena",
        "sl" to "Varnostna kopija shranjena",
        "uk" to "Резервну копію збережено",
        "is" to "Afrit vistað"
    )
    fun saved(language:String)=savedLabels[language] ?: savedLabels.getValue("en")
    fun complete()=savedLabels.keys==Labels.names.keys && savedLabels.values.all(String::isNotBlank)
}
