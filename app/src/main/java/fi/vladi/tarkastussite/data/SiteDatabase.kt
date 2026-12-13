package fi.vladi.tarkastussite.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.Instant
import java.util.UUID

private fun newId() = UUID.randomUUID().toString()
private fun now() = Instant.now().toString()

@Entity(tableName = "clients")
data class Client(@PrimaryKey val id: String = newId(), val name: String, val contact: String = "", val createdAt: String = now(), val modifiedAt: String = createdAt)

@Entity(tableName = "projects", foreignKeys = [ForeignKey(entity = Client::class, parentColumns = ["id"], childColumns = ["clientId"], onDelete = ForeignKey.RESTRICT)], indices = [Index("clientId")])
data class Project(@PrimaryKey val id: String = newId(), val clientId: String, val name: String, val street: String = "", val city: String = "", val country: String = "FI", val createdAt: String = now(), val modifiedAt: String = createdAt)

@Entity(tableName = "diary", foreignKeys = [ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.RESTRICT)], indices = [Index("projectId")])
data class DiaryEntry(@PrimaryKey val id: String = newId(), val projectId: String, val date: String, val notes: String, val createdAt: String = now(), val modifiedAt: String = createdAt,
    @ColumnInfo(defaultValue = "''") val weather: String = "",
    val workerCount: Int? = null,
    @ColumnInfo(defaultValue = "''") val workPerformed: String = "",
    @ColumnInfo(defaultValue = "''") val deliveries: String = "",
    @ColumnInfo(defaultValue = "''") val interruptions: String = "",
    @ColumnInfo(defaultValue = "''") val safety: String = "",
    @ColumnInfo(defaultValue = "''") val responsible: String = ""
)

@Entity(tableName="diary_workers",primaryKeys=["diaryId","workerId"],foreignKeys=[
    ForeignKey(entity=DiaryEntry::class,parentColumns=["id"],childColumns=["diaryId"],onDelete=ForeignKey.CASCADE),
    ForeignKey(entity=Worker::class,parentColumns=["id"],childColumns=["workerId"],onDelete=ForeignKey.RESTRICT)
],indices=[Index("workerId")])
data class DiaryWorker(val diaryId:String,val workerId:String)

@Entity(tableName = "diary_photos", foreignKeys = [ForeignKey(entity = DiaryEntry::class, parentColumns = ["id"], childColumns = ["diaryId"], onDelete = ForeignKey.RESTRICT)], indices = [Index("diaryId")])
data class DiaryPhoto(@PrimaryKey val id: String = newId(), val diaryId: String, val jpeg: ByteArray, val createdAt: String = now())

data class DiaryPhotoInfo(val id: String, val diaryId: String, val createdAt: String)

@Entity(tableName = "workers")
data class Worker(@PrimaryKey val id: String = newId(), val name: String, val employer: String = "", val createdAt: String = now(), val modifiedAt: String = createdAt)

@Entity(tableName = "work_shifts", foreignKeys = [
    ForeignKey(entity = Worker::class, parentColumns = ["id"], childColumns = ["workerId"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.RESTRICT)
], indices = [Index("workerId"), Index("projectId")])
data class WorkShift(@PrimaryKey val id: String = newId(), val workerId: String, val projectId: String,
    val date: String, val startMinute: Int, val endMinute: Int, val overnight: Boolean, val breakMinutes: Int,
    val notes: String = "", val createdAt: String = now(), val modifiedAt: String = createdAt)

/** Ordinal preserves the sequence of assignments within a completed shift.
 * No task FK: a later task deletion must not erase already reported work. */
@Entity(tableName="shift_task_time",primaryKeys=["shiftId","ordinal"],foreignKeys=[
    ForeignKey(entity=WorkShift::class,parentColumns=["id"],childColumns=["shiftId"],onDelete=ForeignKey.CASCADE)
])
data class ShiftTaskTime(val shiftId:String,val ordinal:Int,val taskId:String?,val taskTitle:String,val minutes:Int)

@Entity(tableName = "site_tasks", foreignKeys = [
    ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = Worker::class, parentColumns = ["id"], childColumns = ["workerId"], onDelete = ForeignKey.RESTRICT)
], indices = [Index("projectId"), Index("workerId")])
data class SiteTask(@PrimaryKey val id: String = newId(), val projectId: String, val workerId: String? = null,
    val title: String, val startDate: String, val endDate: String, val status: String = "planned",
    val notes: String = "", val createdAt: String = now(), val modifiedAt: String = createdAt,
    @ColumnInfo(defaultValue = "''") val resources: String = "",
    @ColumnInfo(defaultValue = "''") val materials: String = "",
    @ColumnInfo(defaultValue = "''") val risks: String = "",
    @ColumnInfo(defaultValue = "''") val quality: String = "",
    @ColumnInfo(defaultValue = "0") val progress: Int = 0,
    val actualStart: String? = null, val actualEnd: String? = null)

@Entity(tableName = "task_dependencies", primaryKeys = ["taskId","predecessorId"], foreignKeys = [
    ForeignKey(entity = SiteTask::class, parentColumns = ["id"], childColumns = ["taskId"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = SiteTask::class, parentColumns = ["id"], childColumns = ["predecessorId"], onDelete = ForeignKey.RESTRICT)
], indices = [Index("predecessorId")])
data class TaskDependency(val taskId: String, val predecessorId: String)

@Entity(tableName = "estimates", foreignKeys = [ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.RESTRICT)], indices = [Index("projectId")])
data class Estimate(@PrimaryKey val id: String = newId(), val projectId: String, val title: String, val currency: String = "EUR",
    val date: String, val validUntil: String? = null, val terms: String = "", val createdAt: String = now(), val modifiedAt: String = createdAt)

@Entity(tableName = "estimate_lines", foreignKeys = [ForeignKey(entity = Estimate::class, parentColumns = ["id"], childColumns = ["estimateId"], onDelete = ForeignKey.RESTRICT)], indices = [Index("estimateId")])
data class EstimateLine(@PrimaryKey val id: String = newId(), val estimateId: String, val description: String, val category: String,
    val quantity: String, val unit: String, val costPerUnit: String, val markupPercent: String, val vatPercent: String,
    val createdAt: String = now(), val modifiedAt: String = createdAt)

@Entity(tableName = "change_orders", foreignKeys = [ForeignKey(entity = Estimate::class, parentColumns = ["id"], childColumns = ["estimateId"], onDelete = ForeignKey.RESTRICT)], indices = [Index("estimateId")])
data class ChangeOrder(@PrimaryKey val id: String = newId(), val estimateId: String, val title: String, val description: String,
    val kind: String, val date: String, val net: String, val vatPercent: String, val currency: String,
    val status: String = "draft", val decisionDate: String? = null, val decidedBy: String = "", val decisionReference: String = "",
    val createdAt: String = now(), val modifiedAt: String = createdAt)

@Entity(tableName = "financial_entries", foreignKeys = [ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.RESTRICT)], indices = [Index("projectId")])
data class FinancialEntry(@PrimaryKey val id: String = newId(), val projectId: String, val direction: String,
    val category: String, val date: String, val description: String, val counterparty: String, val reference: String,
    val currency: String, val net: String, val vat: String, val createdAt: String = now(), val modifiedAt: String = createdAt)

@Entity(tableName = "receipt_images", foreignKeys = [ForeignKey(entity = FinancialEntry::class, parentColumns = ["id"], childColumns = ["entryId"], onDelete = ForeignKey.RESTRICT)], indices = [Index("entryId")])
data class ReceiptImage(@PrimaryKey val id: String = newId(), val entryId: String, val jpeg: ByteArray, val createdAt: String = now())
data class ReceiptInfo(val id: String, val entryId: String, val createdAt: String)

@Entity(tableName = "safety_rounds", foreignKeys = [ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.RESTRICT)], indices = [Index("projectId")])
data class SafetyRound(@PrimaryKey val id: String = newId(), val projectId: String, val method: String, val date: String,
    val participants: String, val scope: String, val notes: String = "", val createdAt: String = now(), val modifiedAt: String = createdAt)

@Entity(tableName = "safety_counts", foreignKeys = [ForeignKey(entity = SafetyRound::class, parentColumns = ["id"], childColumns = ["roundId"], onDelete = ForeignKey.RESTRICT)], indices = [Index(value=["roundId","zone","category"],unique=true)])
data class SafetyCount(@PrimaryKey val id: String = newId(), val roundId: String, val zone: String, val category: String,
    val correct: Int, val incorrect: Int, val createdAt: String = now(), val modifiedAt: String = createdAt)

@Entity(tableName = "safety_findings", foreignKeys = [ForeignKey(entity = SafetyRound::class, parentColumns = ["id"], childColumns = ["roundId"], onDelete = ForeignKey.RESTRICT)], indices = [Index("roundId")])
data class SafetyFinding(@PrimaryKey val id: String = newId(), val roundId: String, val category: String, val zone: String,
    val description: String, val action: String, val responsible: String, val dueDate: String?,
    val immediateDanger: Boolean, val closedDate: String? = null, val closureNote: String = "",
    val createdAt: String = now(), val modifiedAt: String = createdAt)

@Entity(tableName="safety_photos",foreignKeys=[ForeignKey(entity=SafetyFinding::class,parentColumns=["id"],childColumns=["findingId"],onDelete=ForeignKey.RESTRICT)],indices=[Index("findingId")])
data class SafetyPhoto(@PrimaryKey val id:String=newId(),val findingId:String,val phase:String,val jpeg:ByteArray,val createdAt:String=now())
data class SafetyPhotoInfo(val id:String,val findingId:String,val phase:String,val createdAt:String)

@Entity(tableName="suppliers")
data class Supplier(@PrimaryKey val id:String=newId(),val name:String,val contact:String="",val reference:String="",val createdAt:String=now(),val modifiedAt:String=createdAt)

