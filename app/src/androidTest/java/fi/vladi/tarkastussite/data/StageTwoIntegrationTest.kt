package fi.vladi.tarkastussite.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.io.File

@RunWith(AndroidJUnit4::class)
class StageTwoIntegrationTest{
    @Test fun oneSourceFeedsStockDiaryDashboardAndBackup(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val target=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val dir=kotlin.io.path.createTempDirectory(context.cacheDir.toPath(),"stage-two-").toFile()
        try{
            val dao=source.dao()
            val day=LocalDate.of(2026,12,6);val date=day.toString()
            val client=Client(name="Client");val p=Project(clientId=client.id,name="Project")
            val worker=Worker(name="Worker");val supplier=Supplier(name="Supplier")
            dao.insertClient(client);dao.insertProject(p);dao.insertWorker(worker);dao.saveSupplier(supplier,false)
            val diary=DiaryEntry(projectId=p.id,date=date,notes="Manual")
            dao.insertDiary(diary)
            dao.saveShift(WorkShift(workerId=worker.id,projectId=p.id,date=date,startMinute=480,endMinute=960,
                overnight=false,breakMinutes=30),false)
            val order=PurchaseItem(projectId=p.id,supplierId=supplier.id,description="Tile",quantity="12",unit="m2",
                unitCost="5",vatPercent="0",currency="EUR",date=date,expectedDate=date)
            dao.savePurchase(order,false);dao.savePurchase(order.copy(status="ordered"),true)
            val delivery=PurchaseDelivery(purchaseId=order.id,date=date,accepted="10",rejected="2",
                reference="Delivery",receivedBy="Worker",notes="Damaged")
            dao.receivePurchase(delivery)
            val out=StockMove(projectId=p.id,material="Tile",unit="m2",direction="out",quantity="4",date=date)
            dao.saveStockMove(out)
            val template=ChecklistTemplate(title="Quality",items="Floor\nDoor")
            dao.saveChecklistTemplate(template,false)
            val run=ChecklistRules.create(template,p.id,day).copy(checks="10")
            dao.saveChecklistRun(run,false)
            fun verify(d:SiteDao){
                val s=SiteSnapshot.read(d)
                assertEquals(1,s.purchaseDeliveries.size);assertEquals(1,s.stockMoves.size)
                assertEquals("6",StockRules.display(StockRules.balances(s.purchases,s.purchaseDeliveries,s.stockMoves).single().quantity))
                assertTrue(s.financialEntries.isEmpty())
                val detail=DashboardDetails.calculate(s,p.id,day)
                assertEquals(450L,detail.minutesToday);assertEquals(1,detail.deliveriesToday);assertEquals(1,detail.openChecklists)
                val links=DiaryLinks.day(p.id,day,s.shifts,s.tasks,s.purchases,s.purchaseDeliveries,s.safetyRounds,s.safetyFindings,
                    s.checklistRuns,s.stockMoves)
                assertEquals(450L,links.minutes);assertEquals(1,links.deliveries.size)
                assertEquals(listOf(run),links.checklists);assertEquals(listOf(out),links.stock)
                val sections=DiaryLinkReport.sections(links,s.workers,s.suppliers,"en",DiaryLinkReport.Group.entries.toSet())
                assertEquals(1,sections.count{it.group==DiaryLinkReport.Group.DELIVERIES})
                assertEquals(1,sections.count{it.group==DiaryLinkReport.Group.STOCK})
                assertEquals(1,sections.count{it.group==DiaryLinkReport.Group.CHECKLISTS})
                assertEquals(diary,s.diary.single())
            }
            verify(dao)
            val archive=File(dir,"backup.zip")
            SiteBackup.write(archive,source,dir,SiteBackup.Settings("fi","en",true,null))
            archive.inputStream().use{SiteBackup.restore(it,target,dir,dir)}
            verify(target.dao())
        }finally{source.close();target.close();dir.deleteRecursively()}
    }
}
