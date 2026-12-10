package fi.vladi.tarkastussite

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import fi.vladi.tarkastussite.data.SiteDatabase
import kotlinx.serialization.json.*
import java.io.*
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Logical backup, never opens an external SQLite database or executes archive SQL. */
internal object SiteBackup {
    private val tables=listOf("clients","projects","diary","diary_photos","workers","work_shifts","site_tasks","task_dependencies",
        "estimates","estimate_lines","change_orders","financial_entries","receipt_images","safety_rounds","safety_counts","safety_findings",
        "safety_photos","suppliers","purchase_items","purchase_deliveries","handovers","handover_defects","warranties","warranty_events",
        "warranty_photos","tep_roots","tep_revisions","workspace_documents","workspace_log","handover_photos","photo_markup","checklist_templates","checklist_runs","stock_moves","site_defects","site_defect_photos","site_defect_workers","site_task_workers","project_workers","diary_workers","shift_task_time","project_areas","site_task_areas","work_shift_areas")
    private const val VERSION=26
    // Logical ZIP history is append-only; older versions have shorter table lists.
    private fun archiveTables(version:Int):List<String>{
        val v25=tables.dropLast(3)
        return when(version){
        17->v25.dropLast(12)
        18->v25.dropLast(11)
        19->v25.dropLast(10)
        20->v25.dropLast(8)
        21->v25.dropLast(7)
        22->v25.dropLast(5)
        23->v25.dropLast(2)
        24->v25.dropLast(1)
        25->v25
        VERSION->tables
        else->error("Unsupported backup schema")
        }
    }
    private const val TOTAL=512L*1024*1024
    private const val DATA=256L*1024*1024
    private const val CELL=1024*1024
    private const val MAX_ROWS=1_000_000
    private const val MAX_ENTRIES=2004
    private const val PROFILE_LIMIT=12L*1024*1024
    private const val CALENDAR_LIMIT=16L*1024*1024
    private val pdfName=Regex("[0-9a-f]{64}[.]pdf")
    data class Settings(val ui:String,val document:String,val skip:Boolean,val workspace:String?,val currency:String="EUR",val calendar:String?=null,val profile:String?=null) {
        fun validate(){require(ui in Labels.names && document in Labels.names && currency in EstimateMath.currencies && (workspace==null || SiteTep.validId(workspace)))}
    }
    private data class Column(val name:String,val type:String)
    private fun columns(db:SupportSQLiteDatabase,table:String):List<Column> =
        db.query("PRAGMA table_info("+table+")").use{c->buildList{while(c.moveToNext())add(Column(c.getString(1),c.getString(2)))}}.sortedBy{it.name}
    private fun count(db:SupportSQLiteDatabase,table:String)=db.query("SELECT COUNT(*) FROM "+table).use{check(it.moveToFirst());it.getLong(0)}
    private fun schema(db:SupportSQLiteDatabase):String {
        require(db.version==VERSION)
        val actual=db.query("SELECT name FROM sqlite_master WHERE type='table'").use{c->buildSet{while(c.moveToNext())add(c.getString(0))}}
        require(actual.filterNot{it in listOf("room_master_table","android_metadata","sqlite_sequence")}.toSet()==tables.toSet())
        return db.query("SELECT identity_hash FROM room_master_table WHERE id=42").use{check(it.moveToFirst());it.getString(0)}
    }
    private fun DataOutputStream.bytes(v:ByteArray){require(v.size<=CELL);writeInt(v.size);write(v)}
    private fun DataInputStream.bytes():ByteArray {val n=readInt();require(n in 0..CELL);return ByteArray(n).also{readFully(it)}}
    private fun DataOutputStream.string(s:String)=bytes(s.toByteArray(Charsets.UTF_8))
    private fun DataInputStream.string()=Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes())).toString()
    private fun digest(f:File)=f.inputStream().use{DiaryPhotoCodec.digest(it)}
    private fun readDocs(db:SupportSQLiteDatabase):Map<String,Int> =
        db.query("SELECT sha256,bytes FROM workspace_documents").use{c->buildMap{
            while(c.moveToNext()){
                val hash=c.getString(0);val n=c.getInt(1)
                require(pdfName.matches(hash+".pdf") && n in 8..WorkspaceDocuments.LIMIT)
                require(get(hash)==null || get(hash)==n);put(hash,n)
            }
        }}
    private fun workspace(db:SupportSQLiteDatabase):Set<String> =
        db.query("SELECT workspaceId FROM tep_roots UNION SELECT workspaceId FROM tep_revisions UNION SELECT workspaceId FROM workspace_documents").use{c->buildSet{while(c.moveToNext())add(c.getString(0))}}
    fun write(output:File,room:SiteDatabase,root:File,settings:Settings) {
        settings.validate()
        val stage=kotlin.io.path.createTempDirectory(output.parentFile!!.toPath(),"site-backup-").toFile()
        try {
            val data=File(stage,"data.bin")
            var identity=""
            var docs=emptyMap<String,Int>()
            room.runInTransaction(Runnable{
                val db=room.openHelper.writableDatabase;identity=schema(db)
                require(workspace(db).all{it==settings.workspace})
                docs=readDocs(db);require(docs.size<=2000)
                DataOutputStream(BufferedOutputStream(data.outputStream())).use{out->
                    out.writeInt(VERSION);out.writeInt(tables.size)
                    for(table in tables){
                        out.string(table)
                        val cols=columns(db,table);out.writeInt(cols.size);cols.forEach{out.string(it.name);out.string(it.type)}
                        val n=count(db,table);require(n in 0L..MAX_ROWS.toLong());out.writeInt(n.toInt())
                        db.query("SELECT "+cols.joinToString(","){it.name}+" FROM "+table).use{c->
                            var rows=0
                            while(c.moveToNext()){
                                rows++
                                for(i in cols.indices){
                                    val type=c.getType(i);out.writeByte(type)
                                    when(type){
                                        Cursor.FIELD_TYPE_NULL->Unit
                                        Cursor.FIELD_TYPE_INTEGER->out.writeLong(c.getLong(i))
                                        Cursor.FIELD_TYPE_FLOAT->out.writeDouble(c.getDouble(i))
                                        Cursor.FIELD_TYPE_STRING->out.string(c.getString(i))
                                        Cursor.FIELD_TYPE_BLOB->out.bytes(c.getBlob(i))
                                        else->error("Unsupported cell")
                                    }
                                }
                                require(data.length()<=DATA)
                            }
                            require(rows.toLong()==n)
                        }
                    }
                }
            })
            require(data.length() in 1..DATA)
            val payload=linkedMapOf("data.bin" to data)
            settings.profile?.let{raw->
                BackupProfile.decode(raw)
                val f=File(stage,"profile.json")
                f.writeText(raw,Charsets.UTF_8)
                require(f.length() in 1..PROFILE_LIMIT)
                payload["profile.json"]=f
            }
            settings.calendar?.let{raw->
                SiteCalendar.decode(raw)
                val f=File(stage,"calendar.json")
                f.writeText(raw,Charsets.UTF_8)
                require(f.length() in 1..CALENDAR_LIMIT)
                payload["calendar.json"]=f
            }
            for((hash,n) in docs){
                val f=File(File(root,"workspace-pdfs"),hash+".pdf")
                require(f.isFile && f.length()==n.toLong() && digest(f)==hash)
                payload["pdf/"+f.name]=f
            }
            require(payload.values.sumOf{it.length()}<=TOTAL)
            val manifest=buildJsonObject{
                put("format","TarkastusSiteBackup");put("version",1);put("schemaVersion",VERSION);put("schemaIdentity",identity);put("createdAt",Instant.now().toString())
                put("settings",buildJsonObject{put("ui",settings.ui);put("document",settings.document);put("skip",settings.skip);put("currency",settings.currency);put("workspace",settings.workspace?.let{JsonPrimitive(it)} ?: JsonNull)})
                put("entries",buildJsonArray{for((name,f) in payload)add(buildJsonObject{put("name",name);put("bytes",f.length());put("sha256",digest(f))})})
            }.toString().toByteArray(Charsets.UTF_8)
            require(manifest.size<=CELL)
            output.outputStream().use{raw->
                ZipOutputStream(raw).use{zip->
                    for((name,f) in payload){zip.putNextEntry(ZipEntry(name));f.inputStream().use{it.copyTo(zip)};zip.closeEntry()}
                    zip.putNextEntry(ZipEntry("manifest.json"));zip.write(manifest);zip.closeEntry();zip.finish();zip.flush();raw.fd.sync()
                }
            }
        }catch(e:Throwable){output.delete();throw e}finally{stage.deleteRecursively()}
    }
    private fun stage(input:InputStream,dir:File):Map<String,File> {
        val files=linkedMapOf<String,File>();var total=0L
        ZipInputStream(BufferedInputStream(input)).use{zip->
            while(true){
                val e=zip.nextEntry ?: break
                val name=e.name
                require(!e.isDirectory && (name=="data.bin" || name=="manifest.json" || name=="calendar.json" || name=="profile.json" || (name.startsWith("pdf/") && pdfName.matches(name.removePrefix("pdf/")))))
                require(name !in files && files.size<MAX_ENTRIES)
                val f=File(dir,name.replace('/','_'));files[name]=f
                val limit=when(name){"data.bin"->DATA;"manifest.json"->CELL.toLong();"calendar.json"->CALENDAR_LIMIT;"profile.json"->PROFILE_LIMIT;else->WorkspaceDocuments.LIMIT.toLong()}
                f.outputStream().use{out->
                    val b=ByteArray(8192);var nBytes=0L
                    while(true){val n=zip.read(b);if(n<0)break;nBytes+=n;total+=n;require(nBytes<=limit && total<=TOTAL+CELL);out.write(b,0,n)}
                }
                zip.closeEntry()
            }
        }
        return files
    }
    fun restore(input:InputStream,room:SiteDatabase,root:File,cache:File,validateSettings:(Settings)->Unit={}):Settings {
        val dir=kotlin.io.path.createTempDirectory(cache.toPath(),"site-restore-").toFile()
        try {
            val db=room.openHelper.writableDatabase
            schema(db)
            require(tables.all{count(db,it)==0L}){"Restore requires empty database"}
            val files=stage(input,dir)
            val m=fi.vladi.tarkastussite.tep.StrictJson.objectOf(files.getValue("manifest.json").readBytes())
            fun JsonObject.str(k:String)=getValue(k).jsonPrimitive.content
            require(m.str("format")=="TarkastusSiteBackup" && m.getValue("version").jsonPrimitive.int==1)
            val archiveVersion=m.getValue("schemaVersion").jsonPrimitive.int
            val sourceTables=archiveTables(archiveVersion)
            val sourceIdentity=m.str("schemaIdentity")
            // Legacy identity hashes are not exported in this repository. Require a well-formed
            // identity plus the exact historical table sequence and full column/type sets below.
            require(sourceIdentity.matches(Regex("[0-9a-f]{32}")))
            if(archiveVersion<19)require("calendar.json" !in files && "profile.json" !in files)
            val entries=m.getValue("entries").jsonArray.map{it.jsonObject}
            require(entries.map{it.str("name")}.distinct().size==entries.size && entries.map{it.str("name")}.toSet()==files.keys-"manifest.json")
            for(e in entries){val f=files.getValue(e.str("name"));require(f.length()==e.getValue("bytes").jsonPrimitive.long && digest(f)==e.str("sha256"))}
            val s=m.getValue("settings").jsonObject
            val settings=Settings(s.str("ui"),s.str("document"),s.getValue("skip").jsonPrimitive.boolean,s["workspace"]?.jsonPrimitive?.contentOrNull,s["currency"]?.jsonPrimitive?.contentOrNull ?: "EUR",files["calendar.json"]?.readText(Charsets.UTF_8),files["profile.json"]?.readText(Charsets.UTF_8))
            settings.validate()
            settings.calendar?.let{SiteCalendar.decode(it)}
            settings.profile?.let{BackupProfile.decode(it)}
            validateSettings(settings)
            val pdfs=files.filterKeys{it.startsWith("pdf/")}
            for((name,f) in pdfs){require(digest(f)==name.removePrefix("pdf/").removeSuffix(".pdf"));WorkspaceLocalPdf.validate(f)}
            room.runInTransaction(Runnable{
                val db=room.openHelper.writableDatabase
                val currentIdentity=schema(db)
                if(archiveVersion==VERSION)require(currentIdentity==sourceIdentity)
                require(tables.all{count(db,it)==0L}){"Restore requires empty database"}
                DataInputStream(BufferedInputStream(files.getValue("data.bin").inputStream())).use{data->
                    require(data.readInt()==archiveVersion && data.readInt()==sourceTables.size)
                    for(table in sourceTables){
                        require(data.string()==table)
                        // A migrated database may have the same schema with a different
                        // physical column order. Read the archive order, validate its exact
                        // name/type set, and bind ContentValues by name.
                        val expected=columns(db,table);require(data.readInt()==expected.size)
                        val cols=List(expected.size){Column(data.string(),data.string())}
                        require(cols.map{it.name}.distinct().size==cols.size && cols.toSet()==expected.toSet())
                        val rows=data.readInt();require(rows in 0..MAX_ROWS)
                        repeat(rows){
                            val v=ContentValues()
                            for(col in cols){
                                when(data.readUnsignedByte()){
                                    Cursor.FIELD_TYPE_NULL->v.putNull(col.name)
                                    Cursor.FIELD_TYPE_INTEGER->{require(col.type=="INTEGER");v.put(col.name,data.readLong())}
                                    Cursor.FIELD_TYPE_FLOAT->{require(col.type=="REAL");v.put(col.name,data.readDouble())}
                                    Cursor.FIELD_TYPE_STRING->{require(col.type=="TEXT");v.put(col.name,data.string())}
                                    Cursor.FIELD_TYPE_BLOB->{require(col.type=="BLOB");v.put(col.name,data.bytes())}
                                    else->error("Unsupported cell")
                                }
                            }
                            check(db.insert(table,SQLiteDatabase.CONFLICT_ABORT,v)!=-1L)
                        }
                    }
                    require(data.read()==-1)
                }
                require(workspace(db).all{it==settings.workspace})
                val docs=readDocs(db)
                require(pdfs.keys==docs.keys.map{"pdf/"+it+".pdf"}.toSet())
                // The polymorphic markup table has no physical foreign key.
                // Reject orphaned or malformed overlays before committing the restore.
                val photoTables=mapOf("diary" to "diary_photos","receipt" to "receipt_images","safety" to "safety_photos","warranty" to "warranty_photos","handover" to "handover_photos")
                db.query("SELECT kind,photoId,marks FROM photo_markup").use{c->
                    while(c.moveToNext()){
                        val table=requireNotNull(photoTables[c.getString(0)])
                        val id=c.getString(1)
                        db.query("SELECT 1 FROM "+table+" WHERE id=?",arrayOf<Any?>(id)).use{require(it.moveToFirst())}
                        PhotoMarks.decode(c.getString(2))
                    }
                }
                db.query("SELECT title,items FROM checklist_templates").use{c->
                    while(c.moveToNext())require(ChecklistRules.validTemplate(c.getString(0),c.getString(1)))
                }
                db.query("SELECT title,items,checks,date,notes FROM checklist_runs").use{c->
                    while(c.moveToNext())require(ChecklistRules.validRun(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4)))
                }
                val stockDao=room.dao()
                val restoredAreas=stockDao.projectAreas()
                require(restoredAreas.all(ProjectAreas::valid))
                require(restoredAreas.groupBy{it.projectId}.values.all{group->
                    group.map{it.name.lowercase(java.util.Locale.ROOT)}.distinct().size==group.size
                })
                db.query("SELECT 1 FROM site_task_areas l JOIN site_tasks t ON t.id=l.taskId JOIN project_areas a ON a.id=l.areaId WHERE t.projectId<>a.projectId LIMIT 1").use{require(!it.moveToFirst())}
                db.query("SELECT 1 FROM work_shift_areas l JOIN work_shifts s ON s.id=l.shiftId JOIN project_areas a ON a.id=l.areaId WHERE s.projectId<>a.projectId LIMIT 1").use{require(!it.moveToFirst())}
                require(stockDao.siteDefects().all(fi.vladi.tarkastussite.data.SiteDefectRules::valid))
                val photoLimits=fi.vladi.tarkastussite.data.SiteDefectRules
                db.query("SELECT COUNT(*) FROM site_defect_photos WHERE length(jpeg) NOT BETWEEN 1 AND "+photoLimits.MAX_PHOTO_BYTES).use{c->
                    require(c.moveToFirst() && c.getLong(0)==0L)
                }
                db.query("SELECT defectId FROM site_defect_photos GROUP BY defectId HAVING COUNT(*) > "+photoLimits.MAX_PHOTOS).use{c->
                    require(!c.moveToFirst())
                }
                val stockMoves=stockDao.stockMoves()
                require(stockMoves.all(StockRules::valid))
                require(StockRules.balances(stockDao.purchases(),stockDao.deliveries(),stockMoves).all{it.quantity.signum()>=0})
                require(StockRules.validHistory(stockDao.purchases(),stockDao.deliveries(),stockMoves))
                // The logical ZIP writer stores SQLite integers as Long. Reject ranges
                // which would otherwise be truncated while Room maps them to Int.
                db.query("SELECT 1 FROM shift_task_time WHERE ordinal NOT BETWEEN 0 AND 1439 OR minutes NOT BETWEEN 1 AND 1440 LIMIT 1").use{require(!it.moveToFirst())}
                val taskTimes=stockDao.shiftTaskTimes().groupBy{it.shiftId}
                if(taskTimes.isNotEmpty()){
                    val shifts=stockDao.shifts().associateBy{it.id}
                    for((shiftId,rows) in taskTimes){
                        val shift=shifts.getValue(shiftId)
                        ShiftTaskAllocationRules.requireValid(shift,rows)
                    }
                }
                db.query("PRAGMA foreign_key_check").use{require(!it.moveToFirst())}
                db.query("PRAGMA integrity_check").use{require(it.moveToFirst() && it.getString(0)=="ok" && !it.moveToNext())}
                if(docs.isNotEmpty()){
                    val target=File(root,"workspace-pdfs");require(target.isDirectory || target.mkdirs())
                    for((hash,n) in docs){
                        val source=pdfs.getValue("pdf/"+hash+".pdf");require(source.length()==n.toLong())
                        val dest=File(target,hash+".pdf")
                        if(!dest.exists()){
                            val temp=File.createTempFile("restore-",".tmp",target)
                            try{source.inputStream().use{from->temp.outputStream().use{to->from.copyTo(to);to.fd.sync()}};check(temp.renameTo(dest))}finally{temp.delete()}
                        }
                        require(dest.length()==n.toLong() && digest(dest)==hash)
                    }
                }
            })
            return settings
        }finally{dir.deleteRecursively()}
    }
}