@Entity(tableName="purchase_items",foreignKeys=[
    ForeignKey(entity=Project::class,parentColumns=["id"],childColumns=["projectId"],onDelete=ForeignKey.RESTRICT),
    ForeignKey(entity=Supplier::class,parentColumns=["id"],childColumns=["supplierId"],onDelete=ForeignKey.RESTRICT)
],indices=[Index("projectId"),Index("supplierId")])
data class PurchaseItem(@PrimaryKey val id:String=newId(),val projectId:String,val supplierId:String,val description:String,
    val quantity:String,val unit:String,val unitCost:String,val vatPercent:String,val currency:String,val date:String,val expectedDate:String?,
    val status:String="planned",val reference:String="",val notes:String="",val createdAt:String=now(),val modifiedAt:String=createdAt)

@Entity(tableName="purchase_deliveries",foreignKeys=[ForeignKey(entity=PurchaseItem::class,parentColumns=["id"],childColumns=["purchaseId"],onDelete=ForeignKey.RESTRICT)],indices=[Index("purchaseId")])
data class PurchaseDelivery(@PrimaryKey val id:String=newId(),val purchaseId:String,val date:String,val accepted:String,val rejected:String,
    val reference:String,val receivedBy:String,val notes:String="",val createdAt:String=now())

@Entity(tableName="handovers",foreignKeys=[ForeignKey(entity=Project::class,parentColumns=["id"],childColumns=["projectId"],onDelete=ForeignKey.RESTRICT)],indices=[Index("projectId")])
data class Handover(@PrimaryKey val id:String=newId(),val projectId:String,val title:String,val date:String,val participants:String,val scope:String,
    val notes:String="",val decision:String="draft",val decisionDate:String?=null,val decidedBy:String="",val decisionReference:String="",
    val createdAt:String=now(),val modifiedAt:String=createdAt)

@Entity(tableName="handover_defects",foreignKeys=[ForeignKey(entity=Handover::class,parentColumns=["id"],childColumns=["handoverId"],onDelete=ForeignKey.RESTRICT)],indices=[Index("handoverId")])
data class HandoverDefect(@PrimaryKey val id:String=newId(),val handoverId:String,val location:String,val description:String,val action:String,
    val responsible:String,val dueDate:String?,val closedDate:String?=null,val verifiedBy:String="",val closureNote:String="",
    val createdAt:String=now(),val modifiedAt:String=createdAt)

@Entity(tableName="warranties",foreignKeys=[ForeignKey(entity=Project::class,parentColumns=["id"],childColumns=["projectId"],onDelete=ForeignKey.RESTRICT)],indices=[Index("projectId")])
data class Warranty(@PrimaryKey val id:String=newId(),val projectId:String,val title:String,val scope:String,val provider:String,val reference:String,
    val startDate:String,val endDate:String,val notes:String="",val createdAt:String=now(),val modifiedAt:String=createdAt)

@Entity(tableName="warranty_events",foreignKeys=[ForeignKey(entity=Warranty::class,parentColumns=["id"],childColumns=["warrantyId"],onDelete=ForeignKey.RESTRICT)],indices=[Index("warrantyId")])
data class WarrantyEvent(@PrimaryKey val id:String=newId(),val warrantyId:String,val kind:String,val date:String,val location:String,val description:String,
    val responsible:String,val action:String,val dueDate:String?,val closedDate:String?=null,val verifiedBy:String="",val closureNote:String="",
    val createdAt:String=now(),val modifiedAt:String=createdAt)

@Entity(tableName="warranty_photos",foreignKeys=[ForeignKey(entity=WarrantyEvent::class,parentColumns=["id"],childColumns=["eventId"],onDelete=ForeignKey.RESTRICT)],indices=[Index("eventId")])
data class WarrantyPhoto(@PrimaryKey val id:String=newId(),val eventId:String,val phase:String,val jpeg:ByteArray,val createdAt:String=now())
data class WarrantyPhotoInfo(val id:String,val eventId:String,val phase:String,val createdAt:String)

@Entity(tableName="tep_roots",indices=[Index(value=["revisionId"],unique=true)])
data class TepRoot(@PrimaryKey val entityId:String,val entityType:String,val workspaceId:String,val revisionId:String,val sha256:String,val raw:ByteArray,val projectionHash:String)

@Entity(tableName="tep_revisions",indices=[Index("entityId")])
data class TepRevision(@PrimaryKey val revisionId:String,val entityId:String,val workspaceId:String,val sha256:String,val raw:ByteArray)

@Entity(tableName="workspace_documents",foreignKeys=[ForeignKey(entity=Project::class,parentColumns=["id"],childColumns=["projectId"],onDelete=ForeignKey.RESTRICT)],indices=[Index("projectId")])
data class WorkspaceDocument(@PrimaryKey val id:String,val workspaceId:String,val projectId:String,val kind:String,val sourceApp:String,
    val title:String,val bytes:Int,val sha256:String,val createdAt:String,val descriptorHash:String,val importedAt:String=now())

@Entity(tableName="workspace_log")
data class WorkspaceLog(@PrimaryKey val id:String=newId(),val operation:String,val success:Boolean,val reference:String="",val createdAt:String=now())

@Entity(tableName="handover_photos",foreignKeys=[ForeignKey(entity=HandoverDefect::class,parentColumns=["id"],childColumns=["defectId"],onDelete=ForeignKey.RESTRICT)],indices=[Index("defectId")])
data class HandoverPhoto(@PrimaryKey val id:String=newId(),val defectId:String,val phase:String,val jpeg:ByteArray,val createdAt:String=now())
data class HandoverPhotoInfo(val id:String,val defectId:String,val phase:String,val createdAt:String)

@Entity(tableName="photo_markup",primaryKeys=["kind","photoId"])
data class PhotoMarkup(val kind:String,val photoId:String,val marks:String,val modifiedAt:String=now())

@Entity(tableName="checklist_templates")
data class ChecklistTemplate(@PrimaryKey val id:String=newId(),val title:String,val items:String,val createdAt:String=now(),val modifiedAt:String=createdAt)

@Entity(tableName="checklist_runs",foreignKeys=[ForeignKey(entity=Project::class,parentColumns=["id"],childColumns=["projectId"],onDelete=ForeignKey.RESTRICT)],indices=[Index("projectId")])
data class ChecklistRun(@PrimaryKey val id:String=newId(),val projectId:String,val title:String,val date:String,
    val items:String,val checks:String,val notes:String="",val createdAt:String=now(),val modifiedAt:String=createdAt)

@Entity(tableName="stock_moves",foreignKeys=[ForeignKey(entity=Project::class,parentColumns=["id"],childColumns=["projectId"],onDelete=ForeignKey.RESTRICT)],indices=[Index("projectId")])
data class StockMove(@PrimaryKey val id:String=newId(),val projectId:String,val material:String,val unit:String,
    val direction:String,val quantity:String,val date:String,val notes:String="",val createdAt:String=now())

@Entity(tableName="project_areas",foreignKeys=[ForeignKey(entity=Project::class,parentColumns=["id"],childColumns=["projectId"],onDelete=ForeignKey.CASCADE)],indices=[Index("projectId")])
data class ProjectArea(@PrimaryKey val id:String=newId(),val projectId:String,val name:String,val dueDate:String?=null)

@Entity(tableName="site_task_areas",foreignKeys=[
    ForeignKey(entity=SiteTask::class,parentColumns=["id"],childColumns=["taskId"],onDelete=ForeignKey.CASCADE),
    ForeignKey(entity=ProjectArea::class,parentColumns=["id"],childColumns=["areaId"],onDelete=ForeignKey.RESTRICT)],indices=[Index("areaId")])
data class SiteTaskArea(@PrimaryKey val taskId:String,val areaId:String)

@Entity(tableName="work_shift_areas",foreignKeys=[
    ForeignKey(entity=WorkShift::class,parentColumns=["id"],childColumns=["shiftId"],onDelete=ForeignKey.CASCADE),
    ForeignKey(entity=ProjectArea::class,parentColumns=["id"],childColumns=["areaId"],onDelete=ForeignKey.RESTRICT)],indices=[Index("areaId")])
data class WorkShiftArea(@PrimaryKey val shiftId:String,val areaId:String)

@Dao
interface SiteDao {
    @Query("SELECT * FROM diary_workers") fun diaryWorkers():List<DiaryWorker>
    @Query("DELETE FROM diary_workers WHERE diaryId=:id") fun clearDiaryWorkers(id:String)
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertDiaryWorkers(values:List<DiaryWorker>)
    @Transaction fun saveDiaryAndWorkers(value:DiaryEntry,existing:Boolean,workerIds:List<String>){
        require(workerIds.size==workerIds.toSet().size)
        if(existing)check(updateDiary(value)==1) else insertDiary(value)
        clearDiaryWorkers(value.id)
        if(workerIds.isNotEmpty())insertDiaryWorkers(workerIds.map{DiaryWorker(value.id,it)})
    }

    @Query("SELECT * FROM site_defect_workers") fun defectWorkers():List<DefectWorker>
    @Query("DELETE FROM site_defect_workers WHERE defectId=:id") fun clearDefectWorkers(id:String)
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertDefectWorkers(values:List<DefectWorker>)
    @Query("SELECT * FROM site_task_workers") fun taskWorkers():List<TaskWorker>
    @Query("DELETE FROM site_task_workers WHERE taskId=:id") fun clearTaskWorkers(id:String)
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertTaskWorkers(values:List<TaskWorker>)
    @Query("SELECT * FROM project_workers") fun projectWorkers():List<ProjectWorker>
    @Query("DELETE FROM project_workers WHERE projectId=:id") fun clearProjectWorkers(id:String)
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertProjectWorkers(values:List<ProjectWorker>)

    @Transaction fun setProjectWorkers(projectId:String,workerIds:List<String>){
        require(projects().any{it.id==projectId})
        require(workerIds.size==workerIds.toSet().size)
        clearProjectWorkers(projectId)
        if(workerIds.isNotEmpty())insertProjectWorkers(workerIds.map{ProjectWorker(projectId,it)})
    }

