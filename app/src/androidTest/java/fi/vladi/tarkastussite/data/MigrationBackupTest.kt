package fi.vladi.tarkastussite.data

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.SiteBackup
import java.io.File
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationBackupTest {
    @Test fun v1ToCurrentAndTransferToFreshDatabase(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="migration-"+UUID.randomUUID()+".db"
        val dir=kotlin.io.path.createTempDirectory(context.cacheDir.toPath(),"migration-backup-").toFile()
        val path=context.getDatabasePath(name);path.parentFile!!.mkdirs()
        val time="2026-01-01T00:00:00Z"
        val client=Client(name="Legacy client",createdAt=time,modifiedAt=time)
        val project=Project(clientId=client.id,name="Legacy project",createdAt=time,modifiedAt=time)
        val diary=DiaryEntry(projectId=project.id,date="2026-12-01",notes="Legacy notes",createdAt=time,modifiedAt=time)
        var old:SiteDatabase?=null
        var fresh:SiteDatabase?=null
        try{
            SQLiteDatabase.openOrCreateDatabase(path,null).use{db->
                db.execSQL("CREATE TABLE clients (id TEXT NOT NULL PRIMARY KEY,name TEXT NOT NULL,contact TEXT NOT NULL,createdAt TEXT NOT NULL,modifiedAt TEXT NOT NULL)")
                db.execSQL("CREATE TABLE projects (id TEXT NOT NULL PRIMARY KEY,clientId TEXT NOT NULL,name TEXT NOT NULL,street TEXT NOT NULL,city TEXT NOT NULL,country TEXT NOT NULL,createdAt TEXT NOT NULL,modifiedAt TEXT NOT NULL,FOREIGN KEY(clientId) REFERENCES clients(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX index_projects_clientId ON projects(clientId)")
                db.execSQL("CREATE TABLE diary (id TEXT NOT NULL PRIMARY KEY,projectId TEXT NOT NULL,date TEXT NOT NULL,notes TEXT NOT NULL,createdAt TEXT NOT NULL,modifiedAt TEXT NOT NULL,FOREIGN KEY(projectId) REFERENCES projects(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX index_diary_projectId ON diary(projectId)")
                db.execSQL("INSERT INTO clients VALUES(?,?,?,?,?)",arrayOf(client.id,client.name,client.contact,time,time))
                db.execSQL("INSERT INTO projects VALUES(?,?,?,?,?,?,?,?)",arrayOf(project.id,client.id,project.name,"","","FI",time,time))
                db.execSQL("INSERT INTO diary VALUES(?,?,?,?,?,?)",arrayOf(diary.id,project.id,diary.date,diary.notes,time,time))
                db.version=1
            }
            val migrated=Room.databaseBuilder(context,SiteDatabase::class.java,name).addMigrations(*SiteDatabase.ALL_MIGRATIONS).build()
            old=migrated
            val clean=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
            fresh=clean
            assertEquals(20,migrated.openHelper.writableDatabase.version)
            assertEquals(client,migrated.dao().clients().single())
            assertEquals(project,migrated.dao().projects().single())
            assertEquals(diary,migrated.dao().diary().single())
            val enriched=diary.copy(workerCount=12,weather="Snow",responsible="Foreman")
            assertEquals(1,migrated.dao().updateDiary(enriched))
            val backup=File(dir,"backup.zip")
            val settings=SiteBackup.Settings("fi","en",true,null)
            SiteBackup.write(backup,migrated,dir,settings)
            assertEquals(settings,backup.inputStream().use{SiteBackup.restore(it,clean,dir,dir)})
            assertEquals(enriched,clean.dao().diary().single())
            assertEquals(project,clean.dao().projects().single())
            assertEquals(client,clean.dao().clients().single())
            assertTrue(runCatching{backup.inputStream().use{SiteBackup.restore(it,clean,dir,dir)}}.isFailure)
            assertEquals(enriched,clean.dao().diary().single())
        }finally{old?.close();fresh?.close();context.deleteDatabase(name);dir.deleteRecursively()}
    }
}
