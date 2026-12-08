package fi.vladi.tarkastussite

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale
import java.util.UUID

/** Ordinary finished PDFs; independent of Site's editable Workspace exchange. */
internal object CommonDrivePdf {
    const val PUBLISH_REQUEST=115
    const val FOLDER="Tarkastus_PDF"
    const val LEGACY_SITE_FOLDER="TarkastusSite_Workspace"

    data class ReportPair(val client:String,val project:String) {
        val folder:String? get()=objectFolder(client,project)
    }
    fun objectFolder(client:String?,project:String?):String? {
        val c=component(client) ?: return null
        val p=component(project) ?: return null
        return "$c — $p"
    }
    private fun component(value:String?):String? {
        val n=java.text.Normalizer.normalize(value.orEmpty(),java.text.Normalizer.Form.NFC)
        val cleaned=buildString{
            n.codePoints().forEach{cp->
                when{
                    cp in 0..31 || cp==127 || cp=='/'.code || cp=='\\'.code -> append('_')
                    Character.isWhitespace(cp) || Character.isSpaceChar(cp) -> append(' ')
                    else -> appendCodePoint(cp)
                }
            }
        }.trim().replace(Regex(" +")," ")
        val sliced=cleaned.substring(0,cleaned.offsetByCodePoints(0,minOf(70,cleaned.codePointCount(0,cleaned.length)))).trim()
        return sliced.takeUnless{it.isEmpty() || it=="." || it==".."}
    }
    private const val SHARE_AGE=24L*60*60*1000
    private val shareId=Regex("[0-9a-f-]{36}")
    fun technicalFolder(name:String):Boolean {
        val n=name.lowercase(Locale.ROOT)
        return n.startsWith("_") || n.endsWith("_sync") || n.endsWith("_backup") ||
            n.endsWith("_backups") || n=="private-backups"
    }
    fun temporaryPdf(name:String):Boolean {
        val n=name.lowercase(Locale.ROOT)
        return n.startsWith(".suite-") || n.startsWith("tarkastus-pdf-upload-") || n.endsWith(".part")
    }
    fun validName(name:String)=name.length in 16..180 && name.endsWith(".pdf",true) &&
        name.none{it=='/' || it=='\\' || it.isISOControl()} &&
        Regex("-[a-f0-9]{16}[.]pdf$").containsMatchIn(name)
    fun fileName(title:String):String {
        val stem=DrivePdfPreview.displayName(title).replace(Regex("[/\\\\:*?\"<>|]"),"-")
            .replace(Regex("(?i)[.]pdf$"),"").trim(' ','.','-').take(100).ifBlank{"Report"}
        val unique=UUID.randomUUID().toString().replace("-","").take(16)
        return "Site-$stem-$unique.pdf"
    }

