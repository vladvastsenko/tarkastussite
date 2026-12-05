package fi.vladi.tarkastussite
import fi.vladi.tarkastussite.data.*

internal data class SiteSnapshot(
    val clients:List<Client>,
    val projects:List<Project>,
    val diary:List<DiaryEntry>,
    val photos:List<DiaryPhotoInfo>,
    val workers:List<Worker>,
    val shifts:List<WorkShift>,
    val tasks:List<SiteTask>,
    val taskDependencies:List<TaskDependency>,
    val estimates:List<Estimate>,
    val estimateLines:List<EstimateLine>,
    val changes:List<ChangeOrder>,
    val financialEntries:List<FinancialEntry>,
    val receipts:List<ReceiptInfo>,
    val safetyRounds:List<SafetyRound>,
    val safetyCounts:List<SafetyCount>,
    val safetyFindings:List<SafetyFinding>,
    val safetyPhotos:List<SafetyPhotoInfo>,
    val suppliers:List<Supplier>,
    val purchases:List<PurchaseItem>,
    val purchaseDeliveries:List<PurchaseDelivery>,
    val handovers:List<Handover>,
    val handoverDefects:List<HandoverDefect>,
    val warranties:List<Warranty>,
    val warrantyEvents:List<WarrantyEvent>,
    val warrantyPhotos:List<WarrantyPhotoInfo>,
    val handoverPhotos:List<HandoverPhotoInfo> = emptyList()
) {
    companion object {
        fun read(dao:SiteDao)=SiteSnapshot(
            clients=dao.clients(),
            projects=dao.projects(),
            diary=dao.diary(),
            photos=dao.photos(),
            workers=dao.workers(),
            shifts=dao.shifts(),
            tasks=dao.tasks(),
            taskDependencies=dao.dependencies(),
            estimates=dao.estimates(),
            estimateLines=dao.estimateLines(),
            changes=dao.changes(),
            financialEntries=dao.financialEntries(),
            receipts=dao.receipts(),
            safetyRounds=dao.safetyRounds(),
            safetyCounts=dao.safetyCounts(),
            safetyFindings=dao.safetyFindings(),
            safetyPhotos=dao.safetyPhotos(),
            suppliers=dao.suppliers(),
            purchases=dao.purchases(),
            purchaseDeliveries=dao.deliveries(),
            handovers=dao.handovers(),
            handoverDefects=dao.handoverDefects(),
            warranties=dao.warranties(),
            warrantyEvents=dao.warrantyEvents(),
            warrantyPhotos=dao.warrantyPhotos(),
            handoverPhotos=dao.handoverPhotos()
        )
    }
}
