package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class DriveWorkspaceLabelsTest {
    @Test fun allSiteLanguagesHaveCompleteNormalDriveLabels() {
        assertTrue(DriveWorkspaceLabels.complete())
        assertTrue(DrivePdfLabels.browserComplete())
        assertEquals(DrivePdfLabels.Browser("Päivitä","Takaisin"), DrivePdfLabels.browser("fi"))
        for(language in Labels.names.keys){
            val row=DriveWorkspaceLabels.get(language)
            assertNotEquals(language,row.chooseFolder,row.changeFolder)
            assertNotEquals(language,row.sendProject,row.receiveProject)
            assertFalse(language,row.toString().contains("UUID",ignoreCase=true))
            if(language!="en")assertNotEquals(language,DriveWorkspaceLabels.get("en"),row)
        }
    }

    @Test fun russianMatchesUserFacingWorkflow() {
        val row=DriveWorkspaceLabels.get("ru")
        assertEquals("Выбрать папку",row.chooseFolder)
        assertEquals("Отправить объект",row.sendProject)
        assertEquals("Получить объект",row.receiveProject)
        assertEquals("Общие PDF",row.sharedPdfs)
    }
}
