package fi.vladi.tarkastussite

internal object DrivePdfLabels {
    data class Text(val open:String,val browse:String,val failure:String)
    private val rows=mapOf(
        "en" to Text("Open a PDF from Google Drive","PDFs in the connected folder","Could not open the PDF."),
        "fi" to Text("Avaa PDF Google Drivesta","Liitetyn kansion PDF-tiedostot","PDF-tiedostoa ei voitu avata."),
        "sv" to Text("Öppna PDF från Google Drive","PDF-filer i den anslutna mappen","Kunde inte öppna PDF-filen."),
        "nb" to Text("Åpne en PDF fra Google Drive","PDF-er i den tilkoblede mappen","Kunne ikke åpne PDF-filen."),
        "da" to Text("Åbn PDF fra Google Drive","PDF-filer i den tilknyttede mappe","PDF-filen kunne ikke åbnes."),
        "et" to Text("Ava PDF Google Drive’ist","Ühendatud kausta PDF-id","PDF-faili ei saanud avada."),
        "lv" to Text("Atvērt PDF no Google Drive","PDF faili pievienotajā mapē","Neizdevās atvērt PDF failu."),
        "lt" to Text("Atidaryti PDF iš „Google Drive“","PDF failai prijungtame aplanke","Nepavyko atidaryti PDF failo."),
        "ru" to Text("Открыть PDF с Google Drive","PDF в подключённой папке","Не удалось открыть PDF."),
        "fr" to Text("Ouvrir un PDF depuis Google Drive","PDF dans le dossier connecté","Impossible d’ouvrir le PDF."),
        "es" to Text("Abrir un PDF de Google Drive","PDF en la carpeta conectada","No se pudo abrir el PDF."),
        "it" to Text("Apri PDF da Google Drive","PDF nella cartella collegata","Impossibile aprire il PDF."),
        "de" to Text("PDF aus Google Drive öffnen","PDFs im verbundenen Ordner","PDF konnte nicht geöffnet werden."),
        "pl" to Text("Otwórz PDF z Dysku Google","Pliki PDF w połączonym folderze","Nie udało się otworzyć pliku PDF."),
        "pt" to Text("Abrir PDF do Google Drive","PDF na pasta ligada","Não foi possível abrir o PDF."),
        "cs" to Text("Otevřít PDF z Disku Google","PDF v připojené složce","PDF se nepodařilo otevřít."),
        "ro" to Text("Deschide un PDF din Google Drive","Fișiere PDF în folderul conectat","Fișierul PDF nu a putut fi deschis."),
        "hu" to Text("PDF megnyitása a Google Drive-ról","PDF-ek a csatlakoztatott mappában","Nem sikerült megnyitni a PDF-et."),
        "el" to Text("Άνοιγμα PDF από το Google Drive","PDF στον συνδεδεμένο φάκελο","Δεν ήταν δυνατό το άνοιγμα του PDF."),
        "sk" to Text("Otvoriť PDF z Disku Google","PDF v pripojenom priečinku","PDF sa nepodarilo otvoriť."),
        "bg" to Text("Отвори PDF от Google Диск","PDF файлове в свързаната папка","PDF файлът не можа да бъде отворен."),
        "hr" to Text("Otvori PDF s Google diska","PDF-ovi u povezanoj mapi","PDF se nije mogao otvoriti."),
        "sl" to Text("Odpri PDF iz storitve Google Drive","Datoteke PDF v povezani mapi","Datoteke PDF ni bilo mogoče odpreti."),
        "uk" to Text("Відкрити PDF з Google Диска","PDF у підключеній папці","Не вдалося відкрити PDF."),
        "is" to Text("Opna PDF úr Google Drive","PDF-skjöl í tengdri möppu","Ekki tókst að opna PDF.")
    )
    data class Browser(val refresh:String,val back:String)
    private val browserRows=mapOf(
        "en" to Browser("Refresh","Back"),
        "fi" to Browser("Päivitä","Takaisin"),
        "sv" to Browser("Uppdatera","Tillbaka"),
        "nb" to Browser("Oppdater","Tilbake"),
        "da" to Browser("Opdater","Tilbage"),
        "et" to Browser("Värskenda","Tagasi"),
        "lv" to Browser("Atsvaidzināt","Atpakaļ"),
        "lt" to Browser("Atnaujinti","Atgal"),
        "ru" to Browser("Обновить","Назад"),
        "fr" to Browser("Actualiser","Retour"),
        "es" to Browser("Actualizar","Atrás"),
        "it" to Browser("Aggiorna","Indietro"),
        "de" to Browser("Aktualisieren","Zurück"),
        "pl" to Browser("Odśwież","Wstecz"),
        "pt" to Browser("Atualizar","Voltar"),
        "cs" to Browser("Obnovit","Zpět"),
        "ro" to Browser("Reîmprospătează","Înapoi"),
        "hu" to Browser("Frissítés","Vissza"),
        "el" to Browser("Ανανέωση","Πίσω"),
        "sk" to Browser("Obnoviť","Späť"),
        "bg" to Browser("Обнови","Назад"),
        "hr" to Browser("Osvježi","Natrag"),
        "sl" to Browser("Osveži","Nazaj"),
        "uk" to Browser("Оновити","Назад"),
        "is" to Browser("Endurhlaða","Til baka"),
    )
    fun browser(language:String)=browserRows[language] ?: browserRows.getValue("en")
    fun browserComplete()=browserRows.keys==Labels.names.keys && browserRows.values.all{
        it.refresh.isNotBlank() && it.back.isNotBlank()
    }
    fun get(language:String)=rows[language] ?: rows.getValue("en")
    fun complete()=rows.keys==Labels.names.keys && rows.values.all {
        it.open.isNotBlank() && it.browse.isNotBlank() && it.failure.isNotBlank()
    }
}