    @Transaction fun saveProjectAndWorkers(value:Project,existing:Boolean,workerIds:List<String>){
        if(existing)check(updateProject(value)==1) else insertProject(value)
        setProjectWorkers(value.id,workerIds)
    }

    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertShifts(values:List<WorkShift>)
    @Transaction fun saveNewShifts(values:List<WorkShift>){
        require(values.isNotEmpty() && values.map{it.workerId}.toSet().size==values.size)
        val current=shifts().groupBy{it.workerId}
        for(value in values){
            require(fi.vladi.tarkastussite.WorkTime.minutes(value)!=null)
            require(current[value.workerId].orEmpty().none{fi.vladi.tarkastussite.WorkTime.overlaps(it,value)})
        }
        insertShifts(values)
    }


    @Query("DELETE FROM clients WHERE id=:id AND NOT EXISTS (SELECT 1 FROM tep_roots WHERE entityId=:id AND entityType='client')") fun deleteClient(id:String):Int
    @Query("DELETE FROM projects WHERE id=:id AND NOT EXISTS (SELECT 1 FROM tep_roots WHERE entityId=:id AND entityType='project')") fun deleteProject(id:String):Int
    @Query("DELETE FROM workers WHERE id=:id") fun deleteWorker(id:String):Int
    @Query("DELETE FROM diary WHERE id=:id") fun deleteDiaryRow(id:String):Int
    @Query("DELETE FROM work_shifts WHERE id=:id") fun deleteShift(id:String):Int
    @Query("DELETE FROM site_tasks WHERE id=:id") fun deleteTaskRow(id:String):Int
    @Query("DELETE FROM estimates WHERE id=:id") fun deleteEstimate(id:String):Int
    @Query("DELETE FROM financial_entries WHERE id=:id") fun deleteFinancialRow(id:String):Int
    @Query("DELETE FROM safety_rounds WHERE id=:id") fun deleteSafetyRound(id:String):Int
    @Query("DELETE FROM safety_counts WHERE id=:id") fun deleteSafetyCount(id:String):Int
    @Query("DELETE FROM safety_findings WHERE id=:id") fun deleteSafetyFindingRow(id:String):Int
    @Query("DELETE FROM suppliers WHERE id=:id") fun deleteSupplier(id:String):Int
    @Query("DELETE FROM purchase_items WHERE id=:id") fun deletePurchase(id:String):Int
    @Query("DELETE FROM purchase_deliveries WHERE id=:id") fun deleteDeliveryRow(id:String):Int
    @Query("DELETE FROM handover_defects WHERE id=:id") fun deleteHandoverDefectRow(id:String):Int
    @Query("DELETE FROM warranties WHERE id=:id") fun deleteWarranty(id:String):Int
    @Query("DELETE FROM checklist_templates WHERE id=:id") fun deleteChecklistTemplate(id:String):Int
    @Query("DELETE FROM checklist_runs WHERE id=:id") fun deleteChecklistRun(id:String):Int
    @Query("DELETE FROM stock_moves WHERE id=:id") fun deleteStockMoveRow(id:String):Int
    @Query("DELETE FROM change_orders WHERE id=:id AND status IN ('draft','proposed')") fun deleteChange(id:String):Int
    @Query("DELETE FROM handovers WHERE id=:id AND decision='draft'") fun deleteHandover(id:String):Int
    @Query("DELETE FROM warranty_events WHERE id=:id AND closedDate IS NULL") fun deleteWarrantyEventRow(id:String):Int

    @Transaction fun deleteDiaryRecord(id:String):Int {
        photos().filter{it.diaryId==id}.forEach{check(deletePhoto(it.id,id)==1)}
        return deleteDiaryRow(id)
    }
    @Transaction fun deleteFinancialRecord(id:String):Int {
        receipts().filter{it.entryId==id}.forEach{check(deleteReceipt(it.id,id)==1)}
        return deleteFinancialRow(id)
    }
    @Transaction fun deleteSafetyFindingRecord(id:String):Int {
        safetyPhotos().filter{it.findingId==id}.forEach{check(deleteSafetyPhoto(it.id,id)==1)}
        return deleteSafetyFindingRow(id)
    }
    @Transaction fun deleteHandoverDefectRecord(id:String):Int {
        val defect=handoverDefects().firstOrNull{it.id==id} ?: return 0
        if(handovers().none{it.id==defect.handoverId && it.decision=="draft"})return 0
        handoverPhotos().filter{it.defectId==id}.forEach{
            check(deleteHandoverPhotoRow(it.id,id)==1)
            deletePhotoMarkup("handover",it.id)
        }
        check(deleteHandoverDefectRow(id)==1)
        return 1
    }
    @Transaction fun deleteWarrantyEventRecord(id:String):Int {
        if(warrantyEvents().none{it.id==id && it.closedDate==null})return 0
        warrantyPhotos().filter{it.eventId==id}.forEach{check(deleteWarrantyPhoto(it.id,id)==1)}
        check(deleteWarrantyEventRow(id)==1)
        return 1
    }
    @Transaction fun deleteTaskRecord(id:String):Int {
        // Other tasks must be unlinked first; only the selected task's links may go.
        if(dependencies().any{it.predecessorId==id})return 0
        clearDependencies(id)
        return deleteTaskRow(id)
    }
    @Transaction fun deleteStockMovement(id:String):Int {
        if(!fi.vladi.tarkastussite.StockRules.validHistory(purchases(),deliveries(),stockMoves().filterNot{it.id==id}))return 0
        return deleteStockMoveRow(id)
    }
    @Transaction fun deletePurchaseDelivery(id:String):Int {
        if(!fi.vladi.tarkastussite.StockRules.validHistory(purchases(),deliveries().filterNot{it.id==id},stockMoves()))return 0
        return deleteDeliveryRow(id)
    }