    /** Explicit sharing of only the selected PDF via a short-lived app cache copy. */
    fun shareIntent(context:Context,source:File,displayName:String):Intent {
        require(source.isFile && source.length() in 10..DrivePdfPreview.LIMIT.toLong())
        val root=File(context.cacheDir,"shared-pdf-out")
        require(root.isDirectory || root.mkdirs())
        root.listFiles()?.asSequence()?.filter{it.isDirectory && shareId.matches(it.name)}
            ?.filter{it.lastModified()>0 && it.lastModified()<System.currentTimeMillis()-SHARE_AGE}
            ?.take(32)?.forEach{it.deleteRecursively()}
        val directory=File(root,UUID.randomUUID().toString())
        check(directory.mkdir())
        val safeName=DrivePdfPreview.displayName(displayName).replace(Regex("[/\\\\:*?\"<>|]"),"-")
            .trim(' ','.').take(100).ifBlank{"Report"}.let{if(it.endsWith(".pdf",true))it else "$it.pdf"}
        val shared=File(directory,safeName)
        try {
            source.copyTo(shared)
            val uri=FileProvider.getUriForFile(context,context.packageName+".camera",shared)
            return Intent(Intent.ACTION_SEND).apply{
                type="application/pdf"
                putExtra(Intent.EXTRA_STREAM,uri)
                clipData=ClipData.newRawUri(safeName,uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch(e:Exception) {
            directory.deleteRecursively()
            throw e
        }
    }

    private data class Actions(val publish:String,val open:String,val general:String)
    private val actions=mapOf(
        "en" to Actions("Publish PDF","Open shared PDF folder","General folder"),
        "fi" to Actions("Julkaise PDF","Avaa jaettu PDF-kansio","Yleinen kansio"),
        "sv" to Actions("Publicera PDF","Öppna delad PDF-mapp","Allmän mapp"),
        "nb" to Actions("Publiser PDF","Åpne delt PDF-mappe","Generell mappe"),
        "da" to Actions("Udgiv PDF","Åbn delt PDF-mappe","Generel mappe"),
        "et" to Actions("Avalda PDF","Ava jagatud PDF-kaust","Üldkaust"),
        "lv" to Actions("Publicēt PDF","Atvērt kopīgoto PDF mapi","Vispārīgā mape"),
        "lt" to Actions("Paskelbti PDF","Atverti bendrinamą PDF aplanką","Bendras aplankas"),
        "ru" to Actions("Опубликовать PDF","Открыть общую папку PDF","Общая папка"),
        "fr" to Actions("Publier le PDF","Ouvrir le dossier PDF partagé","Dossier général"),
        "es" to Actions("Publicar PDF","Abrir carpeta PDF compartida","Carpeta general"),
        "it" to Actions("Pubblica PDF","Apri cartella PDF condivisa","Cartella generale"),
        "de" to Actions("PDF veröffentlichen","Geteilten PDF-Ordner öffnen","Allgemeiner Ordner"),
        "pl" to Actions("Opublikuj PDF","Otwórz udostępniony folder PDF","Folder ogólny"),
        "pt" to Actions("Publicar PDF","Abrir pasta de PDF partilhada","Pasta geral"),
        "cs" to Actions("Zveřejnit PDF","Otevřít sdílenou složku PDF","Obecná složka"),
        "ro" to Actions("Publică PDF","Deschide dosarul PDF partajat","Dosar general"),
        "hu" to Actions("PDF közzététele","Megosztott PDF-mappa megnyitása","Általános mappa"),
        "el" to Actions("Δημοσίευση PDF","Άνοιγμα κοινόχρηστου φακέλου PDF","Γενικός φάκελος"),
        "sk" to Actions("Zverejniť PDF","Otvoriť zdieľaný priečinok PDF","Všeobecný priečinok"),
        "bg" to Actions("Публикуване на PDF","Отваряне на споделената папка с PDF","Обща папка"),
        "hr" to Actions("Objavi PDF","Otvori dijeljenu mapu PDF-a","Opća mapa"),
        "sl" to Actions("Objavi PDF","Odpri skupno mapo PDF","Splošna mapa"),
        "uk" to Actions("Опублікувати PDF","Відкрити спільну папку PDF","Загальна папка"),
        "nl" to Actions("PDF publiceren","Gedeelde PDF-map openen","Algemene map"),
        "is" to Actions("Birta PDF","Opna sameiginlega PDF-möppu","Almenn mappa"),
    )
    private fun actionsFor(language:String)=actions[language.substringBefore('-')] ?: actions.getValue("en")
    fun publishLabel(language:String)=actionsFor(language).publish
    fun openLabel(language:String)=actionsFor(language).open
    fun generalLabel(language:String)=actionsFor(language).general

    private val scopeLabels=mapOf(
        "en" to "Only published PDFs are shared. Back up other data in your private folder.",
        "fi" to "Vain julkaistut PDF-tiedostot jaetaan. Varmuuskopioi muut tiedot omaan kansioosi.",
        "sv" to "Bara publicerade PDF-filer delas. Säkerhetskopiera övriga data i din privata mapp.",
        "nb" to "Bare publiserte PDF-filer deles. Sikkerhetskopier andre data i din private mappe.",
        "da" to "Kun udgivne PDF-filer deles. Sikkerhedskopiér andre data i din private mappe.",
        "et" to "Jagatakse ainult avaldatud PDF-faile. Varunda muud andmed oma privaatsesse kausta.",
        "lv" to "Tiek kopīgoti tikai publicētie PDF faili. Pārējos datus dublējiet privātajā mapē.",
        "lt" to "Bendrinami tik paskelbti PDF failai. Kitų duomenų kopijas laikykite privačiame aplanke.",
        "ru" to "Общими становятся только опубликованные PDF. Остальные данные сохраняйте в личную папку как резервную копию.",
        "fr" to "Seuls les PDF publiés sont partagés. Sauvegardez les autres données dans votre dossier privé.",
        "es" to "Solo se comparten los PDF publicados. Guarda una copia de los demás datos en tu carpeta privada.",
        "it" to "Si condividono solo i PDF pubblicati. Salva gli altri dati nella cartella privata.",
        "de" to "Nur veröffentlichte PDFs werden geteilt. Sichere andere Daten in deinem privaten Ordner.",
        "pl" to "Udostępniane są tylko opublikowane pliki PDF. Kopię pozostałych danych zapisz w folderze prywatnym.",
        "pt" to "Só são partilhados os PDF publicados. Faça cópias de segurança dos outros dados na pasta privada.",
        "cs" to "Sdílejí se pouze zveřejněné soubory PDF. Ostatní data zálohujte v soukromé složce.",
        "ro" to "Se partajează doar PDF-urile publicate. Salvează celelalte date în dosarul privat.",
        "hu" to "Csak a közzétett PDF-ek lesznek megosztva. A többi adatról készíts mentést a privát mappádba.",
        "el" to "Κοινοποιούνται μόνο τα δημοσιευμένα PDF. Κρατήστε αντίγραφα των άλλων δεδομένων στον ιδιωτικό σας φάκελο.",
        "sk" to "Zdieľajú sa iba zverejnené PDF súbory. Ostatné údaje zálohujte v súkromnom priečinku.",
        "bg" to "Споделят се само публикуваните PDF файлове. Архивирайте останалите данни в личната папка.",
        "hr" to "Dijele se samo objavljeni PDF-ovi. Izradite sigurnosnu kopiju ostalih podataka u privatnoj mapi.",
        "sl" to "Delijo se le objavljeni PDF-ji. Druge podatke varnostno kopirajte v zasebno mapo.",
        "uk" to "Спільними стають лише опубліковані PDF. Решту даних зберігайте в особистій папці як резервну копію.",
        "nl" to "Alleen gepubliceerde pdf’s worden gedeeld. Maak een back-up van andere gegevens in je privémap.",
        "is" to "Aðeins birtum PDF-skrám er deilt. Taktu afrit af öðrum gögnum í einkamöppunni þinni.",
    )
    fun scopeLabel(language:String)=scopeLabels[language.substringBefore('-')] ?: scopeLabels.getValue("en")

    private val shareLabels=mapOf(
        "en" to "Share","fi" to "Jaa","sv" to "Dela","nb" to "Del","da" to "Del",
        "et" to "Jaga","lv" to "Kopīgot","lt" to "Bendrinti","ru" to "Поделиться",
        "fr" to "Partager","es" to "Compartir","it" to "Condividi","de" to "Teilen",
        "pl" to "Udostępnij","pt" to "Partilhar","cs" to "Sdílet","ro" to "Distribuie",
        "hu" to "Megosztás","el" to "Κοινοποίηση","sk" to "Zdieľať","bg" to "Споделяне",
        "hr" to "Podijeli","sl" to "Deli","uk" to "Поділитися","nl" to "Delen","is" to "Deila",
    )
    fun shareLabel(language:String)=shareLabels[language.substringBefore('-')] ?: "Share"
}