package fi.vladi.tarkastussite
import fi.vladi.tarkastussite.data.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class DashboardSummaryTest {
    @Test fun onlySelectedProjectAndOpenItems(){
        val p=Project(id="p",clientId="c",name="A");val q=p.copy(id="q",name="B")
        val task=SiteTask(projectId="p",title="Task",startDate="2026-12-01",endDate="2026-12-02")
        val round=SafetyRound(projectId="p",method="TR2010",date="2026-12-01",participants="A",scope="A")
        val finding=SafetyFinding(roundId=round.id,category="work",zone="A",description="Test",action="Fix",responsible="A",dueDate=null,immediateDanger=false)
        val s=SiteSnapshot(emptyList(),listOf(p,q),emptyList(),emptyList(),emptyList(),emptyList(),listOf(task,task.copy(id="q-task",projectId="q")),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),listOf(round),emptyList(),listOf(finding,finding.copy(id="closed",closedDate="2026-12-03")),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList())
        val today=LocalDate.parse("2026-12-05")
        assertEquals(DashboardSummary(1,1,1,0,0,0),DashboardSummary.calculate(s,"p",today))
        assertEquals(DashboardSummary(2,2,1,0,0,0),DashboardSummary.calculate(s,null,today))
        assertEquals(DashboardSummary(0,0,0,0,0,0),DashboardSummary.calculate(s,"unknown",today))
    }
}