    @Query("SELECT * FROM stock_moves ORDER BY date DESC,createdAt DESC,id") fun stockMoves():List<StockMove>
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertStockMove(value:StockMove)
    @Transaction fun saveStockMove(value:StockMove){
        require(fi.vladi.tarkastussite.StockRules.valid(value))
        require(fi.vladi.tarkastussite.StockRules.canAppend(value,purchases(),deliveries(),stockMoves()))
        insertStockMove(value)
    }
    @Query("SELECT * FROM checklist_templates ORDER BY title,id") fun checklistTemplates():List<ChecklistTemplate>
    @Query("SELECT * FROM checklist_runs ORDER BY date DESC,createdAt DESC,id") fun checklistRuns():List<ChecklistRun>
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertChecklistTemplate(value:ChecklistTemplate)
    @Update fun updateChecklistTemplate(value:ChecklistTemplate):Int
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertChecklistRun(value:ChecklistRun)
    @Update fun updateChecklistRun(value:ChecklistRun):Int
    @Transaction fun saveChecklistTemplate(value:ChecklistTemplate,existing:Boolean){
        require(fi.vladi.tarkastussite.ChecklistRules.valid(value))
        if(existing)check(updateChecklistTemplate(value)==1) else insertChecklistTemplate(value)
    }
    @Transaction fun saveChecklistRun(value:ChecklistRun,existing:Boolean){
        require(fi.vladi.tarkastussite.ChecklistRules.valid(value))
        if(existing){
            val old=requireNotNull(checklistRuns().find{it.id==value.id})
            require(old.projectId==value.projectId && old.items==value.items && old.title==value.title && old.createdAt==value.createdAt)
            check(updateChecklistRun(value)==1)
        }else insertChecklistRun(value)
    }
    @Query("SELECT * FROM workspace_documents WHERE projectId=:projectId AND workspaceId=:workspaceId ORDER BY createdAt DESC,id") fun workspaceDocuments(projectId:String,workspaceId:String):List<WorkspaceDocument>
    @Query("SELECT * FROM workspace_documents WHERE id=:id") fun workspaceDocument(id:String):WorkspaceDocument?
    @Query("SELECT DISTINCT workspaceId FROM workspace_documents") fun documentWorkspaces():List<String>
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertWorkspaceDocument(value:WorkspaceDocument)
    @Query("SELECT * FROM workspace_log ORDER BY createdAt DESC,id LIMIT 200") fun workspaceLog():List<WorkspaceLog>
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertWorkspaceLog(value:WorkspaceLog)
    @Query("SELECT * FROM tep_revisions WHERE entityId=:entityId") fun tepRevisions(entityId:String):List<TepRevision>
    @Query("SELECT * FROM tep_revisions WHERE revisionId=:revisionId") fun tepRevision(revisionId:String):TepRevision?
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertTepRevision(value:TepRevision)
    @Update fun updateTepRoot(value:TepRoot):Int
    @Query("SELECT * FROM tep_roots") fun tepRoots():List<TepRoot>
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertTepRoot(value:TepRoot)
    @Transaction fun importTep(workspace:String,pack:fi.vladi.tarkastussite.tep.Tep.Package):Int =
        fi.vladi.tarkastussite.SiteTep.importRoots(this,workspace,pack)
    @Transaction fun exportTepRoots(workspace:String,device:String,projectId:String):List<ByteArray> =
        fi.vladi.tarkastussite.SiteTep.exportRoots(this,workspace,device,projectId)
    @Query("SELECT * FROM warranties ORDER BY endDate,createdAt,id") fun warranties():List<Warranty>
    @Query("SELECT * FROM warranty_events ORDER BY date DESC,createdAt DESC,id") fun warrantyEvents():List<WarrantyEvent>
    @Query("SELECT id,eventId,phase,createdAt FROM warranty_photos ORDER BY createdAt,id") fun warrantyPhotos():List<WarrantyPhotoInfo>
    @Query("SELECT jpeg FROM warranty_photos WHERE id=:id") fun warrantyPhotoBytes(id:String):ByteArray?
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertWarranty(value:Warranty)
    @Update fun updateWarranty(value:Warranty):Int
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertWarrantyEvent(value:WarrantyEvent)
    @Update fun updateWarrantyEvent(value:WarrantyEvent):Int
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertWarrantyPhoto(value:WarrantyPhoto)
    @Query("DELETE FROM warranty_photos WHERE id=:id AND eventId=:eventId") fun deleteWarrantyPhotoRow(id:String,eventId:String):Int
    @Transaction fun deleteWarrantyPhoto(id:String,eventId:String):Int {
        val n=deleteWarrantyPhotoRow(id,eventId)
        if(n==1)deletePhotoMarkup("warranty",id)
        return n
    }
    @Transaction fun saveWarranty(value:Warranty,existing:Boolean) {
        require(fi.vladi.tarkastussite.WarrantyRules.valid(value))
        val old=warranties().find{it.id==value.id}
        require(existing==(old!=null))
        if(existing) {
            require(old?.projectId==value.projectId)
            if(warrantyEvents().any{it.warrantyId==value.id}) require(old.startDate==value.startDate && old.endDate==value.endDate && old.scope==value.scope && old.provider==value.provider && old.reference==value.reference)
            check(updateWarranty(value)==1)
        } else insertWarranty(value)
    }
    @Transaction fun saveWarrantyEvent(value:WarrantyEvent,existing:Boolean) {
        val warranty=requireNotNull(warranties().find{it.id==value.warrantyId})
        val old=warrantyEvents().find{it.id==value.id}
        require(existing==(old!=null))
        require(fi.vladi.tarkastussite.WarrantyRules.validEvent(warranty,value) && fi.vladi.tarkastussite.WarrantyRules.transition(old,value))
        if(existing) check(updateWarrantyEvent(value)==1) else insertWarrantyEvent(value)
    }
    @Transaction fun addWarrantyPhoto(value:WarrantyPhoto) {
        require(value.phase in listOf("before","after") && value.jpeg.isNotEmpty() && value.jpeg.size<=350000)
        require(warrantyPhotos().count{it.eventId==value.eventId && it.phase==value.phase}<20)
        insertWarrantyPhoto(value)
    }
    @Query("SELECT * FROM site_defects ORDER BY date DESC,createdAt DESC,id")
    fun siteDefects():List<SiteDefect>
    @Query("SELECT * FROM site_defects WHERE id=:id")
    fun siteDefect(id:String):SiteDefect?
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertSiteDefect(value:SiteDefect)
    @Update fun updateSiteDefect(value:SiteDefect):Int
    @Query("DELETE FROM site_defects WHERE id=:id") fun deleteSiteDefect(id:String):Int
    @Transaction fun saveSiteDefect(value:SiteDefect,existing:Boolean,additionalWorkers:List<String> = emptyList()){
        require(SiteDefectRules.valid(value))
        require((siteDefect(value.id)!=null)==existing)
        require(additionalWorkers.size==additionalWorkers.toSet().size && value.workerId !in additionalWorkers)
        if(existing) check(updateSiteDefect(value)==1) else insertSiteDefect(value)
        clearDefectWorkers(value.id)
        if(additionalWorkers.isNotEmpty())insertDefectWorkers(additionalWorkers.map{DefectWorker(value.id,it)})
    }
    @Query("SELECT id,defectId,createdAt FROM site_defect_photos ORDER BY createdAt,id")
    fun siteDefectPhotos():List<SiteDefectPhotoInfo>
    @Query("SELECT jpeg FROM site_defect_photos WHERE id=:id AND defectId=:defectId")
    fun siteDefectPhoto(id:String,defectId:String):ByteArray?
    @Query("SELECT COUNT(*) FROM site_defect_photos WHERE defectId=:defectId")
    fun siteDefectPhotoCount(defectId:String):Int
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertSiteDefectPhoto(value:SiteDefectPhoto)
    @Query("DELETE FROM site_defect_photos WHERE id=:id AND defectId=:defectId")
    fun deleteSiteDefectPhoto(id:String,defectId:String):Int
    @Transaction fun addSiteDefectPhoto(value:SiteDefectPhoto){
        require(value.jpeg.size in 1..SiteDefectRules.MAX_PHOTO_BYTES)
        require(siteDefectPhotoCount(value.defectId)<SiteDefectRules.MAX_PHOTOS)
        insertSiteDefectPhoto(value)
    }
    @Query("SELECT * FROM handovers ORDER BY date DESC,createdAt DESC,id") fun handovers():List<Handover>
    @Query("SELECT * FROM photo_markup WHERE kind=:kind AND photoId=:photoId") fun photoMarkup(kind:String,photoId:String):PhotoMarkup?
    @Insert(onConflict=OnConflictStrategy.REPLACE) fun putPhotoMarkup(value:PhotoMarkup)
    @Query("DELETE FROM photo_markup WHERE kind=:kind AND photoId=:photoId") fun deletePhotoMarkup(kind:String,photoId:String)
    @Transaction fun savePhotoMarkup(kind:String,id:String,marks:String) {
        require(fi.vladi.tarkastussite.PhotoMarks.decode(marks).let{it.size<=128})
        val bytes=when(kind){
            "diary"->photoBytes(id)
            "receipt"->receiptBytes(id)
            "safety"->safetyPhotoBytes(id)
            "warranty"->warrantyPhotoBytes(id)
            "handover"->{
                val photo=requireNotNull(handoverPhotos().find{it.id==id})
                val defect=requireNotNull(handoverDefects().find{it.id==photo.defectId})
                val h=requireNotNull(handovers().find{it.id==defect.handoverId})
                require(fi.vladi.tarkastussite.HandoverEvidence.editable(h,defect,photo.phase))
                handoverPhotoBytes(id)
            }
            else->null
        }
        require(bytes!=null)
        if(marks=="[]")deletePhotoMarkup(kind,id) else putPhotoMarkup(PhotoMarkup(kind,id,marks))
    }
    @Query("SELECT id,defectId,phase,createdAt FROM handover_photos ORDER BY createdAt,id") fun handoverPhotos():List<HandoverPhotoInfo>
    @Query("SELECT jpeg FROM handover_photos WHERE id=:id") fun handoverPhotoBytes(id:String):ByteArray?
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertHandoverPhoto(value:HandoverPhoto)
    @Query("DELETE FROM handover_photos WHERE id=:id AND defectId=:defectId") fun deleteHandoverPhotoRow(id:String,defectId:String):Int
    @Transaction fun addHandoverPhoto(value:HandoverPhoto) {
        val defect=requireNotNull(handoverDefects().find{it.id==value.defectId})
        val h=requireNotNull(handovers().find{it.id==defect.handoverId})
        require(fi.vladi.tarkastussite.HandoverEvidence.editable(h,defect,value.phase))
        require(value.jpeg.isNotEmpty() && value.jpeg.size<=350000)
        require(handoverPhotos().count{it.defectId==value.defectId && it.phase==value.phase}<20)
        insertHandoverPhoto(value)
    }
    @Transaction fun removeHandoverPhoto(id:String,defectId:String) {
        val photo=requireNotNull(handoverPhotos().find{it.id==id && it.defectId==defectId})
        val defect=requireNotNull(handoverDefects().find{it.id==defectId})
        val h=requireNotNull(handovers().find{it.id==defect.handoverId})
        require(fi.vladi.tarkastussite.HandoverEvidence.editable(h,defect,photo.phase))
        check(deleteHandoverPhotoRow(id,defectId)==1)
        deletePhotoMarkup("handover",id)
    }
    @Query("SELECT * FROM handover_defects ORDER BY createdAt,id") fun handoverDefects():List<HandoverDefect>
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertHandover(value:Handover)
    @Update fun updateHandover(value:Handover):Int
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertHandoverDefect(value:HandoverDefect)
    @Update fun updateHandoverDefect(value:HandoverDefect):Int
    @Transaction fun saveHandover(value:Handover,existing:Boolean) {
        val old=handovers().find{it.id==value.id}
        require(existing==(old!=null))
        require(fi.vladi.tarkastussite.HandoverRules.valid(value))
        require(fi.vladi.tarkastussite.HandoverRules.transition(old,value,handoverDefects().filter{it.handoverId==value.id}))
        if(existing) check(updateHandover(value)==1) else insertHandover(value)
    }
    @Transaction fun saveHandoverDefect(value:HandoverDefect,existing:Boolean) {
        val round=requireNotNull(handovers().find{it.id==value.handoverId})
        val old=handoverDefects().find{it.id==value.id}
        require(existing==(old!=null))
        require(fi.vladi.tarkastussite.HandoverRules.validDefect(round,value))
        require(fi.vladi.tarkastussite.HandoverRules.defectTransition(round,old,value))
        if(existing) check(updateHandoverDefect(value)==1) else insertHandoverDefect(value)
    }
    @Query("SELECT * FROM suppliers ORDER BY name,id") fun suppliers():List<Supplier>
    @Query("SELECT * FROM purchase_items ORDER BY date DESC,createdAt DESC,id") fun purchases():List<PurchaseItem>
    @Query("SELECT * FROM purchase_deliveries ORDER BY date DESC,createdAt DESC,id") fun deliveries():List<PurchaseDelivery>
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertSupplier(value:Supplier)
    @Update fun updateSupplier(value:Supplier):Int
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertPurchase(value:PurchaseItem)
    @Update fun updatePurchase(value:PurchaseItem):Int
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertDelivery(value:PurchaseDelivery)
    @Transaction fun saveSupplier(value:Supplier,existing:Boolean) {
        require(value.name.isNotBlank())
        if(existing) check(updateSupplier(value)==1) else insertSupplier(value)
    }
    @Transaction fun savePurchase(value:PurchaseItem,existing:Boolean) {
        val old=purchases().find{it.id==value.id}
        require(existing==(old!=null))
        require(fi.vladi.tarkastussite.PurchaseRules.valid(value))
        require(fi.vladi.tarkastussite.PurchaseRules.transition(old,value,deliveries().filter{it.purchaseId==value.id}))
        if(existing) check(updatePurchase(value)==1) else insertPurchase(value)
    }
    @Transaction fun receivePurchase(value:PurchaseDelivery) {
        val purchase=requireNotNull(purchases().find{it.id==value.purchaseId})
        require(fi.vladi.tarkastussite.PurchaseRules.validDelivery(purchase,value,deliveries().filter{it.purchaseId==purchase.id}))
        insertDelivery(value)
    }
    @Query("SELECT id, findingId, phase, createdAt FROM safety_photos ORDER BY createdAt,id") fun safetyPhotos():List<SafetyPhotoInfo>
    @Query("SELECT jpeg FROM safety_photos WHERE id=:id") fun safetyPhotoBytes(id:String):ByteArray?
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertSafetyPhoto(value:SafetyPhoto)
    @Query("DELETE FROM safety_photos WHERE id=:id AND findingId=:findingId") fun deleteSafetyPhotoRow(id:String,findingId:String):Int
    @Transaction fun deleteSafetyPhoto(id:String,findingId:String):Int {
        val n=deleteSafetyPhotoRow(id,findingId)
        if(n==1)deletePhotoMarkup("safety",id)
        return n
    }
    @Transaction fun addSafetyPhoto(value:SafetyPhoto) {
        require(value.phase in listOf("before","after") && value.jpeg.isNotEmpty() && value.jpeg.size<=350000)
        require(safetyPhotos().count{it.findingId==value.findingId && it.phase==value.phase}<20)
        insertSafetyPhoto(value)
    }
    @Query("SELECT * FROM safety_rounds ORDER BY date DESC, createdAt DESC, id") fun safetyRounds(): List<SafetyRound>
    @Query("SELECT * FROM safety_counts ORDER BY zone, category, id") fun safetyCounts(): List<SafetyCount>
    @Query("SELECT * FROM safety_findings ORDER BY createdAt, id") fun safetyFindings(): List<SafetyFinding>
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertSafetyRound(value:SafetyRound)
    @Update fun updateSafetyRound(value:SafetyRound):Int
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertSafetyCount(value:SafetyCount)
    @Update fun updateSafetyCount(value:SafetyCount):Int
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertSafetyFinding(value:SafetyFinding)
    @Update fun updateSafetyFinding(value:SafetyFinding):Int
    @Transaction fun saveSafetyRound(value:SafetyRound,existing:Boolean) {
        require(fi.vladi.tarkastussite.SafetyRules.valid(value))
        val old=safetyRounds().find{it.id==value.id}
        require(existing==(old!=null))
        if(existing) { require(old?.method==value.method && old.projectId==value.projectId); check(updateSafetyRound(value)==1) } else insertSafetyRound(value)
    }
    @Transaction fun saveSafetyCount(value:SafetyCount,existing:Boolean) {
        val round=requireNotNull(safetyRounds().find{it.id==value.roundId})
        require(fi.vladi.tarkastussite.SafetyRules.validCount(round,value))
        val old=safetyCounts().find{it.id==value.id}
        require(existing==(old!=null))
        if(existing) { require(old?.roundId==value.roundId); check(updateSafetyCount(value)==1) } else insertSafetyCount(value)
    }
    @Transaction fun saveSafetyFinding(value:SafetyFinding,existing:Boolean) {
        val round=requireNotNull(safetyRounds().find{it.id==value.roundId})
        require(fi.vladi.tarkastussite.SafetyRules.validFinding(round,value))
        val old=safetyFindings().find{it.id==value.id}
        require(existing==(old!=null))
        if(existing) { require(old?.roundId==value.roundId); check(updateSafetyFinding(value)==1) } else insertSafetyFinding(value)
    }
    @Query("SELECT * FROM financial_entries ORDER BY date DESC, createdAt DESC, id") fun financialEntries(): List<FinancialEntry>
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertFinancial(value: FinancialEntry)
    @Update fun updateFinancial(value: FinancialEntry): Int
    @Query("SELECT id, entryId, createdAt FROM receipt_images ORDER BY createdAt, id") fun receipts(): List<ReceiptInfo>
    @Query("SELECT jpeg FROM receipt_images WHERE id = :id") fun receiptBytes(id: String): ByteArray?
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertReceipt(value: ReceiptImage)
    @Query("DELETE FROM receipt_images WHERE id = :id AND entryId = :entryId") fun deleteReceiptRow(id: String, entryId: String): Int
    @Transaction fun deleteReceipt(id:String,entryId:String):Int {
        val n=deleteReceiptRow(id,entryId)
        if(n==1)deletePhotoMarkup("receipt",id)
        return n
    }
    @Transaction fun saveFinancial(value: FinancialEntry, existing: Boolean) {
        require(fi.vladi.tarkastussite.FinanceMath.valid(value))
        val old=financialEntries().find{it.id==value.id}
        require(existing==(old!=null))
        if(existing) { require(old?.projectId==value.projectId && old.currency==value.currency); check(updateFinancial(value)==1) }
        else insertFinancial(value)
    }
    @Transaction fun saveScannedExpense(value: FinancialEntry, image: ByteArray) {
        require(value.direction=="expense")
        saveFinancial(value,false)
        addReceipt(ReceiptImage(entryId=value.id,jpeg=image))
    }
    @Transaction fun addReceipt(value: ReceiptImage) {
        require(value.jpeg.isNotEmpty() && value.jpeg.size<=350000 && receipts().count{it.entryId==value.entryId}<20)
        insertReceipt(value)
    }
    @Query("SELECT * FROM change_orders ORDER BY date DESC, createdAt DESC, id") fun changes(): List<ChangeOrder>
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertChange(value: ChangeOrder)
    @Update fun updateChange(value: ChangeOrder): Int
    @Transaction fun saveChange(value: ChangeOrder, existing: Boolean) {
        val estimate=requireNotNull(estimates().find { it.id==value.estimateId })
        require(estimate.currency==value.currency)
        val old=changes().find { it.id==value.id }
        require(existing==(old!=null))
        require(fi.vladi.tarkastussite.ChangeRules.valid(value) && fi.vladi.tarkastussite.ChangeRules.transition(old,value))
        if(existing) check(updateChange(value)==1) else insertChange(value)
    }
    @Query("SELECT * FROM estimates ORDER BY date DESC, createdAt DESC, id") fun estimates(): List<Estimate>
    @Query("SELECT * FROM estimate_lines ORDER BY createdAt, id") fun estimateLines(): List<EstimateLine>
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertEstimate(value: Estimate)
    @Update fun updateEstimate(value: Estimate): Int
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertEstimateLine(value: EstimateLine)
    @Update fun updateEstimateLine(value: EstimateLine): Int
    @Query("DELETE FROM estimate_lines WHERE id = :id AND estimateId = :estimateId") fun deleteEstimateLine(id: String, estimateId: String): Int
    @Transaction fun saveEstimate(value: Estimate, existing: Boolean) {
        require(fi.vladi.tarkastussite.EstimateMath.valid(value))
        val old=estimates().find { it.id==value.id }
        if(existing) {
            require(old!=null)
            require(old.currency==value.currency || (estimateLines().none { it.estimateId==value.id } && changes().none { it.estimateId==value.id }))
            require(old.projectId==value.projectId || changes().none { it.estimateId==value.id })
            check(updateEstimate(value)==1)
        } else insertEstimate(value)
    }
    @Transaction fun saveEstimateLine(value: EstimateLine, existing: Boolean) {
        val estimate=requireNotNull(estimates().find{it.id==value.estimateId})
        require(fi.vladi.tarkastussite.EstimateMath.amounts(value,estimate.currency)!=null)
        val old=estimateLines().find{it.id==value.id}
        require(existing==(old!=null) && (old==null || old.estimateId==value.estimateId))
        if(existing) check(updateEstimateLine(value)==1) else insertEstimateLine(value)
    }
    @Query("SELECT * FROM project_areas ORDER BY name COLLATE NOCASE,id") fun projectAreas():List<ProjectArea>
    @Query("SELECT * FROM project_areas WHERE id=:id") fun projectArea(id:String):ProjectArea?
    @Query("SELECT * FROM site_task_areas") fun siteTaskAreas():List<SiteTaskArea>
    @Query("SELECT * FROM work_shift_areas") fun workShiftAreas():List<WorkShiftArea>
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertProjectArea(value:ProjectArea)
    @Update fun updateProjectArea(value:ProjectArea):Int
    @Query("DELETE FROM project_areas WHERE id=:id AND NOT EXISTS(SELECT 1 FROM site_task_areas WHERE areaId=:id) AND NOT EXISTS(SELECT 1 FROM work_shift_areas WHERE areaId=:id)") fun deleteProjectArea(id:String):Int
    @Query("DELETE FROM site_task_areas WHERE taskId=:id") fun clearTaskArea(id:String)
    @Query("DELETE FROM work_shift_areas WHERE shiftId=:id") fun clearShiftArea(id:String)
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertTaskArea(value:SiteTaskArea)
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertShiftArea(value:WorkShiftArea)

