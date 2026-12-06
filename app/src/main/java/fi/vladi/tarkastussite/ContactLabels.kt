package fi.vladi.tarkastussite

internal object ContactLabels {
    private val phones=mapOf(
        "en" to "Phone",
        "fi" to "Puhelin",
        "sv" to "Telefon",
        "nb" to "Telefon",
        "da" to "Telefon",
        "et" to "Telefon",
        "lv" to "Tālrunis",
        "lt" to "Telefonas",
        "ru" to "Телефон",
        "fr" to "Téléphone",
        "es" to "Teléfono",
        "it" to "Telefono",
        "de" to "Telefon",
        "pl" to "Telefon",
        "pt" to "Telefone",
        "cs" to "Telefon",
        "ro" to "Telefon",
        "hu" to "Telefon",
        "el" to "Τηλέφωνο",
        "sk" to "Telefón",
        "bg" to "Телефон",
        "hr" to "Telefon",
        "sl" to "Telefon",
        "uk" to "Телефон",
        "is" to "Sími"
    )
    fun phone(language:String)=phones[language] ?: phones.getValue("en")
    fun email(language:String)=Labels.text(language,357)
    fun complete()=phones.keys==Labels.names.keys && phones.values.all(String::isNotBlank)
}
