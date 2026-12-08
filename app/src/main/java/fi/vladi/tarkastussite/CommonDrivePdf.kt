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
    const val FOLDER="Tarkastus_PDF"
    private const val SHARE_AGE=24L*60*60*1000
    private val shareId=Regex("[0-9a-f-]{36}")
    fun technicalFolder(name:String):Boolean {
        val n=name.lowercase(Locale.ROOT)
        return n.startsWith("_") || n.endsWith("_sync") || n.endsWith("_backup") ||
            n.endsWith("_backups") || n=="tarkastussite_workspace" || n=="private-backups"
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
