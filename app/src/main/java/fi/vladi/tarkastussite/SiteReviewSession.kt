package fi.vladi.tarkastussite

import android.content.Context
import androidx.room.Room
import fi.vladi.tarkastussite.data.Client
import fi.vladi.tarkastussite.data.DiaryEntry
import fi.vladi.tarkastussite.data.Project
import fi.vladi.tarkastussite.data.SiteDatabase
import java.io.Closeable
import java.io.File
import java.time.LocalDate

/** Owns only a throwaway database and cache. No real app database, URI grants or preferences. */
internal class SiteReviewSession(context: Context, private val language: String, sample: String) : Closeable {
    companion object {
        private const val CACHE_DIR = "review-workspaces"

        // Application startup occurs before any reviewer Activity can own a live session.
        fun cleanupInterruptedSessions(cacheDir:File) {
            runCatching { File(cacheDir,CACHE_DIR).deleteRecursively() }
        }
    }

    private val cache = File(context.cacheDir, CACHE_DIR).apply { check(isDirectory || mkdirs()) }
    private val root = kotlin.io.path.createTempDirectory(cache.toPath(), "session-").toFile()
    private val privateTree = SiteReviewProvider.createTree(context, File(root, "private"))
    private val sharedTree = SiteReviewProvider.createTree(context, File(root, "shared"))
    private val privateDrive = SafWorkspace(context.contentResolver, privateTree)
    private val sharedDrive = SafWorkspace(context.contentResolver, sharedTree)
    private val builder = { Room.inMemoryDatabaseBuilder(context.applicationContext, SiteDatabase::class.java).build() }
    private var db = builder()
    private val settings = SiteBackup.Settings(language, language, true, null)
    private val client = Client(name = sample + " · " + Labels.text(language,4))
    private val project = Project(clientId = client.id, name = sample + " · " + Labels.text(language,5))
    private val entry = DiaryEntry(projectId = project.id,date = LocalDate.now().toString(),notes = sample)
    @Volatile private var open = true

    init {
        try {
            db.runInTransaction(Runnable {
                db.dao().insertClient(client)
                db.dao().insertProject(project)
                db.dao().insertDiary(entry)
            })
        } catch (e: Throwable) {
            close()
            throw e
        }
    }

    fun sampleNotes(): String = db.dao().diary().single().notes

    fun editNotes(notes: String): String {
        check(notes.length <= 300)
        val current = db.dao().diary().single()
        check(db.dao().updateDiary(current.copy(notes = notes)) == 1)
        return sampleNotes()
    }

    fun report(): File = File(root,"report.pdf").also {
        EstimatePdf.write(it,listOf(project.name,client.name,entry.date,sampleNotes()))
    }

    fun localSave() {
        SiteBackup.write(File(root,"local.zip"),db,root,settings)
    }

    fun localRestore(): String = restore(File(root,"local.zip"))

    private fun restore(file: File): String {
        val candidate = builder()
        try {
            file.inputStream().use { SiteBackup.restore(it,candidate,root,root) }
            check(candidate.dao().projects().single().id == project.id)
            val previous = db
            db = candidate
            previous.close()
            return sampleNotes()
        } catch (e: Throwable) {
            candidate.close()
            throw e
        }
    }

    fun privateSave(): Int {
        val file = File(root,"private.zip")
        try {
            SiteBackup.write(file,db,root,settings)
            PrivateDriveBackup.validateSelection(privateDrive)
            val created = PrivateDriveBackup.publish(privateDrive,file,root){open}
            val list = PrivateDriveBackup.list(privateDrive)
            check(created in list)
            return list.size
        } finally { file.delete() }
    }

    fun privateRestore(): String {
        val ref = PrivateDriveBackup.list(privateDrive).first()
        val file = File(root,"private-restore.zip")
        try {
            PrivateDriveBackup.fetch(privateDrive,ref,file){open}
            return restore(file)
        } finally { file.delete() }
    }

    fun publishShared(): String {
        val name = CommonDrivePdf.fileName(project.name)
        sharedDrive.publishCommonPdf(report(),name){open}
        return name
    }

    fun sharedNames(): List<String> {
        val folder = sharedDrive.pdfItems(emptyList()).singleOrNull { it.folder && it.name == CommonDrivePdf.FOLDER }
            ?: return emptyList()
        return sharedDrive.pdfItems(listOf(folder)).filterNot { it.folder }.map { it.name }
    }

    fun sharedPdf(name: String): File {
        val folder = sharedDrive.pdfItems(emptyList()).single { it.folder && it.name == CommonDrivePdf.FOLDER }
        val trail = listOf(folder)
        val existing = sharedDrive.pdfItems(trail).single { !it.folder && it.name == name }
        return File(root,"shared-preview.pdf").also { result ->
            sharedDrive.openPdf(trail,existing).use { input -> result.outputStream().use { input.copyTo(it) } }
        }
    }

    override fun close() {
        open = false
        db.close()
        SiteReviewProvider.removeTree(privateTree)
        SiteReviewProvider.removeTree(sharedTree)
        root.deleteRecursively()
    }
}
