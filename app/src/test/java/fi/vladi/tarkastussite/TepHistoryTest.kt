package fi.vladi.tarkastussite
import org.junit.Assert.*
import org.junit.Test

class TepHistoryTest {
    private val a=TepHistory.Revision("a","e","client",1,emptyList(),"2026-01-01","root".toByteArray())
    private val b=a.copy(id="b",number=2,parents=listOf("a"),raw="next".toByteArray())
    @Test fun linearAndOlder() {
        assertEquals(listOf("b"),TepHistory.extension(listOf(a),listOf(b,a)).map{it.id})
        assertTrue(TepHistory.extension(listOf(a,b),listOf(a)).isEmpty())
        assertTrue(TepHistory.extension(listOf(a,b),listOf(b,a)).isEmpty())
    }
    @Test fun conflictAndMissingParent() {
        assertTrue(runCatching{TepHistory.extension(listOf(a,b),listOf(a,b.copy(id="c")))}.isFailure)
        assertTrue(runCatching{TepHistory.extension(listOf(a),listOf(a.copy(raw="changed".toByteArray())))}.isFailure)
        assertTrue(runCatching{TepHistory.chain(listOf(b))}.isFailure)
        assertTrue(runCatching{TepHistory.chain(listOf(a,b.copy(parents=listOf("x"))))}.isFailure)
        assertTrue(runCatching{TepHistory.chain(listOf(a,b.copy(entity="other")))}.isFailure)
    }
}