    @Transaction fun saveProjectArea(value:ProjectArea,existing:Boolean){
        require(fi.vladi.tarkastussite.ProjectAreas.valid(value))
        require(projectAreas().none{it.id!=value.id && it.projectId==value.projectId && it.name.equals(value.name,ignoreCase=true)})
        if(existing){
            require(projectArea(value.id)?.projectId==value.projectId)
            check(updateProjectArea(value)==1)
        } else insertProjectArea(value)
    }

    @Transaction fun saveTaskInArea(value:SiteTask,existing:Boolean,predecessors:List<String>,additionalWorkers:List<String>,areaId:String?){
        require(areaId==null || projectArea(areaId)?.projectId==value.projectId)
        if(existing)clearTaskArea(value.id)
        saveTask(value,existing,predecessors,additionalWorkers)
        if(areaId!=null)insertTaskArea(SiteTaskArea(value.id,areaId))
    }

    @Transaction fun saveManualShiftsInArea(values:List<WorkShift>,existing:Boolean,batch:Boolean,areaId:String?){
        require(values.isNotEmpty())
        val areaProject=areaId?.let{requireNotNull(projectArea(it)).projectId}
        require(areaProject==null || values.all{it.projectId==areaProject})
        if(existing)clearShiftArea(values.single().id)
        if(batch)saveNewShifts(values) else saveShift(values.single(),existing)
        if(areaId!=null)values.forEach{insertShiftArea(WorkShiftArea(it.id,areaId))}
    }

