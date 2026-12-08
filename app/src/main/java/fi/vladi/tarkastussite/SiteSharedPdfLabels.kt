package fi.vladi.tarkastussite

internal object SiteSharedPdfLabels {
    private val rows = mapOf(
        "en" to ("Choose shared folder" to "Upload ready PDFs in Google Drive. Site only opens PDFs from the shared folder."),
        "fi" to ("Valitse jaettu kansio" to "Lataa valmiit PDF-tiedostot Google Drivessa. Site vain avaa jaetun kansion PDF-tiedostot."),
        "sv" to ("Välj delad mapp" to "Ladda upp färdiga PDF-filer i Google Drive. Site öppnar bara PDF-filer från den delade mappen."),
        "nb" to ("Velg delt mappe" to "Last opp ferdige PDF-filer i Google Drive. Site åpner bare PDF-filer fra den delte mappen."),
        "da" to ("Vælg delt mappe" to "Upload færdige PDF-filer i Google Drive. Site åbner kun PDF-filer fra den delte mappe."),
        "et" to ("Vali jagatud kaust" to "Laadi valmis PDF-id üles Google Drive’is. Site avab jagatud kaustast ainult PDF-e."),
        "lv" to ("Izvēlēties koplietoto mapi" to "Augšupielādējiet gatavus PDF failus Google Drive. Site no koplietotās mapes tikai atver PDF failus."),
        "lt" to ("Pasirinkti bendrinamą aplanką" to "Paruoštus PDF įkelkite per „Google Drive“. „Site“ bendrinamame aplanke tik atveria PDF failus."),
        "ru" to ("Выбрать общую папку" to "Загружайте готовые PDF через Google Drive. В Site общая папка доступна только для просмотра PDF."),
        "fr" to ("Choisir le dossier partagé" to "Importez les PDF terminés dans Google Drive. Site ouvre seulement les PDF du dossier partagé."),
        "es" to ("Elegir carpeta compartida" to "Sube los PDF terminados con Google Drive. Site solo abre los PDF de la carpeta compartida."),
        "it" to ("Scegli cartella condivisa" to "Carica i PDF pronti tramite Google Drive. Site apre soltanto i PDF della cartella condivisa."),
        "de" to ("Freigegebenen Ordner auswählen" to "Fertige PDFs über Google Drive hochladen. Site öffnet nur PDFs aus dem freigegebenen Ordner."),
        "pl" to ("Wybierz folder udostępniony" to "Przesyłaj gotowe pliki PDF przez Dysk Google. Site tylko otwiera pliki PDF z udostępnionego folderu."),
        "pt" to ("Escolher pasta partilhada" to "Carregue os PDF concluídos através do Google Drive. O Site apenas abre os PDF da pasta partilhada."),
        "cs" to ("Vybrat sdílenou složku" to "Hotové soubory PDF nahrajte přes Disk Google. Site soubory PDF ve sdílené složce pouze otevírá."),
        "ro" to ("Alege dosarul partajat" to "Încarcă fișierele PDF gata în Google Drive. Site doar deschide PDF-urile din dosarul partajat."),
        "hu" to ("Megosztott mappa kiválasztása" to "A kész PDF-eket a Google Drive-ban töltsd fel. A Site csak megnyitja a megosztott mappában lévő PDF-eket."),
        "el" to ("Επιλογή κοινόχρηστου φακέλου" to "Ανεβάστε τα έτοιμα PDF μέσω του Google Drive. Το Site ανοίγει μόνο τα PDF του κοινόχρηστου φακέλου."),
        "sk" to ("Vybrať zdieľaný priečinok" to "Hotové súbory PDF nahrajte cez Disk Google. Site súbory PDF v zdieľanom priečinku iba otvára."),
        "bg" to ("Избор на споделена папка" to "Качвайте готовите PDF файлове през Google Drive. Site само отваря PDF файловете от споделената папка."),
        "hr" to ("Odaberi dijeljenu mapu" to "Gotove PDF-ove učitajte putem Google diska. Site samo otvara PDF-ove iz dijeljene mape."),
        "sl" to ("Izberi mapo v skupni rabi" to "Končane PDF-je naložite prek storitve Google Drive. Site samo odpre PDF-je iz mape v skupni rabi."),
        "uk" to ("Вибрати спільну папку" to "Завантажуйте готові PDF через Google Drive. У Site спільна папка доступна лише для перегляду PDF."),
        "is" to ("Velja samnýtta möppu" to "Hladdu fullgerðum PDF-skrám upp í Google Drive. Site opnar aðeins PDF-skrár úr samnýttu möppunni.")
    )
    val languages: Set<String> get() = rows.keys
    private fun row(language: String) = rows[language.substringBefore('-')] ?: rows.getValue("en")
    fun choose(language: String) = row(language).first
    fun hint(language: String) = row(language).second
}
