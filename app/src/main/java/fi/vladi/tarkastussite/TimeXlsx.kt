package fi.vladi.tarkastussite

import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Minimal OOXML workbook; untrusted text is always inline text, never formula. */
internal object TimeXlsx {
    private const val NS="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val REL="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val PKG="http://schemas.openxmlformats.org/package/2006/relationships"
    private fun xml(value:String):String=buildString {
        // Preserve valid Unicode code points; replace illegal XML controls and lone surrogates.
        var i=0
        while(i<value.length) {
            val c=value.codePointAt(i); i+=Character.charCount(c)
            when(c) {
                38 -> append("&amp;"); 60 -> append("&lt;"); 62 -> append("&gt;")
                34 -> append("&quot;"); 39 -> append("&apos;")
                else -> if(c==9 || c==10 || c==13 || c in 32..0xD7FF || c in 0xE000..0xFFFD || c in 0x10000..0x10FFFF) appendCodePoint(c) else append('�')
            }
        }
    }
    private fun string(cell:String,value:String,style:Int=0)= "<c r=\"$cell\" s=\"$style\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${xml(value)}</t></is></c>"
    private fun number(cell:String,value:Number,style:Int=0)="<c r=\"$cell\" s=\"$style\"><v>$value</v></c>"
    fun write(file:File,report:TimeReport) { file.outputStream().use { output -> write(output,report) } }
    fun write(output:OutputStream,report:TimeReport) {
        require(report.rows.size.toLong()+report.summaries.size<=1_048_572L)
        ZipOutputStream(output).use { zip ->
            fun entry(path:String,body:String) { zip.putNextEntry(ZipEntry(path)); zip.write(("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"+body).toByteArray(Charsets.UTF_8)); zip.closeEntry() }
            entry("[Content_Types].xml","""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>""")
            entry("_rels/.rels","""<Relationships xmlns="$PKG"><Relationship Id="rId1" Type="$REL/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            entry("xl/workbook.xml","""<workbook xmlns="$NS" xmlns:r="$REL"><sheets><sheet name="Tarkastus Site" sheetId="1" r:id="rId1"/></sheets></workbook>""")
            entry("xl/_rels/workbook.xml.rels","""<Relationships xmlns="$PKG"><Relationship Id="rId1" Type="$REL/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="$REL/styles" Target="styles.xml"/></Relationships>""")
            entry("xl/styles.xml","""<styleSheet xmlns="$NS"><numFmts count="1"><numFmt numFmtId="164" formatCode="[h]:mm"/></numFmts><fonts count="1"><font><sz val="11"/><name val="Calibri"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="3"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment wrapText="1" vertical="top"/></xf></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>""")
            // Stream the worksheet row by row instead of retaining its entire XML in memory.
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            val sheet=java.io.BufferedWriter(java.io.OutputStreamWriter(zip,Charsets.UTF_8),16384)
            with(sheet) {
                append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
                append("""<worksheet xmlns="$NS"><sheetPr><pageSetUpPr fitToPage="1"/></sheetPr><sheetViews><sheetView workbookViewId="0"><pane ySplit="3" topLeftCell="A4" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><cols><col min="1" max="1" width="15" customWidth="1"/><col min="2" max="4" width="30" customWidth="1"/><col min="5" max="5" width="23" customWidth="1"/><col min="6" max="6" width="38" customWidth="1"/><col min="7" max="10" width="16" customWidth="1"/><col min="11" max="11" width="38" customWidth="1"/></cols><sheetData>""")
                append("<row r=\"1\">${string("A1",report.title)}</row><row r=\"2\">${string("A2",report.period)}</row><row r=\"3\">")
                report.headings.forEachIndexed { index,h -> append(string("${'A'+index}3",h)) }; append("</row>")
                report.rows.forEachIndexed { index,r ->
                    val n=index+4
                    append("<row r=\"$n\">")
                    listOf(r.date,r.worker,r.employer,r.project,r.area,r.work,r.start,r.end).forEachIndexed { i,v -> append(string("${'A'+i}$n",v,if(i==5)2 else 0)) }
                    append(number("I$n",r.pause)); append(number("J$n",r.minutes/1440.0,1)); append(string("K$n",r.notes,2)); append("</row>")
                }
                val n=report.rows.size+4
                append("<row r=\"$n\">${string("A$n",report.totalLabel)}${number("J$n",report.totalMinutes/1440.0,1)}</row>")
                report.summaries.forEachIndexed { index,total ->
                    val row=n+1+index
                    append("<row r=\"$row\">${string("A$row",total.label)}${number("J$row",total.minutes/1440.0,1)}</row>")
                }
                append("""</sheetData><pageMargins left="0.35" right="0.35" top="0.5" bottom="0.5" header="0.25" footer="0.25"/><pageSetup paperSize="9" orientation="landscape" fitToWidth="1" fitToHeight="0"/></worksheet>""")
            }
            sheet.flush()
            zip.closeEntry()
        }
    }
}
