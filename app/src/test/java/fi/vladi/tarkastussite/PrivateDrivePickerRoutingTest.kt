package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class PrivateDrivePickerRoutingTest {
    @Test fun privateDrivePickerCannotBeConsumedByAnEarlierResultHandler() {
        val cameraAndPhotoRequests=PhotoCapture.targets+PhotoCapture.REQUEST
        val otherDocumentRequests=setOf(102,107,108,109,110,1901,1902)
        assertFalse(WorkspaceAccess.PRIVATE_BACKUP_REQUEST in cameraAndPhotoRequests+otherDocumentRequests)
    }
}
