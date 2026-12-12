package fi.vladi.tarkastussite

/** Copy for stopped timer drafts; these are not saved timesheet rows. */
internal object CrewDraftLabels {
    data class Copy(val pending:String,val discard:String)
    private val copies=mapOf(
        "en" to Copy("Shift not saved","Discard draft"),
        "fi" to Copy("Työvuoroa ei tallennettu","Hylkää luonnos"),
        "ru" to Copy("Смена не сохранена","Удалить черновик"),
        "et" to Copy("Vahetus pole salvestatud","Kustuta mustand"),
        "sv" to Copy("Arbetspasset har inte sparats","Kassera utkastet"),
        "nb" to Copy("Skiftet er ikke lagret","Forkast utkast"),
        "da" to Copy("Vagten er ikke gemt","Kassér kladden"),
        "de" to Copy("Schicht nicht gespeichert","Entwurf verwerfen"),
        "fr" to Copy("Journée non enregistrée","Supprimer le brouillon"),
        "es" to Copy("Turno no guardado","Descartar borrador"),
        "it" to Copy("Turno non salvato","Scarta bozza"),
        "pl" to Copy("Zmiana nie została zapisana","Odrzuć szkic"),
        "lt" to Copy("Pamaina neišsaugota","Atmesti juodraštį"),
        "lv" to Copy("Maiņa nav saglabāta","Atmest melnrakstu"),
        "nl" to Copy("Dienst niet opgeslagen","Concept verwijderen"),
        "pt" to Copy("Turno não guardado","Descartar rascunho"),
        "cs" to Copy("Směna nebyla uložena","Zahodit koncept"),
        "sk" to Copy("Zmena nebola uložená","Zahodiť koncept"),
        "hu" to Copy("A műszak nincs mentve","Piszkozat törlése"),
        "ro" to Copy("Tura nu a fost salvată","Șterge schița"),
        "bg" to Copy("Смяната не е запазена","Изтрий черновата"),
        "hr" to Copy("Smjena nije spremljena","Odbaci nacrt"),
        "sl" to Copy("Izmena ni shranjena","Zavrzi osnutek"),
        "el" to Copy("Η βάρδια δεν αποθηκεύτηκε","Διαγραφή προχείρου"),
        "uk" to Copy("Зміну не збережено","Видалити чернетку"),
        "is" to Copy("Vaktin var ekki vistuð","Henda uppkasti")
    )
    fun get(language:String):Copy=copies[language] ?: copies.getValue("en")
    fun complete():Boolean=copies.keys==Labels.names.keys && copies.values.all{it.pending.isNotBlank() && it.discard.isNotBlank()}
}
