package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.ShiftTaskTime
import fi.vladi.tarkastussite.data.WorkShift
import org.junit.Assert.*
import org.junit.Test

class CrewShiftCorrectionTest {
    private val shift=WorkShift(workerId="worker",projectId="site",date="2026-12-10",startMinute=420,
        endMinute=660,overnight=false,breakMinutes=15)
    private val first=ShiftTaskTime(shift.id,0,"waterproofing","Waterproofing",120)
    private val second=ShiftTaskTime(shift.id,1,"tiles","Tiles",90)

    @Test fun oneTaskAutomaticallyFollowsCorrectedNetDuration(){
        assertEquals(listOf(first.copy(minutes=225)),ShiftTaskAllocationRules.corrected(shift,listOf(first),emptyList()))
    }

    @Test fun multipleTasksKeepTheirIdentityAndRequireAnExactExplicitSplit(){
        val rows=listOf(first,second)
        assertNull(ShiftTaskAllocationRules.corrected(shift,rows,listOf(120,90)))
        assertNull(ShiftTaskAllocationRules.corrected(shift,rows,listOf(120,null)))
        assertEquals(listOf(first,second.copy(minutes=105)),ShiftTaskAllocationRules.corrected(shift,rows,listOf(120,105)))
    }

    @Test fun taskDurationUsesHoursAndMinutesIncludingAFullDay(){
        assertEquals(75,WorkTime.parseDuration("1:15"))
        assertEquals(1440,WorkTime.parseDuration("24:00"))
        for(bad in listOf("0:00","24:01","2:60","15","-1:00"))assertNull(WorkTime.parseDuration(bad))
    }
}
