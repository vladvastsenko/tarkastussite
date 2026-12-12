package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test

class TimeReportTest {
    @Test fun dailyAndPeriodTaskWorkerAndProjectTotalsDoNotDoubleCountWorkerHours(){
        val a=Worker(name="Anna")
        val b=Worker(name="Ben")
        val p=Project(clientId="client",name="Site")
        val q=Project(clientId="client",name="Other")
        val s=WorkShift(workerId=a.id,projectId=p.id,date="2026-12-05",startMinute=420,endMinute=600,overnight=false,breakMinutes=30)
        val t=s.copy(id="b",workerId=b.id)
        val u=s.copy(id="u",date="2026-12-06")
        val v=s.copy(id="v",projectId=q.id)
        val report=TimeReport.create(listOf(s,t,u,v),listOf(a,b),listOf(p,q),"en",null,null,listOf(
            ShiftTaskTime(s.id,0,"demolition","Demolition",50),
            ShiftTaskTime(s.id,1,"tile","Tile work",60),
            ShiftTaskTime(s.id,2,"demolition","Demolition",40),
            ShiftTaskTime(t.id,0,"tile","Tile work",150),
            ShiftTaskTime(u.id,0,"demolition","Demolition",150)
        ))
        assertEquals(600L,report.totalMinutes)
        fun subtotal(day:String?,project:String,label:String)=report.summaries.single{
            it.date==day && it.label.contains(" · $project · ") && it.label.endsWith(" · $label")
        }.minutes
        assertEquals(300L,subtotal("2026-12-05","Site","Total"))
        assertEquals(210L,subtotal("2026-12-05","Site","Tile work"))
        assertEquals(90L,subtotal("2026-12-05","Site","Demolition"))
        assertEquals(150L,subtotal("2026-12-06","Site","Demolition"))
        assertEquals(240L,subtotal(null,"Site","Demolition"))
        assertEquals(450L,subtotal(null,"Site","Total"))
        assertEquals(300L,subtotal(null,"Site","Anna"))
        assertEquals(150L,subtotal(null,"Other","Unassigned"))
        val x=ByteArrayOutputStream()
        TimeXlsx.write(x,report)
        ZipInputStream(ByteArrayInputStream(x.toByteArray())).use { z->
            while(true){
                val e=z.nextEntry ?: error("No worksheet")
                if(e.name=="xl/worksheets/sheet1.xml"){
                    val sheet=z.readBytes().toString(Charsets.UTF_8)
                    assertTrue(sheet.contains("2026-12-05 · Site · Task planning · Tile work"))
                    assertTrue(sheet.contains("All dates · Site · Task planning · Demolition"))
                    break
                }
            }
        }
    }

    @Test fun workbookHasNumericDurationAndEscapedText() {
        val w=Worker(name="=1+1 & <test>",employer="Oy")
        val p=Project(clientId="client",name="Site")
        val s=WorkShift(workerId=w.id,projectId=p.id,date="2026-12-05",startMinute=420,endMinute=930,overnight=false,breakMinutes=30,notes="x\u0001")
        val report=TimeReport.create(listOf(s,s.copy(id="other",date="2026-12-06")),listOf(w),listOf(p),"fi",null,null)
        assertEquals(960L,report.totalMinutes)
        val bytes=ByteArrayOutputStream()
        TimeXlsx.write(bytes,report)
        val parts=mutableMapOf<String,String>()
        ZipInputStream(ByteArrayInputStream(bytes.toByteArray())).use { z ->
            while(true) { val e=z.nextEntry ?: break; parts[e.name]=z.readBytes().toString(Charsets.UTF_8) }
        }
        assertEquals(6,parts.size)
        val factory=DocumentBuilderFactory.newInstance().apply { isNamespaceAware=true }
        parts.values.forEach { factory.newDocumentBuilder().parse(ByteArrayInputStream(it.toByteArray())) }
        val sheet=parts.getValue("xl/worksheets/sheet1.xml")
        assertTrue(sheet.contains("=1+1 &amp; &lt;test&gt;"))
        assertTrue(sheet.contains("x�"))
        assertFalse(sheet.contains("<f>"))
        assertTrue(sheet.contains("r=\"J6\" s=\"1\""))
        assertTrue(parts.getValue("xl/styles.xml").contains("[h]:mm"))
    }
}
