package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.SiteDao
import fi.vladi.tarkastussite.data.WorkspaceDocument
import fi.vladi.tarkastussite.tep.Tep
import java.io.File
import java.io.InputStream
import java.time.Instant
import java.util.UUID

/** User-picked read-only PDFs live outside the shared TEP workspace. */
internal object LocalProjectPdf {
    const val SCOPE="local-pdf"
    const val REQUEST=111
    private val labels=mapOf(
        "en" to "Import PDF to a project", "fi" to "Tuo PDF kohteeseen",
        "sv" to "Importera PDF till ett projekt", "nb" to "Importer PDF til et prosjekt",
        "da" to "Importér PDF til et projekt", "et" to "Impordi PDF objekti juurde",
        "lv" to "Importēt PDF objektā", "lt" to "Importuoti PDF į objektą",
        "ru" to "Импортировать PDF в объект", "fr" to "Importer un PDF dans un projet",
        "es" to "Importar un PDF a un proyecto", "it" to "Importa un PDF nel progetto",
        "de" to "PDF in ein Projekt importieren", "pl" to "Importuj PDF do projektu",
        "pt" to "Importar PDF para um projeto", "cs" to "Importovat PDF do projektu",
        "ro" to "Importă un PDF în proiect", "hu" to "PDF importálása a projektbe",
        "el" to "Εισαγωγή PDF σε έργο", "sk" to "Importovať PDF do projektu",
        "bg" to "Импортиране на PDF в обект", "hr" to "Uvoz PDF-a u projekt",
        "sl" to "Uvozi PDF v projekt", "uk" to "Імпортувати PDF до об’єкта",
        "is" to "Flytja PDF inn í verkefni", "nl" to "PDF in een project importeren"
    )
    fun importLabel(language:String)=labels[language] ?: labels.getValue("en")
    fun failureLabel(language:String)=Labels.text(language,18)+" (PDF ≤ 16 MiB)"

    fun meta(project:String,displayName:String?,bytes:ByteArray):WorkspaceDocument {
        require(SiteTep.validId(project))
        WorkspaceDocuments.checkPdf(bytes)
        val hash=Tep.sha256(bytes)
        val descriptor="site-local-pdf:v1:$project:$hash".toByteArray(Charsets.UTF_8)
        val name=displayName.orEmpty().map{if(it.isISOControl() || Character.getType(it)==Character.FORMAT.toInt()) ' ' else it}
            .joinToString("").trim().take(200).ifBlank{"PDF"}
        return WorkspaceDocument(UUID.nameUUIDFromBytes(descriptor).toString(),SCOPE,project,"report","file",
            name,bytes.size,hash,Instant.now().toString(),Tep.sha256(descriptor))
    }

    @Synchronized
    fun store(root:File,dao:SiteDao,project:String,displayName:String?,source:InputStream):WorkspaceDocument {
        require(dao.projects().any{it.id==project})
        val bytes=SafWorkspace.bounded(source,WorkspaceDocuments.LIMIT)
        val doc=meta(project,displayName,bytes)
        WorkspaceLocalPdf.save(root,dao,doc,bytes)
        return requireNotNull(dao.workspaceDocument(doc.id))
    }
}
