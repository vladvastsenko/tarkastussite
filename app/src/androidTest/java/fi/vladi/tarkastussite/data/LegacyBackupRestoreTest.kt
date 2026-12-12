package fi.vladi.tarkastussite.data

import android.database.Cursor
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.SiteBackup
import fi.vladi.tarkastussite.DiaryPhotoCodec
import java.io.*
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LegacyBackupRestoreTest {
    // v17 table order from 55e7a4c; v18 adds handover_photos.
    private val v17=listOf("clients","projects","diary","diary_photos","workers","work_shifts","site_tasks","task_dependencies",
        "estimates","estimate_lines","change_orders","financial_entries","receipt_images","safety_rounds","safety_counts","safety_findings",
        "safety_photos","suppliers","purchase_items","purchase_deliveries","handovers","handover_defects","warranties","warranty_events",
        "warranty_photos","tep_roots","tep_revisions","workspace_documents","workspace_log")
    private fun DataOutputStream.blob(bytes:ByteArray){writeInt(bytes.size);write(bytes)}
    private fun DataOutputStream.str(text:String)=blob(text.toByteArray(Charsets.UTF_8))

    // Independent fixture writer reproduces historical unsorted PRAGMA column ordering
    // and v1 manifest without currency, calendar or profile. Identity is a synthetic
    // well-formed legacy hash; no historic Room schema JSON was committed.
    private fun fixture(room:SiteDatabase,file:File,version:Int,omitLast:Boolean=false,manifestVersion:Int=version){
        val additions=listOf("handover_photos","photo_markup","checklist_templates","checklist_runs",
            "stock_moves","site_defects","site_defect_photos","site_defect_workers","site_task_workers","project_workers","diary_workers","shift_task_time")
        val prefix=when(version){17->0;18->1;19->2;20->4;21->5;22->7;23->10;24->11;25->12;else->error("Unsupported fixture")}
        val tables=(v17+additions.take(prefix)).let{if(omitLast)it.dropLast(1) else it}
        val db=room.openHelper.writableDatabase
        val buffer=ByteArrayOutputStream()
        DataOutputStream(buffer).use{out->
            out.writeInt(version);out.writeInt(tables.size)
            for(table in tables){
                out.str(table)
                val columns=db.query("PRAGMA table_info("+table+")").use{c->
                    buildList{while(c.moveToNext())add(c.getString(1) to c.getString(2))}
                }
                out.writeInt(columns.size)
                columns.forEach{out.str(it.first);out.str(it.second)}
                db.query("SELECT "+columns.joinToString(","){it.first}+" FROM "+table).use{c->
                    out.writeInt(c.count)
                    while(c.moveToNext())for(i in columns.indices){
                        val type=c.getType(i);out.writeByte(type)
                        when(type){
                            Cursor.FIELD_TYPE_NULL->Unit
                            Cursor.FIELD_TYPE_INTEGER->out.writeLong(c.getLong(i))
                            Cursor.FIELD_TYPE_FLOAT->out.writeDouble(c.getDouble(i))
                            Cursor.FIELD_TYPE_STRING->out.str(c.getString(i))
                            Cursor.FIELD_TYPE_BLOB->out.blob(c.getBlob(i))
                            else->error("Unsupported fixture value")
                        }
                    }
                }
            }
        }
        val payload=buffer.toByteArray()
        val manifest=buildJsonObject{
            put("format","TarkastusSiteBackup");put("version",1);put("schemaVersion",manifestVersion)
            put("schemaIdentity","a".repeat(32));put("createdAt","2026-12-05T10:00:00Z")
            put("settings",buildJsonObject{put("ui","fi");put("document","en");put("skip",true);put("workspace",JsonNull)})
            put("entries",buildJsonArray{add(buildJsonObject{
                put("name","data.bin");put("bytes",payload.size);put("sha256",payload.inputStream().use{DiaryPhotoCodec.digest(it)})
            })})
        }.toString().toByteArray(Charsets.UTF_8)
        ZipOutputStream(file.outputStream()).use{zip->
            for((name,bytes) in listOf("data.bin" to payload,"manifest.json" to manifest)){
                zip.putNextEntry(ZipEntry(name));zip.write(bytes);zip.closeEntry()
            }
        }
    }

    @Test fun v17ThroughV25RestoreAndRejectIncompleteOrFutureArchive(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val dir=kotlin.io.path.createTempDirectory(context.cacheDir.toPath(),"legacy-archive-").toFile()
        try{
            val client=Client(name="Legacy")
            val project=Project(clientId=client.id,name="Legacy project")
            val diary=DiaryEntry(projectId=project.id,date="2026-12-05",notes="Original",workerCount=3)
            source.dao().insertClient(client);source.dao().insertProject(project);source.dao().insertDiary(diary)
            val worker=Worker(name="Legacy assigned worker")
            source.dao().insertWorker(worker)
            source.dao().setProjectWorkers(project.id,listOf(worker.id))
            source.dao().saveDiaryAndWorkers(diary,true,listOf(worker.id))
            for(version in 17..25){
                val target=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
                try{
                    val file=File(dir,"legacy-"+version+".zip")
                    fixture(source,file,version,omitLast=true)
                    assertTrue(runCatching{file.inputStream().use{SiteBackup.restore(it,target,dir,dir)}}.isFailure)
                    assertTrue(target.dao().clients().isEmpty())
                    fixture(source,file,version,manifestVersion=27)
                    assertTrue(runCatching{file.inputStream().use{SiteBackup.restore(it,target,dir,dir)}}.isFailure)
                    assertTrue(target.dao().clients().isEmpty())
                    fixture(source,file,version)
                    val settings=file.inputStream().use{SiteBackup.restore(it,target,dir,dir)}
                    assertEquals("EUR",settings.currency)
                    assertNull(settings.calendar);assertNull(settings.profile)
                    assertEquals(client,target.dao().clients().single())
                    assertEquals(project,target.dao().projects().single())
                    assertEquals(diary,target.dao().diary().single())
                    assertEquals(26,target.openHelper.writableDatabase.version)
                    assertEquals(if(version>=23)listOf(ProjectWorker(project.id,worker.id)) else emptyList(),
                        target.dao().projectWorkers())
                    assertEquals(if(version>=24)listOf(DiaryWorker(diary.id,worker.id)) else emptyList(),
                        target.dao().diaryWorkers())
                    for(table in listOf("handover_photos","photo_markup","shift_task_time","project_areas","site_task_areas","work_shift_areas")){
                        target.openHelper.writableDatabase.query("SELECT COUNT(*) FROM "+table).use{c->assertTrue(c.moveToFirst());assertEquals(0,c.getInt(0))}
                    }
                    val current=File(dir,"current-"+version+".zip")
                    SiteBackup.write(current,target,dir,settings)
                    val second=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
                    try{
                        current.inputStream().use{SiteBackup.restore(it,second,dir,dir)}
                        assertEquals(diary,second.dao().diary().single())
                    }finally{second.close()}
                }finally{target.close()}
            }
        }finally{source.close();dir.deleteRecursively()}
    }
}
