package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class WorkspaceChildIndexTest {
    @Test fun directVerifiedDocumentRemainsVisibleDuringProviderListLag(){
        val index=WorkspaceChildIndex()
        val marker=WorkspaceChild("opaque-id","site-private-backups.json","application/json")
        assertNull(index.find("root",marker.name,emptyList()))
        index.remember("root",marker.id,marker.name,marker.mime,marker)
        assertEquals(listOf(marker.name),index.names("root",emptyList()))
        assertEquals(marker,index.find("root",marker.name,emptyList()))
        assertEquals(marker,index.find("root",marker.name,listOf(marker)))
        assertNull(index.find("another-folder",marker.name,emptyList()))
        assertTrue(runCatching{index.find("root",marker.name,listOf(marker.copy(id="other")))}.isFailure)
        assertTrue(runCatching{index.find("root",marker.name,listOf(marker,marker.copy(id="other")))}.isFailure)
    }

    @Test fun refusesRenamedOrMismatchedDirectDocument(){
        val index=WorkspaceChildIndex()
        val marker=WorkspaceChild("actual","workspace.json","application/json")
        assertTrue(runCatching{index.remember("root","other",marker.name,marker.mime,marker)}.isFailure)
        assertTrue(runCatching{index.remember("root",marker.id,"different.json",marker.mime,marker)}.isFailure)
        assertTrue(runCatching{index.remember("root",marker.id,marker.name,"application/zip",marker)}.isFailure)
        assertNull(index.find("root",marker.name,emptyList()))
    }
}
