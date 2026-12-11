package fi.vladi.tarkastussite

import fi.vladi.tarkastussite.data.Worker
import org.junit.Assert.*
import org.junit.Test

class CrewWorkerEntryTest {
    @Test fun trimsWhitespaceAndMatchesExistingNamesWithoutCreatingDuplicates(){
        val first=Worker(name="Анна  Петрова",employer="Company A")
        val other=Worker(name="Анна Петрова",employer="Company B")
        val name=CrewWorkerEntry.clean("  АННА\u00a0ПЕТРОВА  ")
        assertEquals("АННА ПЕТРОВА",name)
        assertEquals(listOf(first,other),CrewWorkerEntry.matches(listOf(first,other),name,""))
        assertEquals(listOf(other),CrewWorkerEntry.matches(listOf(first,other),name,"company b"))
        assertTrue(CrewWorkerEntry.matches(listOf(first,other),name,"Company C").isEmpty())
        assertTrue(CrewWorkerEntry.matches(emptyList(),name,"").isEmpty())
        assertTrue(CrewWorkerEntry.clean(" \t\u00a0 ").isEmpty())
    }
}
