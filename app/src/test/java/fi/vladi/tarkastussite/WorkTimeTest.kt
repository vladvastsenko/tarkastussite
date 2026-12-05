package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.WorkShift
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class WorkTimeTest {
    private fun shift(date:String="2026-12-05",start:Int=420,end:Int=930,overnight:Boolean=false,pause:Int=30)=
        WorkShift(workerId="worker",projectId="project",date=date,startMinute=start,endMinute=end,overnight=overnight,breakMinutes=pause)
    @Test fun dayShift() {
        assertEquals(480,WorkTime.minutes(shift()))
        assertEquals("8:00",WorkTime.formatDuration(480))
        assertEquals(420,WorkTime.parseTime("07:00"))
        assertNull(WorkTime.parseTime("24:00"))
    }
    @Test fun overnightAndOverlap() {
        val night=shift(start=1320,end=360,overnight=true,pause=30)
        assertEquals(450,WorkTime.minutes(night))
        assertTrue(WorkTime.overlaps(night,shift(date="2026-12-06",start=300,end=400,pause=0)))
        assertFalse(WorkTime.overlaps(night,shift(date="2026-12-06",start=360,end=420,pause=0)))
    }
    @Test fun rejectsInvalid() {
        assertNull(WorkTime.minutes(shift(end=420)))
        assertNull(WorkTime.minutes(shift(start=1320,end=360)))
        assertNull(WorkTime.minutes(shift(pause=510)))
        assertNull(WorkTime.minutes(shift(date="2026-02-29")))
        assertNull(WorkTime.minutes(shift(pause=-1)))
    }
    @Test fun selectedDateAndTotal() {
        val list=listOf(shift(),shift(date="2026-12-06"))
        assertEquals(480L,WorkTime.total(WorkTime.selected(list,"project","worker",LocalDate.parse("2026-12-05"),LocalDate.parse("2026-12-05"))))
        assertEquals(960L,WorkTime.total(list))
        assertTrue(WorkTime.selected(list,"other",null,null,null).isEmpty())
    }
}
