package fi.vladi.tarkastussite

internal object DiaryLinkLabels {
    private val rows=mapOf(
        "en" to "Linked records (current data)",
        "fi" to "Linkitetyt merkinnät (nykyiset tiedot)",
        "sv" to "Länkade poster (aktuella uppgifter)",
        "nb" to "Tilknyttede oppføringer (gjeldende data)",
        "da" to "Tilknyttede poster (aktuelle data)",
        "et" to "Seotud kirjed (praegused andmed)",
        "lv" to "Saistītie ieraksti (aktuālie dati)",
        "lt" to "Susiję įrašai (dabartiniai duomenys)",
        "ru" to "Связанные записи (текущие данные)",
        "fr" to "Enregistrements liés (données actuelles)",
        "es" to "Registros vinculados (datos actuales)",
        "it" to "Registrazioni collegate (dati attuali)",
        "de" to "Verknüpfte Einträge (aktuelle Daten)",
        "pl" to "Powiązane wpisy (bieżące dane)",
        "pt" to "Registos associados (dados atuais)",
        "cs" to "Propojené záznamy (aktuální údaje)",
        "ro" to "Înregistrări asociate (date curente)",
        "hu" to "Kapcsolódó bejegyzések (aktuális adatok)",
        "el" to "Συνδεδεμένες εγγραφές (τρέχοντα δεδομένα)",
        "sk" to "Prepojené záznamy (aktuálne údaje)",
        "bg" to "Свързани записи (текущи данни)",
        "hr" to "Povezani zapisi (trenutačni podaci)",
        "sl" to "Povezani zapisi (trenutni podatki)",
        "uk" to "Пов’язані записи (поточні дані)",
        "is" to "Tengdar færslur (núverandi gögn)"
    )
    fun title(language:String)=rows[language] ?: rows.getValue("en")
    fun complete()=rows.keys==Labels.names.keys && rows.values.all(String::isNotBlank)
}
