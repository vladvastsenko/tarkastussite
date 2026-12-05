package fi.vladi.tarkastussite
import org.junit.Assert.*
import org.junit.Test

class PhotoSelectionTest {
    private val m=PhotoMarks.Mark("line",PhotoMarks.colors.first(),0.01f,listOf(PhotoMarks.Point(0.2f,0.3f),PhotoMarks.Point(0.6f,0.8f)))
    @Test fun movesWithoutDistortion(){
        val next=PhotoMarks.moved(m,1f,-1f)
        assertEquals(1f,next.points.last().x,0.0001f)
        assertEquals(0f,next.points.first().y,0.0001f)
        assertEquals(m.points.last().x-m.points.first().x,next.points.last().x-next.points.first().x,0.0001f)
    }
    @Test fun changesAndDeletionAreReversible(){
        val h=PhotoMarks.History(listOf(m))
        val next=m.copy(color=PhotoMarks.colors[1])
        assertTrue(h.replace(0,next));assertTrue(h.remove(0));assertTrue(h.values().isEmpty())
        h.undo();assertEquals(listOf(next),h.values());h.undo();assertEquals(listOf(m),h.values())
        h.redo();assertEquals(listOf(next),h.values())
    }
}
