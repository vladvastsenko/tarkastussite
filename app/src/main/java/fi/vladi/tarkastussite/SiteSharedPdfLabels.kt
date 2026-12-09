package fi.vladi.tarkastussite

internal object SiteSharedPdfLabels {
    private val rows = mapOf(
        "en" to ("Choose shared folder" to "Only finished PDFs go in the shared folder. Editable records stay private."),
        "fi" to ("Valitse jaettu kansio" to "Jaettuun kansioon tallennetaan vain valmiita PDF-tiedostoja. Muokattavat tiedot pysyvät yksityisinä."),
        "sv" to ("Välj delad mapp" to "Spara endast färdiga PDF-filer i den delade mappen. Redigerbara uppgifter förblir privata."),
        "nb" to ("Velg delt mappe" to "Lagre bare ferdige PDF-filer i den delte mappen. Redigerbare opplysninger forblir private."),
        "da" to ("Vælg delt mappe" to "Gem kun færdige PDF-filer i den delte mappe. Redigerbare oplysninger forbliver private."),
        "et" to ("Vali jagatud kaust" to "Salvesta jagatud kausta ainult valmis PDF-failid. Muudetavad andmed jäävad privaatseks."),
        "lv" to ("Izvēlēties koplietoto mapi" to "Koplietotajā mapē saglabājiet tikai gatavus PDF failus. Rediģējamie dati paliek privāti."),
        "lt" to ("Pasirinkti bendrinamą aplanką" to "Bendrinamame aplanke išsaugokite tik paruoštus PDF failus. Redaguojami duomenys lieka privatūs."),
        "ru" to ("Выбрать общую папку" to "В общей папке хранятся только готовые PDF. Редактируемые данные остаются личными."),
        "fr" to ("Choisir le dossier partagé" to "Enregistrez uniquement les PDF terminés dans le dossier partagé. Les données modifiables restent privées."),
        "es" to ("Elegir carpeta compartida" to "Guarda solo PDF terminados en la carpeta compartida. Los datos editables se mantienen privados."),
        "it" to ("Scegli cartella condivisa" to "Salva solo PDF pronti nella cartella condivisa. I dati modificabili restano privati."),
        "de" to ("Freigegebenen Ordner auswählen" to "Speichern Sie nur fertige PDFs im freigegebenen Ordner. Bearbeitbare Daten bleiben privat."),
        "pl" to ("Wybierz folder udostępniony" to "W udostępnionym folderze zapisuj tylko gotowe pliki PDF. Edytowalne dane pozostają prywatne."),
        "pt" to ("Escolher pasta partilhada" to "Guarde apenas PDF concluídos na pasta partilhada. Os dados editáveis mantêm-se privados."),
        "cs" to ("Vybrat sdílenou složku" to "Do sdílené složky ukládejte pouze hotové soubory PDF. Upravitelné údaje zůstanou soukromé."),
        "ro" to ("Alege dosarul partajat" to "Salvați în dosarul partajat numai fișiere PDF finalizate. Datele editabile rămân private."),
        "hu" to ("Megosztott mappa kiválasztása" to "A megosztott mappába csak kész PDF-fájlokat ments. A szerkeszthető adatok privátak maradnak."),
        "el" to ("Επιλογή κοινόχρηστου φακέλου" to "Αποθηκεύετε μόνο έτοιμα PDF στον κοινόχρηστο φάκελο. Τα επεξεργάσιμα δεδομένα παραμένουν ιδιωτικά."),
        "sk" to ("Vybrať zdieľaný priečinok" to "Do zdieľaného priečinka ukladajte len hotové PDF. Upraviteľné údaje zostávajú súkromné."),
        "bg" to ("Избор на споделена папка" to "В споделената папка запазвайте само готови PDF файлове. Данните за редактиране остават лични."),
        "hr" to ("Odaberi dijeljenu mapu" to "U dijeljenu mapu spremajte samo gotove PDF-ove. Podaci koji se mogu uređivati ostaju privatni."),
        "sl" to ("Izberi mapo v skupni rabi" to "V mapo v skupni rabi shranjujte samo dokončane PDF-je. Podatki za urejanje ostanejo zasebni."),
        "uk" to ("Вибрати спільну папку" to "У спільній папці зберігаються лише готові PDF. Дані, які можна редагувати, залишаються приватними."),
        "is" to ("Velja samnýtta möppu" to "Vistaðu aðeins fullgerðar PDF-skrár í samnýttu möppunni. Breytanleg gögn eru áfram einkagögn.")
    )
    val languages: Set<String> get() = rows.keys
    private fun row(language: String) = rows[language.substringBefore('-')] ?: rows.getValue("en")
    fun choose(language: String) = row(language).first
    fun hint(language: String) = row(language).second
}
