package fi.vladi.tarkastussite

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion=29)
class CommonDrivePdfTest {
    @Test fun nonemptyFolderSupportsForeignPdfAndUniquePublishWithoutWorkspaceMetadata(){
        val cache=InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val root=File(cache,"common-test-"+java.util.UUID.randomUUID()).apply{check(mkdir())}
        try{
            val provider=MockDrive(root)
            val tree=DocumentsContract.buildTreeDocumentUri("test.site.common","root")
            val remote=SafWorkspace(ContentResolver.wrap(provider),tree)
            val source=File(root,"export.pdf").apply{writeText("%PDF-1.4\n%%EOF\n")}
            val before=remote.pdfItems(emptyList())
            assertEquals(setOf("Original.pdf","TarkastusPro_PDF",CommonDrivePdf.FOLDER),before.map{it.name}.toSet())
            val shared=before.single{it.name==CommonDrivePdf.FOLDER}
            val foreign=remote.pdfItems(listOf(shared)).single()
            assertEquals("Cloud-Inspection.pdf",foreign.name)
            assertArrayEquals(source.readBytes(),remote.openPdf(listOf(shared),foreign).use{it.readBytes()})
            val first=CommonDrivePdf.fileName("Inspection")
            val second=CommonDrivePdf.fileName("Inspection")
            assertNotEquals(first,second)
            remote.publishCommonPdf(source,first){true}
            remote.publishCommonPdf(source,second){true}
            assertEquals(setOf(foreign.name,first,second),remote.pdfItems(listOf(shared)).map{it.name}.toSet())
            assertThrows(IllegalArgumentException::class.java){remote.publishCommonPdf(source,first){true}}
            assertThrows(IllegalStateException::class.java){remote.publishCommonPdf(source,CommonDrivePdf.fileName("Disabled")){false}}
            val denied=CommonDrivePdf.fileName("Interrupted")
            provider.failWrite=true
            assertThrows(java.io.FileNotFoundException::class.java){remote.publishCommonPdf(source,denied){true}}
            assertFalse(denied in remote.pdfItems(listOf(shared)).map{it.name})
            assertArrayEquals(source.readBytes(),remote.openPdf(listOf(shared),foreign).use{it.readBytes()})
            assertEquals(listOf("folder", "folder", "folder"),provider.creationParents)
        }finally{root.deleteRecursively()}
    }

    @Test fun firstPublishCreatesSharedChildWithoutEmptyingSelectedFolder(){
        val cache=InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val root=File(cache,"common-test-"+java.util.UUID.randomUUID()).apply{check(mkdir())}
        try{
            val provider=MockDrive(root,seedCommon=false)
            val tree=DocumentsContract.buildTreeDocumentUri("test.site.common","root")
            val remote=SafWorkspace(ContentResolver.wrap(provider),tree)
            val source=File(root,"export.pdf").apply{writeText("%PDF-1.4\n%%EOF\n")}
            val first=CommonDrivePdf.fileName("Inspection")
            remote.publishCommonPdf(source,first){true}
            val shared=remote.pdfItems(emptyList()).single{it.name==CommonDrivePdf.FOLDER}
            assertEquals(listOf(first),remote.pdfItems(listOf(shared)).map{it.name})
            assertTrue(remote.pdfItems(emptyList()).any{it.name=="Original.pdf"})
            assertEquals(listOf("root",shared.id),provider.creationParents)
        }finally{root.deleteRecursively()}
    }

    @Test fun objectRoutingRequiresBothSafeComponentsAndCreatesOnlyWhenPublishing(){
        assertNull(CommonDrivePdf.objectFolder("  ", "Object"))
        assertNull(CommonDrivePdf.objectFolder("Client", " .. "))
        assertEquals("Café SA_A_ — 😀 Hall _ North",
            CommonDrivePdf.objectFolder(" Cafe\u0301\u00a0SA\tA\u007f ", " 😀  Hall / North "))
        val emoji="😀".repeat(75)
        assertEquals("A — "+emoji.take(140),CommonDrivePdf.objectFolder("A",emoji))
        val cache=InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val root=File(cache,"common-test-"+java.util.UUID.randomUUID()).apply{check(mkdir())}
        try{
            val provider=MockDrive(root)
            val tree=DocumentsContract.buildTreeDocumentUri("test.site.common","root")
            val remote=SafWorkspace(ContentResolver.wrap(provider),tree)
            val source=File(root,"export.pdf").apply{writeText("%PDF-1.4\n%%EOF\n")}
            val client=CommonDrivePdf.ReportPair(" _Café SA ", "Tower_sync")
            val named=CommonDrivePdf.fileName("Named")
            val common=CommonDrivePdf.fileName("General")
            assertTrue(provider.creationParents.isEmpty())
            remote.publishCommonPdf(source,named,client){true}
            remote.publishCommonPdf(source,common,CommonDrivePdf.ReportPair("Café SA","..")){true}
            val shared=remote.pdfItems(emptyList()).single{it.name==CommonDrivePdf.FOLDER}
            val rows=remote.pdfItems(listOf(shared))
            val objectFolder=rows.single{it.name=="_Café SA — Tower_sync" && it.folder}
            val placed=remote.pdfItems(listOf(shared,objectFolder)).single()
            assertEquals(named,placed.name)
            assertArrayEquals(source.readBytes(),remote.openPdf(listOf(shared,objectFolder),placed).use{it.readBytes()})
            assertTrue(rows.any{it.name==common && !it.folder})
            assertEquals(listOf(shared.id,objectFolder.id,shared.id),provider.creationParents)
        }finally{root.deleteRecursively()}
    }

