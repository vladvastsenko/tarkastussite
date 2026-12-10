package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.zip.ZipInputStream
import org.junit.Assert.*
import org.junit.Test

class ProjectAreasTest {
    private val today=LocalDate.parse("2026-12-10")
    private val project=Project(clientId="client",name="House 12")
    private val person=Worker(name="Worker")
    private val area=ProjectArea(projectId=project.id,name="Entrance A",dueDate="2026-12-11")
    private val work=SiteTask(projectId=project.id,title="Tile work",startDate="2026-12-06",endDate="2026-12-08")
    private val shift=WorkShift(workerId=person.id,projectId=project.id,date=today.toString(),
        startMinute=420,endMinute=600,overnight=false,breakMinutes=30)

    @Test fun areaSeparatesTasksAndNetHoursFromWholeProjectWithoutDoubleCounting() {
        val done=work.copy(id="done",status="done",progress=100)
        val other=shift.copy(id="whole-project")
        val own=mapOf(work.id to area.id,done.id to area.id)
        val stats=ProjectAreas.stats(area,listOf(work,done,work.copy(id="outside")),listOf(shift,shift,other),own,
            mapOf(shift.id to area.id),today)
        assertEquals(2,stats.total);assertEquals(1,stats.done);assertEquals(1,stats.remaining)
        assertEquals(1,stats.overdue);assertEquals(150L,stats.minutes)
        assertTrue(ProjectAreaLabels.complete())
        assertFalse(ProjectAreas.valid(area.copy(dueDate="2026-02-31")))
        assertFalse(ProjectAreas.valid(area.copy(name="  ")))
    }

    @Test fun calendarUsesOneStableDeadlineAndClearsItWhenAllTasksAreDone() {
        fun links(task:SiteTask)=CalendarLinks.collect(listOf(task),emptyList(),emptyList(),emptyList(),emptyList(),
            emptyList(),emptyList(),emptyList(),emptyList(),listOf(area),mapOf(task.id to area.id))
        val deadline=links(work).single{it.kind==CalendarLinks.Kind.AREA_DUE}
        assertEquals(area.id,deadline.sourceId)
        assertEquals("2026-12-11",deadline.date.toString())
        assertTrue(LinkedReminder.validKey(deadline.key))
        assertTrue(links(work.copy(status="done")).none{it.kind==CalendarLinks.Kind.AREA_DUE})
    }

    @Test fun crewTimerKeepsAreaAcrossRestartAndExcelSeparatesWorkFromNotes() {
        val ms=Instant.parse("2026-12-10T07:00:00Z").toEpochMilli()
        val crew=CrewTimer().start(listOf(person.id),project.id,CrewTask(work.id,work.title),ShiftTimer.Clock(ms,0,1),ZoneOffset.UTC,area.id)
        assertEquals(area.id,CrewTimerCodec.decode(CrewTimerCodec.encode(crew)).members.single().timer.areaId)
        assertNull(CrewTimerCodec.decode(CrewTimerCodec.encode(crew).replace(",\"area\":\"${area.id}\"","")).members.single().timer.areaId)
        val report=TimeReport.create(listOf(shift.copy(notes="Separate note: 91 h")),listOf(person),listOf(project),"en",null,null,
            listOf(ShiftTaskTime(shift.id,0,work.id,work.title,150)),mapOf(shift.id to area))
        val row=report.rows.single()
        assertEquals(project.name,row.project);assertEquals(area.name,row.area);assertEquals("Tile work · 2:30",row.work)
        assertEquals(150L,report.totalMinutes)
        val bytes=ByteArrayOutputStream().also{TimeXlsx.write(it,report)}.toByteArray()
        ZipInputStream(ByteArrayInputStream(bytes)).use{zip->
            while(true){
                val entry=zip.nextEntry ?: error("No sheet")
                if(entry.name=="xl/worksheets/sheet1.xml"){
                    val s=zip.readBytes().toString(Charsets.UTF_8)
                    assertTrue(s.contains("r=\"E4\"") && s.contains("Entrance A"))
                    assertTrue(s.contains("r=\"F4\"") && s.contains("Tile work · 2:30"))
                    assertTrue(s.contains("r=\"J5\" s=\"1\"") && s.contains("Separate note: 91 h"))
                    assertTrue(s.contains("orientation=\"landscape\""))
                    break
                }
            }
        }
    }
}