    @Transaction fun saveNewShiftsWithWorkers(values:List<WorkShift>,newWorkers:List<Worker>,areaId:String?){
        if(newWorkers.isNotEmpty()){
            val registered=workers().toMutableList()
            val selectedIds=values.mapTo(hashSetOf()){it.workerId}
            for(person in newWorkers){
                require(person.id in selectedIds && person.name.isNotBlank())
                require(fi.vladi.tarkastussite.CrewWorkerEntry.matches(registered,person.name,person.employer).isEmpty())
                insertWorker(person)
                registered.add(person)
            }
        }
        saveManualShiftsInArea(values,false,true,areaId)
    }

    @Transaction fun correctCrewShiftInArea(expected:WorkShift,value:WorkShift,prior:List<ShiftTaskTime>,updated:List<ShiftTaskTime>,areaId:String?){
        require(areaId==null || projectArea(areaId)?.projectId==value.projectId)
        correctCrewShift(expected,value,prior,updated)
        clearShiftArea(value.id)
        if(areaId!=null)insertShiftArea(WorkShiftArea(value.id,areaId))
    }

    @Transaction fun saveCrewShiftInArea(value:WorkShift,allocations:List<ShiftTaskTime>,areaId:String?){
        require(areaId==null || projectArea(areaId)?.projectId==value.projectId)
        saveCrewShift(value,allocations)
        if(areaId!=null)insertShiftArea(WorkShiftArea(value.id,areaId))
    }
    @Query("SELECT * FROM site_tasks ORDER BY startDate, endDate, id") fun tasks(): List<SiteTask>
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertTask(value: SiteTask)
    @Update fun updateTask(value: SiteTask): Int
    @Query("SELECT * FROM task_dependencies ORDER BY taskId, predecessorId") fun dependencies(): List<TaskDependency>
    @Query("DELETE FROM task_dependencies WHERE taskId = :taskId") fun clearDependencies(taskId: String)
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertDependencies(values: List<TaskDependency>)
    @Transaction fun saveTask(value: SiteTask, existing: Boolean, predecessors: List<String>,additionalWorkers:List<String> = emptyList()) {
        require(fi.vladi.tarkastussite.TaskRules.valid(value))
        val current=tasks()
        val edges=dependencies()
        require(fi.vladi.tarkastussite.TaskRules.validDependencies(value,predecessors,current,edges))
        if(existing) check(updateTask(value)==1) else insertTask(value)
        clearDependencies(value.id)
        insertDependencies(predecessors.map { TaskDependency(value.id,it) })
        require(additionalWorkers.size==additionalWorkers.toSet().size && value.workerId !in additionalWorkers)
        clearTaskWorkers(value.id)
        if(additionalWorkers.isNotEmpty())insertTaskWorkers(additionalWorkers.map{TaskWorker(value.id,it)})
    }
    @Query("SELECT * FROM workers ORDER BY name, id") fun workers(): List<Worker>
    @Query("SELECT * FROM work_shifts ORDER BY date DESC, startMinute DESC, id") fun shifts(): List<WorkShift>
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertWorker(value: Worker)
    @Update fun updateWorker(value: Worker): Int
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertShift(value: WorkShift)
    @Update fun updateShift(value: WorkShift): Int
    @Query("SELECT * FROM shift_task_time ORDER BY shiftId, ordinal") fun shiftTaskTimes():List<ShiftTaskTime>
    @Query("SELECT EXISTS(SELECT 1 FROM shift_task_time WHERE shiftId=:id)") fun hasShiftTaskTimes(id:String):Boolean
    @Query("SELECT * FROM work_shifts WHERE id=:id") fun shiftById(id:String):WorkShift?
    @Insert(onConflict=OnConflictStrategy.ABORT) fun insertShiftTaskTimes(values:List<ShiftTaskTime>)
    @Query("SELECT * FROM shift_task_time WHERE shiftId=:id ORDER BY ordinal") fun shiftTaskTimesForShift(id:String):List<ShiftTaskTime>
    @Query("DELETE FROM shift_task_time WHERE shiftId=:id") fun deleteShiftTaskTimesForCorrection(id:String):Int
    @Transaction fun correctCrewShift(expected:WorkShift,value:WorkShift,prior:List<ShiftTaskTime>,updated:List<ShiftTaskTime>){
        require(value.id==expected.id && value.workerId==expected.workerId && value.projectId==expected.projectId && value.createdAt==expected.createdAt)
        check(shiftById(value.id)==expected && prior.isNotEmpty() && shiftTaskTimesForShift(value.id)==prior)
        fi.vladi.tarkastussite.ShiftTaskAllocationRules.requireValid(value,updated)
        require(updated.map{it.copy(minutes=0)}==prior.map{it.copy(minutes=0)})
        require(shifts().none{it.id!=value.id && it.workerId==value.workerId && fi.vladi.tarkastussite.WorkTime.overlaps(it,value)})
        check(updateShift(value)==1)
        if(prior!=updated){
            check(deleteShiftTaskTimesForCorrection(value.id)==prior.size)
            insertShiftTaskTimes(updated)
        }
    }
    @Transaction fun saveCrewShift(value:WorkShift,allocations:List<ShiftTaskTime>){
        fi.vladi.tarkastussite.ShiftTaskAllocationRules.requireValid(value,allocations)
        // Task refs were captured within the shift's project. Do not query their
        // live project here: a task may have moved or been deleted since capture.
        saveShift(value,false)
        insertShiftTaskTimes(allocations.sortedBy{it.ordinal})
    }
    @Transaction fun saveShift(value: WorkShift, existing: Boolean) {
        require(fi.vladi.tarkastussite.WorkTime.minutes(value) != null)
        require(shifts().none { it.id != value.id && it.workerId == value.workerId && fi.vladi.tarkastussite.WorkTime.overlaps(it,value) })
        if(existing){
            if(hasShiftTaskTimes(value.id)){
                val prior=requireNotNull(shiftById(value.id))
                // Changing the interval or ownership would rewrite the meaning of its task allocations.
                require(prior.copy(notes=value.notes,modifiedAt=value.modifiedAt)==value)
            }
            check(updateShift(value)==1)
        } else insertShift(value)
    }
    @Query("SELECT * FROM clients ORDER BY name, id") fun clients(): List<Client>
    @Query("SELECT * FROM projects ORDER BY name, id") fun projects(): List<Project>
    @Query("SELECT * FROM diary ORDER BY date DESC, createdAt DESC") fun diary(): List<DiaryEntry>
    @Query("SELECT id, diaryId, createdAt FROM diary_photos ORDER BY createdAt, id") fun photos(): List<DiaryPhotoInfo>
    @Query("SELECT jpeg FROM diary_photos WHERE id = :id") fun photoBytes(id: String): ByteArray?
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertPhoto(value: DiaryPhoto)
    @Transaction fun addDiaryPhoto(value:DiaryPhoto) {
        require(value.jpeg.isNotEmpty() && value.jpeg.size<=350000)
        require(photos().count{it.diaryId==value.diaryId}<100)
        insertPhoto(value)
    }
    @Query("DELETE FROM diary_photos WHERE id = :id AND diaryId = :diaryId") fun deletePhotoRow(id: String, diaryId: String): Int
    @Transaction fun deletePhoto(id:String,diaryId:String):Int {
        val n=deletePhotoRow(id,diaryId)
        if(n==1)deletePhotoMarkup("diary",id)
        return n
    }
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertClient(value: Client)
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertProject(value: Project)
    @Insert(onConflict = OnConflictStrategy.ABORT) fun insertDiary(value: DiaryEntry)
    @Update fun updateClient(value: Client): Int
    @Update fun updateProject(value: Project): Int
    @Update fun updateDiary(value: DiaryEntry): Int
}
@Database(entities = [Client::class, Project::class, DiaryEntry::class, DiaryPhoto::class, Worker::class, WorkShift::class, SiteTask::class, TaskDependency::class, Estimate::class, EstimateLine::class, ChangeOrder::class, FinancialEntry::class, ReceiptImage::class, SafetyRound::class, SafetyCount::class, SafetyFinding::class, SafetyPhoto::class, Supplier::class, PurchaseItem::class, PurchaseDelivery::class, Handover::class, HandoverDefect::class, Warranty::class, WarrantyEvent::class, WarrantyPhoto::class, TepRoot::class, TepRevision::class, WorkspaceDocument::class, WorkspaceLog::class, HandoverPhoto::class, PhotoMarkup::class, ChecklistTemplate::class, ChecklistRun::class, StockMove::class, SiteDefect::class, SiteDefectPhoto::class, DefectWorker::class, TaskWorker::class, ProjectWorker::class, DiaryWorker::class, ShiftTaskTime::class, ProjectArea::class, SiteTaskArea::class, WorkShiftArea::class], version = 26, exportSchema = true)
abstract class SiteDatabase : RoomDatabase() {
    abstract fun dao(): SiteDao
    companion object {
        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (column in listOf("weather", "workPerformed", "deliveries", "interruptions", "safety", "responsible")) {
                    db.execSQL("ALTER TABLE diary ADD COLUMN ${column} TEXT NOT NULL DEFAULT ''")
                }
                db.execSQL("ALTER TABLE diary ADD COLUMN workerCount INTEGER")
            }
        }
        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS diary_photos (id TEXT NOT NULL PRIMARY KEY, diaryId TEXT NOT NULL, jpeg BLOB NOT NULL, createdAt TEXT NOT NULL, FOREIGN KEY(diaryId) REFERENCES diary(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_diary_photos_diaryId ON diary_photos(diaryId)")
            }
        }
        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS workers (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, employer TEXT NOT NULL, createdAt TEXT NOT NULL, modifiedAt TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS work_shifts (id TEXT NOT NULL PRIMARY KEY, workerId TEXT NOT NULL, projectId TEXT NOT NULL, date TEXT NOT NULL, startMinute INTEGER NOT NULL, endMinute INTEGER NOT NULL, overnight INTEGER NOT NULL, breakMinutes INTEGER NOT NULL, notes TEXT NOT NULL, createdAt TEXT NOT NULL, modifiedAt TEXT NOT NULL, FOREIGN KEY(workerId) REFERENCES workers(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(projectId) REFERENCES projects(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_shifts_workerId ON work_shifts(workerId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_shifts_projectId ON work_shifts(projectId)")
            }
        }
        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS site_tasks (id TEXT NOT NULL PRIMARY KEY, projectId TEXT NOT NULL, workerId TEXT, title TEXT NOT NULL, startDate TEXT NOT NULL, endDate TEXT NOT NULL, status TEXT NOT NULL, notes TEXT NOT NULL, createdAt TEXT NOT NULL, modifiedAt TEXT NOT NULL, FOREIGN KEY(projectId) REFERENCES projects(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(workerId) REFERENCES workers(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_site_tasks_projectId ON site_tasks(projectId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_site_tasks_workerId ON site_tasks(workerId)")
            }
        }
        internal val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for(column in listOf("resources","materials","risks","quality")) db.execSQL("ALTER TABLE site_tasks ADD COLUMN $column TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE site_tasks ADD COLUMN progress INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE site_tasks SET progress = 100 WHERE status = 'done'")
                db.execSQL("ALTER TABLE site_tasks ADD COLUMN actualStart TEXT")
                db.execSQL("ALTER TABLE site_tasks ADD COLUMN actualEnd TEXT")
                db.execSQL("CREATE TABLE IF NOT EXISTS task_dependencies (taskId TEXT NOT NULL, predecessorId TEXT NOT NULL, PRIMARY KEY(taskId, predecessorId), FOREIGN KEY(taskId) REFERENCES site_tasks(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(predecessorId) REFERENCES site_tasks(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_task_dependencies_predecessorId ON task_dependencies(predecessorId)")
            }
        }
        internal val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS estimates (id TEXT NOT NULL PRIMARY KEY, projectId TEXT NOT NULL, title TEXT NOT NULL, currency TEXT NOT NULL, date TEXT NOT NULL, validUntil TEXT, terms TEXT NOT NULL, createdAt TEXT NOT NULL, modifiedAt TEXT NOT NULL, FOREIGN KEY(projectId) REFERENCES projects(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_estimates_projectId ON estimates(projectId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS estimate_lines (id TEXT NOT NULL PRIMARY KEY, estimateId TEXT NOT NULL, description TEXT NOT NULL, category TEXT NOT NULL, quantity TEXT NOT NULL, unit TEXT NOT NULL, costPerUnit TEXT NOT NULL, markupPercent TEXT NOT NULL, vatPercent TEXT NOT NULL, createdAt TEXT NOT NULL, modifiedAt TEXT NOT NULL, FOREIGN KEY(estimateId) REFERENCES estimates(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_estimate_lines_estimateId ON estimate_lines(estimateId)")
            }
        }
        internal val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS change_orders (id TEXT NOT NULL PRIMARY KEY, estimateId TEXT NOT NULL, title TEXT NOT NULL, description TEXT NOT NULL, kind TEXT NOT NULL, date TEXT NOT NULL, net TEXT NOT NULL, vatPercent TEXT NOT NULL, currency TEXT NOT NULL, status TEXT NOT NULL, decisionDate TEXT, decidedBy TEXT NOT NULL, decisionReference TEXT NOT NULL, createdAt TEXT NOT NULL, modifiedAt TEXT NOT NULL, FOREIGN KEY(estimateId) REFERENCES estimates(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_change_orders_estimateId ON change_orders(estimateId)")
            }
        }
        internal val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS financial_entries (id TEXT NOT NULL PRIMARY KEY, projectId TEXT NOT NULL, direction TEXT NOT NULL, category TEXT NOT NULL, date TEXT NOT NULL, description TEXT NOT NULL, counterparty TEXT NOT NULL, reference TEXT NOT NULL, currency TEXT NOT NULL, net TEXT NOT NULL, vat TEXT NOT NULL, createdAt TEXT NOT NULL, modifiedAt TEXT NOT NULL, FOREIGN KEY(projectId) REFERENCES projects(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_financial_entries_projectId ON financial_entries(projectId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS receipt_images (id TEXT NOT NULL PRIMARY KEY, entryId TEXT NOT NULL, jpeg BLOB NOT NULL, createdAt TEXT NOT NULL, FOREIGN KEY(entryId) REFERENCES financial_entries(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_receipt_images_entryId ON receipt_images(entryId)")
            }
        }
        internal val MIGRATION_9_10 = object : Migration(9,10) {
            override fun migrate(db:SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS safety_rounds (id TEXT NOT NULL PRIMARY KEY, projectId TEXT NOT NULL, method TEXT NOT NULL, date TEXT NOT NULL, participants TEXT NOT NULL, scope TEXT NOT NULL, notes TEXT NOT NULL, createdAt TEXT NOT NULL, modifiedAt TEXT NOT NULL, FOREIGN KEY(projectId) REFERENCES projects(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_safety_rounds_projectId ON safety_rounds(projectId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS safety_counts (id TEXT NOT NULL PRIMARY KEY, roundId TEXT NOT NULL, zone TEXT NOT NULL, category TEXT NOT NULL, correct INTEGER NOT NULL, incorrect INTEGER NOT NULL, createdAt TEXT NOT NULL, modifiedAt TEXT NOT NULL, FOREIGN KEY(roundId) REFERENCES safety_rounds(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_safety_counts_roundId_zone_category ON safety_counts(roundId, zone, category)")
                db.execSQL("CREATE TABLE IF NOT EXISTS safety_findings (id TEXT NOT NULL PRIMARY KEY, roundId TEXT NOT NULL, category TEXT NOT NULL, zone TEXT NOT NULL, description TEXT NOT NULL, action TEXT NOT NULL, responsible TEXT NOT NULL, dueDate TEXT, immediateDanger INTEGER NOT NULL, closedDate TEXT, closureNote TEXT NOT NULL, createdAt TEXT NOT NULL, modifiedAt TEXT NOT NULL, FOREIGN KEY(roundId) REFERENCES safety_rounds(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_safety_findings_roundId ON safety_findings(roundId)")
            }
        }
        internal val MIGRATION_10_11 = object : Migration(10,11) {
            override fun migrate(db:SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS safety_photos (id TEXT NOT NULL PRIMARY KEY, findingId TEXT NOT NULL, phase TEXT NOT NULL, jpeg BLOB NOT NULL, createdAt TEXT NOT NULL, FOREIGN KEY(findingId) REFERENCES safety_findings(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_safety_photos_findingId ON safety_photos(findingId)")
            }
        }
        internal val MIGRATION_11_12 = object : Migration(11,12) {
            override fun migrate(db:SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS suppliers (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, contact TEXT NOT NULL, reference TEXT NOT NULL, createdAt TEXT NOT NULL, modifiedAt TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS purchase_items (id TEXT NOT NULL PRIMARY KEY, projectId TEXT NOT NULL, supplierId TEXT NOT NULL, description TEXT NOT NULL, quantity TEXT NOT NULL, unit TEXT NOT NULL, unitCost TEXT NOT NULL, vatPercent TEXT NOT NULL, currency TEXT NOT NULL, date TEXT NOT NULL, expectedDate TEXT, status TEXT NOT NULL, reference TEXT NOT NULL, notes TEXT NOT NULL, createdAt TEXT NOT NULL, modifiedAt TEXT NOT NULL, FOREIGN KEY(projectId) REFERENCES projects(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(supplierId) REFERENCES suppliers(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_items_projectId ON purchase_items(projectId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_items_supplierId ON purchase_items(supplierId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS purchase_deliveries (id TEXT NOT NULL PRIMARY KEY, purchaseId TEXT NOT NULL, date TEXT NOT NULL, accepted TEXT NOT NULL, rejected TEXT NOT NULL, reference TEXT NOT NULL, receivedBy TEXT NOT NULL, notes TEXT NOT NULL, createdAt TEXT NOT NULL, FOREIGN KEY(purchaseId) REFERENCES purchase_items(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_deliveries_purchaseId ON purchase_deliveries(purchaseId)")
            }
        }
        internal val MIGRATION_12_13 = object : Migration(12,13) {
            override fun migrate(db:SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS handovers (id TEXT NOT NULL PRIMARY KEY, projectId TEXT NOT NULL, title TEXT NOT NULL, date TEXT NOT NULL, participants TEXT NOT NULL, scope TEXT NOT NULL, notes TEXT NOT NULL, decision TEXT NOT NULL, decisionDate TEXT, decidedBy TEXT NOT NULL, decisionReference TEXT NOT NULL, createdAt TEXT NOT NULL, modifiedAt TEXT NOT NULL, FOREIGN KEY(projectId) REFERENCES projects(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_handovers_projectId ON handovers(projectId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS handover_defects (id TEXT NOT NULL PRIMARY KEY, handoverId TEXT NOT NULL, location TEXT NOT NULL, description TEXT NOT NULL, action TEXT NOT NULL, responsible TEXT NOT NULL, dueDate TEXT, closedDate TEXT, verifiedBy TEXT NOT NULL, closureNote TEXT NOT NULL, createdAt TEXT NOT NULL, modifiedAt TEXT NOT NULL, FOREIGN KEY(handoverId) REFERENCES handovers(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_handover_defects_handoverId ON handover_defects(handoverId)")
            }
        }
        internal val MIGRATION_13_14 = object : Migration(13,14) {
            override fun migrate(db:SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS warranties (id TEXT NOT NULL PRIMARY KEY, projectId TEXT NOT NULL, title TEXT NOT NULL, scope TEXT NOT NULL, provider TEXT NOT NULL, reference TEXT NOT NULL, startDate TEXT NOT NULL, endDate TEXT NOT NULL, notes TEXT NOT NULL, createdAt TEXT NOT NULL, modifiedAt TEXT NOT NULL, FOREIGN KEY(projectId) REFERENCES projects(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_warranties_projectId ON warranties(projectId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS warranty_events (id TEXT NOT NULL PRIMARY KEY, warrantyId TEXT NOT NULL, kind TEXT NOT NULL, date TEXT NOT NULL, location TEXT NOT NULL, description TEXT NOT NULL, responsible TEXT NOT NULL, action TEXT NOT NULL, dueDate TEXT, closedDate TEXT, verifiedBy TEXT NOT NULL, closureNote TEXT NOT NULL, createdAt TEXT NOT NULL, modifiedAt TEXT NOT NULL, FOREIGN KEY(warrantyId) REFERENCES warranties(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_warranty_events_warrantyId ON warranty_events(warrantyId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS warranty_photos (id TEXT NOT NULL PRIMARY KEY, eventId TEXT NOT NULL, phase TEXT NOT NULL, jpeg BLOB NOT NULL, createdAt TEXT NOT NULL, FOREIGN KEY(eventId) REFERENCES warranty_events(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_warranty_photos_eventId ON warranty_photos(eventId)")
            }
        }
        internal val MIGRATION_14_15 = object : Migration(14,15) {
            override fun migrate(db:SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS tep_roots (entityId TEXT NOT NULL PRIMARY KEY, entityType TEXT NOT NULL, workspaceId TEXT NOT NULL, revisionId TEXT NOT NULL, sha256 TEXT NOT NULL, raw BLOB NOT NULL, projectionHash TEXT NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_tep_roots_revisionId ON tep_roots(revisionId)")
            }
        }
        internal val MIGRATION_15_16 = object : Migration(15,16) {
            override fun migrate(db:SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS tep_revisions (revisionId TEXT NOT NULL PRIMARY KEY, entityId TEXT NOT NULL, workspaceId TEXT NOT NULL, sha256 TEXT NOT NULL, raw BLOB NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_tep_revisions_entityId ON tep_revisions(entityId)")
                db.execSQL("INSERT INTO tep_revisions (revisionId,entityId,workspaceId,sha256,raw) SELECT revisionId,entityId,workspaceId,sha256,raw FROM tep_roots")
            }
        }
        internal val MIGRATION_16_17=object:Migration(16,17) {
            override fun migrate(db:SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS workspace_documents (id TEXT NOT NULL PRIMARY KEY, workspaceId TEXT NOT NULL, projectId TEXT NOT NULL, kind TEXT NOT NULL, sourceApp TEXT NOT NULL, title TEXT NOT NULL, bytes INTEGER NOT NULL, sha256 TEXT NOT NULL, createdAt TEXT NOT NULL, descriptorHash TEXT NOT NULL, importedAt TEXT NOT NULL, FOREIGN KEY(projectId) REFERENCES projects(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_workspace_documents_projectId ON workspace_documents(projectId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS workspace_log (id TEXT NOT NULL PRIMARY KEY, operation TEXT NOT NULL, success INTEGER NOT NULL, reference TEXT NOT NULL, createdAt TEXT NOT NULL)")
            }
        }
        internal val MIGRATION_17_18=object:Migration(17,18) {
            override fun migrate(db:SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS handover_photos (id TEXT NOT NULL PRIMARY KEY, defectId TEXT NOT NULL, phase TEXT NOT NULL, jpeg BLOB NOT NULL, createdAt TEXT NOT NULL, FOREIGN KEY(defectId) REFERENCES handover_defects(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_handover_photos_defectId ON handover_photos(defectId)")
            }
        }
        internal val MIGRATION_18_19=object:Migration(18,19) {
            override fun migrate(db:SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS photo_markup (kind TEXT NOT NULL, photoId TEXT NOT NULL, marks TEXT NOT NULL, modifiedAt TEXT NOT NULL, PRIMARY KEY(kind,photoId))")
            }
        }
        internal val MIGRATION_19_20=object:Migration(19,20){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS checklist_templates (id TEXT NOT NULL PRIMARY KEY,title TEXT NOT NULL,items TEXT NOT NULL,createdAt TEXT NOT NULL,modifiedAt TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS checklist_runs (id TEXT NOT NULL PRIMARY KEY,projectId TEXT NOT NULL,title TEXT NOT NULL,date TEXT NOT NULL,items TEXT NOT NULL,checks TEXT NOT NULL,notes TEXT NOT NULL,createdAt TEXT NOT NULL,modifiedAt TEXT NOT NULL,FOREIGN KEY(projectId) REFERENCES projects(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_checklist_runs_projectId ON checklist_runs(projectId)")
            }
        }
        internal val MIGRATION_20_21=object:Migration(20,21){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS stock_moves (id TEXT NOT NULL PRIMARY KEY,projectId TEXT NOT NULL,material TEXT NOT NULL,unit TEXT NOT NULL,direction TEXT NOT NULL,quantity TEXT NOT NULL,date TEXT NOT NULL,notes TEXT NOT NULL,createdAt TEXT NOT NULL,FOREIGN KEY(projectId) REFERENCES projects(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_stock_moves_projectId ON stock_moves(projectId)")
            }
        }
        internal val MIGRATION_21_22=object:Migration(21,22){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS site_defects (id TEXT NOT NULL PRIMARY KEY,projectId TEXT NOT NULL,workerId TEXT,kind TEXT NOT NULL,date TEXT NOT NULL,location TEXT NOT NULL,description TEXT NOT NULL,action TEXT NOT NULL,dueDate TEXT,closedDate TEXT,createdAt TEXT NOT NULL,modifiedAt TEXT NOT NULL,FOREIGN KEY(projectId) REFERENCES projects(id) ON UPDATE NO ACTION ON DELETE RESTRICT,FOREIGN KEY(workerId) REFERENCES workers(id) ON UPDATE NO ACTION ON DELETE SET NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_site_defects_projectId ON site_defects(projectId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_site_defects_workerId ON site_defects(workerId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS site_defect_photos (id TEXT NOT NULL PRIMARY KEY,defectId TEXT NOT NULL,jpeg BLOB NOT NULL,createdAt TEXT NOT NULL,FOREIGN KEY(defectId) REFERENCES site_defects(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_site_defect_photos_defectId ON site_defect_photos(defectId)")
            }
        }
        // Old primary assignments remain readable through workerId; these tables
        // store additional assignees and project membership without changing old columns.
        internal val MIGRATION_22_23=object:Migration(22,23){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS `site_defect_workers` (`defectId` TEXT NOT NULL, `workerId` TEXT NOT NULL, PRIMARY KEY(`defectId`, `workerId`), FOREIGN KEY(`defectId`) REFERENCES `site_defects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`workerId`) REFERENCES `workers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_site_defect_workers_workerId` ON `site_defect_workers` (`workerId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `site_task_workers` (`taskId` TEXT NOT NULL, `workerId` TEXT NOT NULL, PRIMARY KEY(`taskId`, `workerId`), FOREIGN KEY(`taskId`) REFERENCES `site_tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`workerId`) REFERENCES `workers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_site_task_workers_workerId` ON `site_task_workers` (`workerId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `project_workers` (`projectId` TEXT NOT NULL, `workerId` TEXT NOT NULL, PRIMARY KEY(`projectId`, `workerId`), FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`workerId`) REFERENCES `workers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_project_workers_workerId` ON `project_workers` (`workerId`)")
            }
        }
        internal val MIGRATION_23_24=object:Migration(23,24){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS `diary_workers` (`diaryId` TEXT NOT NULL, `workerId` TEXT NOT NULL, PRIMARY KEY(`diaryId`, `workerId`), FOREIGN KEY(`diaryId`) REFERENCES `diary`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`workerId`) REFERENCES `workers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_diary_workers_workerId` ON `diary_workers` (`workerId`)")
            }
        }
        internal val MIGRATION_24_25=object:Migration(24,25){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS `shift_task_time` (`shiftId` TEXT NOT NULL, `ordinal` INTEGER NOT NULL, `taskId` TEXT, `taskTitle` TEXT NOT NULL, `minutes` INTEGER NOT NULL, PRIMARY KEY(`shiftId`, `ordinal`), FOREIGN KEY(`shiftId`) REFERENCES `work_shifts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
            }
        }
        internal val MIGRATION_25_26=object:Migration(25,26){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS `project_areas` (`id` TEXT NOT NULL, `projectId` TEXT NOT NULL, `name` TEXT NOT NULL, `dueDate` TEXT, PRIMARY KEY(`id`), FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_project_areas_projectId` ON `project_areas` (`projectId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `site_task_areas` (`taskId` TEXT NOT NULL, `areaId` TEXT NOT NULL, PRIMARY KEY(`taskId`), FOREIGN KEY(`taskId`) REFERENCES `site_tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`areaId`) REFERENCES `project_areas`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_site_task_areas_areaId` ON `site_task_areas` (`areaId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `work_shift_areas` (`shiftId` TEXT NOT NULL, `areaId` TEXT NOT NULL, PRIMARY KEY(`shiftId`), FOREIGN KEY(`shiftId`) REFERENCES `work_shifts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`areaId`) REFERENCES `project_areas`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_work_shift_areas_areaId` ON `work_shift_areas` (`areaId`)")
            }
        }
        internal val ALL_MIGRATIONS: Array<Migration> get()=arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26)
        @Volatile private var instance: SiteDatabase? = null
        fun get(context: Context): SiteDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, SiteDatabase::class.java, "site.db").addMigrations(*ALL_MIGRATIONS).build().also { instance = it }
        }
    }
}
