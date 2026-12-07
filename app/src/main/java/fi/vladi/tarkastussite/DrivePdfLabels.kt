package fi.vladi.tarkastussite

internal object DrivePdfLabels {
    data class Text(val open:String,val browse:String,val failure:String)
    private val rows=mapOf(
        "en" to Text("Open a PDF from Google Drive","PDFs in the connected folder","Could not open the PDF (max. 16 MB)."),
        "fi" to Text("Avaa PDF Google Drivesta","Liitetyn kansion PDF-tiedostot","PDF-tiedostoa ei voitu avata (enint. 16 Mt)."),
        "sv" to Text("Öppna PDF från Google Drive","PDF-filer i den anslutna mappen","Kunde inte öppna PDF-filen (max 16 MB)."),
        "nb" to Text("Åpne en PDF fra Google Drive","PDF-er i den tilkoblede mappen","Kunne ikke åpne PDF-filen (maks. 16 MB)."),
        "da" to Text("Åbn PDF fra Google Drive","PDF-filer i den tilknyttede mappe","PDF-filen kunne ikke åbnes (maks. 16 MB)."),
        "et" to Text("Ava PDF Google Drive’ist","Ühendatud kausta PDF-id","PDF-faili ei saanud avada (kuni 16 MB)."),
        "lv" to Text("Atvērt PDF no Google Drive","PDF faili pievienotajā mapē","Neizdevās atvērt PDF failu (maks. 16 MB)."),
        "lt" to Text("Atidaryti PDF iš „Google Drive“","PDF failai prijungtame aplanke","Nepavyko atidaryti PDF failo (iki 16 MB)."),
        "ru" to Text("Открыть PDF с Google Drive","PDF в подключённой папке","Не удалось открыть PDF (макс. 16 МБ)."),
        "fr" to Text("Ouvrir un PDF depuis Google Drive","PDF dans le dossier connecté","Impossible d’ouvrir le PDF (16 Mo max.)."),
        "es" to Text("Abrir un PDF de Google Drive","PDF en la carpeta conectada","No se pudo abrir el PDF (máx. 16 MB)."),
        "it" to Text("Apri PDF da Google Drive","PDF nella cartella collegata","Impossibile aprire il PDF (max 16 MB)."),
        "de" to Text("PDF aus Google Drive öffnen","PDFs im verbundenen Ordner","PDF konnte nicht geöffnet werden (max. 16 MB)."),
        "pl" to Text("Otwórz PDF z Dysku Google","Pliki PDF w połączonym folderze","Nie udało się otworzyć pliku PDF (maks. 16 MB)."),
        "pt" to Text("Abrir PDF do Google Drive","PDF na pasta ligada","Não foi possível abrir o PDF (máx. 16 MB)."),
        "cs" to Text("Otevřít PDF z Disku Google","PDF v připojené složce","PDF se nepodařilo otevřít (max. 16 MB)."),
        "ro" to Text("Deschide un PDF din Google Drive","Fișiere PDF în folderul conectat","Fișierul PDF nu a putut fi deschis (max. 16 MB)."),
        "hu" to Text("PDF megnyitása a Google Drive-ról","PDF-ek a csatlakoztatott mappában","Nem sikerült megnyitni a PDF-et (max. 16 MB)."),
        "el" to Text("Άνοιγμα PDF από το Google Drive","PDF στον συνδεδεμένο φάκελο","Δεν ήταν δυνατό το άνοιγμα του PDF (μέγ. 16 MB)."),
        "sk" to Text("Otvoriť PDF z Disku Google","PDF v pripojenom priečinku","PDF sa nepodarilo otvoriť (max. 16 MB)."),
        "bg" to Text("Отвори PDF от Google Диск","PDF файлове в свързаната папка","PDF файлът не можа да бъде отворен (макс. 16 МБ)."),
        "hr" to Text("Otvori PDF s Google diska","PDF-ovi u povezanoj mapi","PDF se nije mogao otvoriti (maks. 16 MB)."),
        "sl" to Text("Odpri PDF iz storitve Google Drive","Datoteke PDF v povezani mapi","Datoteke PDF ni bilo mogoče odpreti (najv. 16 MB)."),
        "uk" to Text("Відкрити PDF з Google Диска","PDF у підключеній папці","Не вдалося відкрити PDF (макс. 16 МБ)."),
        "is" to Text("Opna PDF úr Google Drive","PDF-skjöl í tengdri möppu","Ekki tókst að opna PDF (hámark 16 MB).")
    )
    fun get(language:String)=rows[language] ?: rows.getValue("en")
    fun complete()=rows.keys==Labels.names.keys && rows.values.all {
        it.open.isNotBlank() && it.browse.isNotBlank() && it.failure.isNotBlank()
    }
}
