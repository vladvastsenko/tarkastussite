package fi.vladi.tarkastussite
import org.junit.Assert.*
import org.junit.Test

class PhotoMarksTest {
    private val a=PhotoMarks.Mark("arrow",PhotoMarks.colors[0],0.01f,listOf(PhotoMarks.Point(0.1f,0.2f),PhotoMarks.Point(0.8f,0.9f)))
    @Test fun roundTripAndHistory(){
        assertEquals(listOf(a),PhotoMarks.decode(PhotoMarks.encode(listOf(a))))
        val h=PhotoMarks.History(emptyList())
        assertTrue(h.add(a));h.undo();assertTrue(h.values().isEmpty());h.redo();assertEquals(listOf(a),h.values())
        h.undo();assertTrue(h.add(a.copy(tool="line")));h.redo();assertEquals(1,h.values().size)
    }
    @Test fun rejectsUnsafeAndOutOfBounds(){
        assertFalse(PhotoMarks.valid(a.copy(width=Float.NaN)))
        assertFalse(PhotoMarks.valid(a.copy(points=listOf(PhotoMarks.Point(-1f,0f),PhotoMarks.Point(0f,0f)))))
        assertFalse(PhotoMarks.valid(a.copy(tool="text")))
        assertTrue(runCatching{PhotoMarks.encode(List(129){a})}.isFailure)
        assertTrue(runCatching{PhotoMarks.decode("[{}]")}.isFailure)
    }
}
