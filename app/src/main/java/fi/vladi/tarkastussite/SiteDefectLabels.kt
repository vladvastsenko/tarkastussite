package fi.vladi.tarkastussite

internal object SiteDefectLabels {
    const val TITLE = 389
    const val CATEGORY = 390
    data class Copy(val title:String,val category:String,val defect:String,val violation:String)
    private val rows=mapOf(
        "en" to Copy("Defects and violations","Type","Defect","Violation"),
        "fi" to Copy("Viat ja rikkomukset","Tyyppi","Vika","Rikkomus"),
        "sv" to Copy("Fel och överträdelser","Typ","Fel","Överträdelse"),
        "nb" to Copy("Feil og brudd","Type","Feil","Brudd"),
        "da" to Copy("Fejl og overtrædelser","Type","Fejl","Overtrædelse"),
        "et" to Copy("Puudused ja rikkumised","Liik","Puudus","Rikkumine"),
        "lv" to Copy("Defekti un pārkāpumi","Veids","Defekts","Pārkāpums"),
        "lt" to Copy("Defektai ir pažeidimai","Tipas","Defektas","Pažeidimas"),
        "ru" to Copy("Дефекты и нарушения","Тип","Дефект","Нарушение"),
        "fr" to Copy("Défauts et infractions","Type","Défaut","Infraction"),
        "es" to Copy("Defectos e infracciones","Tipo","Defecto","Infracción"),
        "it" to Copy("Difetti e violazioni","Tipo","Difetto","Violazione"),
        "de" to Copy("Mängel und Verstöße","Art","Mangel","Verstoß"),
        "pl" to Copy("Usterki i naruszenia","Typ","Usterka","Naruszenie"),
        "pt" to Copy("Defeitos e infrações","Tipo","Defeito","Infração"),
        "cs" to Copy("Vady a porušení","Typ","Vada","Porušení"),
        "ro" to Copy("Defecte și abateri","Tip","Defect","Abatere"),
        "hu" to Copy("Hibák és szabályszegések","Típus","Hiba","Szabályszegés"),
        "el" to Copy("Ελαττώματα και παραβάσεις","Τύπος","Ελάττωμα","Παράβαση"),
        "sk" to Copy("Chyby a porušenia","Typ","Chyba","Porušenie"),
        "bg" to Copy("Дефекти и нарушения","Вид","Дефект","Нарушение"),
        "hr" to Copy("Nedostaci i prekršaji","Vrsta","Nedostatak","Prekršaj"),
        "sl" to Copy("Napake in kršitve","Vrsta","Napaka","Kršitev"),
        "uk" to Copy("Дефекти й порушення","Тип","Дефект","Порушення"),
        "is" to Copy("Gallar og brot","Tegund","Galli","Brot"),
    )
    fun get(language:String)=rows[language] ?: rows.getValue("en")
    fun complete()=rows.keys==Labels.names.keys && rows.values.all{
        listOf(it.title,it.category,it.defect,it.violation).all(String::isNotBlank)
    }
}
