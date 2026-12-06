package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class DashboardDetailsTest{
    @Test fun metricsAreScopedAndCountOnlyRegisteredWork(){
        val d="2026-12-06";val today=LocalDate.parse(d)
        val p=Project(id="p",clientId="c",name="A");val q=p.copy(id="q",name="B")
        val shift=WorkShift(workerId="w",projectId="p",date=d,startMinute=480,endMinute=720,overnight=false,breakMinutes=15)
        val task=SiteTask(projectId="p",title="Work",startDate=d,endDate="2026-12-09")
        val s=SiteSnapshot(emptyList(),listOf(p,q),listOf(DiaryEntry(projectId="p",date=d,notes="")),emptyList(),emptyList(),
            listOf(shift,shift.copy(id="second",startMinute=780,endMinute=900,breakMinutes=0),
                shift.copy(id="q",projectId="q"),shift.copy(id="monday",date="2026-11-30"),
                shift.copy(id="previous",date="2026-11-29"),shift.copy(id="future",date="2026-12-07")),
            listOf(task,task.copy(id="done",status="done",progress=100),task.copy(id="q-task",projectId="q",status="blocked")),
            emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),
            emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList())
        val result=DashboardDetails.calculate(s,"p",today)
        assertEquals(1,result.workersToday);assertEquals(345L,result.minutesToday);assertEquals(570L,result.minutesWeek)
        assertEquals(1,result.diaryToday);assertEquals(2,result.taskTotal);assertEquals(1,result.tasksDone)
        assertEquals(1,result.upcoming.size);assertEquals(task.id,result.upcoming.single().sourceId)
        assertEquals(0,DashboardDetails.calculate(s,"unknown",today).taskTotal)
        assertEquals(1,DashboardDetails.calculate(s,null,today).tasksBlocked)
        assertTrue(DashboardLabels.complete())
    }
}
