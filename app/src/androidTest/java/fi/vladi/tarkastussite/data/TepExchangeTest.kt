package fi.vladi.tarkastussite.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.tep.Tep
import java.io.ByteArrayOutputStream
import java.io.ByteArrayInputStream
import java.util.UUID
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TepExchangeTest {
    @Test fun transferAndConflict() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val a=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val b=Room.inMemoryDatabaseBuilder(context,SiteDatabase::class.java).build()
        val workspace=UUID.randomUUID().toString();val device=UUID.randomUUID().toString()
        fun pack(rows:List<ByteArray>):Tep.Package {
            val out=ByteArrayOutputStream();Tep.write(out,workspace,"site","0.1.0",rows)
            return Tep.read(ByteArrayInputStream(out.toByteArray()))
        }
        try {
            val x=a.dao();val y=b.dao()
            val c=Client(name="Demo");val p=Project(clientId=c.id,name="Original")
            x.insertClient(c);x.insertProject(p)
            val first=pack(x.exportTepRoots(workspace,device,p.id))
            assertEquals(2,y.importTep(workspace,first));assertEquals(0,y.importTep(workspace,first))
            x.updateProject(p.copy(name="Changed",modifiedAt=Instant.now().toString()))
            val second=pack(x.exportTepRoots(workspace,device,p.id))
            assertEquals(3,second.records.size);assertEquals(1,y.importTep(workspace,second))
            assertEquals("Changed",y.projects().single().name);assertEquals(0,y.importTep(workspace,first))
            y.updateProject(y.projects().single().copy(name="Local edit"))
            x.updateProject(x.projects().single().copy(name="Remote edit"))
            val third=pack(x.exportTepRoots(workspace,device,p.id))
            assertTrue(runCatching{y.importTep(workspace,third)}.isFailure)
            assertEquals("Local edit",y.projects().single().name)
            assertEquals(2,y.tepRevisions(p.id).size)
        } finally {a.close();b.close()}
    }
}
