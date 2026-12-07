package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class DriveFolderSharingTest {
    @Test fun sharingInstructionsCoverAllSiteLanguages() {
        assertTrue(DriveFolderSharing.complete())
        for (language in Labels.names.keys) {
            val text = DriveFolderSharing.get(language)
            assertFalse(text.steps.contains("Tarkastus Pro"))
            assertTrue(text.steps.contains("Tarkastus Site"))
        }
        assertEquals(DriveFolderSharing.get("en"), DriveFolderSharing.get("unknown"))
    }

    @Test fun guidesSendMembersToSameFolderAndDoNotSharePrivateBackups() {
        val en = DriveFolderSharing.get("en")
        assertTrue(en.steps.contains("Editor"))
        assertTrue(en.steps.contains("accepts it and selects the shared folder"))
        assertTrue(en.steps.contains("Do not share your personal backup folder"))
        assertEquals("Пригласить в общую папку", DriveFolderSharing.get("ru").title)
    }
}
