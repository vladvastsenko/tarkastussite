package fi.vladi.tarkastussite.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.tarkastussite.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class StockBackupTest{
    @Test fun stockIsTransactionalAndRestorable(){
        val c=InstrumentationRegistry.getInstrumentation().targetContext
        val a=Room.inMemoryDatabaseBuilder(c,SiteDatabase::class.java).build()
        val b=Room.inMemoryDatabaseBuilder(c,SiteDatabase::class.java).build()
        val dir=kotlin.io.path.createTempDirectory(c.cacheDir.toPath(),"stock-test-").toFile()
        try{
            val dao=a.dao();val client=Client(name="Client");val project=Project(clientId=client.id,name="Project")
            dao.insertClient(client);dao.insertProject(project)
            val v=StockMove(projectId=project.id,material="Paint",unit="l",direction="in",quantity="10",date="2026-12-01")
            val out=v.copy(id="out",direction="out",quantity="3",date="2026-12-06")
            dao.saveStockMove(v);dao.saveStockMove(out)
            assertTrue(runCatching{dao.saveStockMove(out.copy(id="over",quantity="8"))}.isFailure)
            assertEquals(2,dao.stockMoves().size)
            val file=File(dir,"backup.zip")
            SiteBackup.write(file,a,dir,SiteBackup.Settings("fi","en",true,null))
            file.inputStream().use{SiteBackup.restore(it,b,dir,dir)}
            assertEquals(dao.stockMoves().toSet(),b.dao().stockMoves().toSet())
            assertEquals("7",StockRules.display(StockRules.balances(emptyList(),emptyList(),b.dao().stockMoves()).single().quantity))
        }finally{a.close();b.close();dir.deleteRecursively()}
    }
}