    @Test fun explicitPdfSaveWritesOnlyNewPdfInTheSelectedRootAndKeepsSourceOnFailure(){
        val cache=InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val root=File(cache,"common-test-"+java.util.UUID.randomUUID()).apply{check(mkdir())}
        try{
            val provider=MockDrive(root,seedCommon=false)
            File(root,"original").writeText("%PDF-1.6\n%%EOF\n")
            val tree=DocumentsContract.buildTreeDocumentUri("test.site.common","root")
            val remote=SafWorkspace(ContentResolver.wrap(provider),tree)
            val source=File(root,"export.pdf").apply{writeText("%PDF-1.4\n%%EOF\n")}
            val good="Объект_Учёт времени_2026-12-09.pdf"
            remote.savePdfInSharedRoot(source,good){true}
            val list=remote.pdfItems(emptyList())
            assertEquals(setOf("Original.pdf","TarkastusPro_PDF",good),list.map{it.name}.toSet())
            assertArrayEquals(source.readBytes(),remote.openPdf(emptyList(),list.single{it.name==good}).use{it.readBytes()})
            assertEquals("%PDF-1.6\n%%EOF\n",remote.openPdf(emptyList(),list.single{it.name=="Original.pdf"}).use{it.bufferedReader().readText()})
            source.writeText("%PDF-1.7\n%%EOF\n")
            remote.savePdfInSharedRoot(source,good){true}
            val copies=remote.pdfItems(emptyList())
            assertEquals("%PDF-1.4\n%%EOF\n",remote.openPdf(emptyList(),copies.single{it.name==good}).use{it.bufferedReader().readText()})
            assertArrayEquals(source.readBytes(),remote.openPdf(emptyList(),copies.single{it.name=="Объект_Учёт времени_2026-12-09 (2).pdf"}).use{it.readBytes()})
            assertThrows(IllegalStateException::class.java){remote.savePdfInSharedRoot(source,CommonDrivePdf.fileName("Denied")){false}}
            val denied=CommonDrivePdf.fileName("Interrupted")
            provider.failWrite=true
            assertThrows(java.io.FileNotFoundException::class.java){remote.savePdfInSharedRoot(source,denied){true}}
            assertTrue(source.isFile)
            assertFalse(denied in remote.pdfItems(emptyList()).map{it.name})
            assertEquals(listOf("root","root","root"),provider.creationParents)
        }finally{root.deleteRecursively()}
    }

    private class MockDrive(private val disk:File,seedCommon:Boolean=true):ContentProvider(){
        data class Row(val id:String,val name:String,val mime:String,val parent:String)
        private val rows=linkedMapOf(
            "root" to Row("root","root",Document.MIME_TYPE_DIR,""),
            "folder" to Row("folder",CommonDrivePdf.FOLDER,Document.MIME_TYPE_DIR,"root"),
            "original" to Row("original","Original.pdf","application/pdf","root"),
            "foreign" to Row("foreign","Cloud-Inspection.pdf","application/pdf","folder"),
            "partial" to Row("partial",".suite-incomplete.pdf","application/pdf","folder"),
            "old-partial" to Row("old-partial","tarkastus-pdf-upload-incomplete.pdf","application/pdf","folder"),
            "legacy" to Row("legacy","TarkastusPro_PDF",Document.MIME_TYPE_DIR,"root"),
            "sync" to Row("sync","TarkastusPro_Sync",Document.MIME_TYPE_DIR,"root"),
        )
        var failWrite=false
        val creationParents=mutableListOf<String>()
        init{
            if(seedCommon)File(disk,"foreign").writeText("%PDF-1.4\n%%EOF\n")
            else rows.entries.removeAll{it.key=="folder" || it.value.parent=="folder"}
        }
        override fun onCreate()=true
        override fun getType(uri:Uri):String?=null
        override fun insert(uri:Uri,values:ContentValues?):Uri?=error("Unexpected insert")
        override fun delete(uri:Uri,selection:String?,selectionArgs:Array<out String>?):Int=error("Unexpected delete")
        override fun update(uri:Uri,values:ContentValues?,selection:String?,selectionArgs:Array<out String>?):Int=error("Unexpected update")
        override fun query(uri:Uri,projection:Array<out String>?,selection:String?,selectionArgs:Array<out String>?,sortOrder:String?):Cursor {
            val id=DocumentsContract.getDocumentId(uri)
            return MatrixCursor(arrayOf(Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE)).apply{
                val children=uri.lastPathSegment=="children"
                val selected=if(children)rows.values.filter{it.parent==id} else listOfNotNull(rows[id])
                selected.forEach{addRow(arrayOf(it.id,it.name,it.mime))}
                if(children)addRow(arrayOf(null,"Pending upload",null))
            }
        }
        @Suppress("DEPRECATION")
        override fun call(method:String,arg:String?,extras:Bundle?):Bundle{
            val request=requireNotNull(extras)
            val uri=requireNotNull(request.getParcelable<Uri>("uri"))
            val id=DocumentsContract.getDocumentId(uri)
            return when(method){
                "android:createDocument"->{
                    creationParents+=id
                    val next="created-"+creationParents.size
                    rows[next]=Row(next,requireNotNull(request.getString(Document.COLUMN_DISPLAY_NAME)),
                        requireNotNull(request.getString(Document.COLUMN_MIME_TYPE)),id)
                    Bundle().apply{putParcelable("uri",DocumentsContract.buildDocumentUriUsingTree(uri,next))}
                }
                "android:deleteDocument"->{rows.remove(id);File(disk,id).delete();Bundle()}
                else->error("Unexpected method $method")
            }
        }
        override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor {
            if(failWrite && mode=="w")throw java.io.FileNotFoundException("Simulated interruption")
            val file=File(disk,DocumentsContract.getDocumentId(uri))
            return ParcelFileDescriptor.open(file,ParcelFileDescriptor.parseMode(mode))
        }
    }
}