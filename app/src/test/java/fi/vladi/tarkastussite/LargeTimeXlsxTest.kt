package fi.vladi.tarkastussite
import java.io.ByteArrayOutputStream
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import org.junit.Assert.*
import org.junit.Test

class LargeTimeXlsxTest {
    @Test fun writesEveryRowInLargeReport(){
        val row=TimeReport.Row("2026-12-05","Worker","Company","Site","07:00","15:00",30,450,"Notes & <test>")
        val report=TimeReport("Hours","December",List(11){"Header"},List(10000){row},"Total")
        val out=ByteArrayOutputStream()
        TimeXlsx.write(out,report)
        var rows=0
        var found=false
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use{zip->
            while(true){
                val e=zip.nextEntry ?: break
                if(e.name=="xl/worksheets/sheet1.xml"){
                    found=true
                    val input=object:java.io.FilterInputStream(zip){override fun close(){}}
                    SAXParserFactory.newInstance().apply{isNamespaceAware=true}.newSAXParser().parse(input,object:DefaultHandler(){
                        override fun startElement(uri:String?,localName:String?,qName:String?,attributes:Attributes?){
                            if(localName=="row")rows++
                        }
                    })
                }
                zip.closeEntry()
            }
        }
        assertTrue(found);assertEquals(10004,rows)
        assertEquals(4500000L,report.totalMinutes)
    }
}
