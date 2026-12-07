package fi.vladi.tarkastussite

import android.content.Intent
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SitePhotoSourcesTest {
    @Test fun chooserHasSeparateTranslatedGalleryAndFilesActions() {
        assertArrayEquals(arrayOf("Camera","Gallery","Choose image from files"),SitePhotoSources.labels("en"))
        assertArrayEquals(arrayOf("Камера","Галерея","Выбрать изображение из файлов"),SitePhotoSources.labels("ru"))
        for(language in Labels.names.keys){
            val labels=SitePhotoSources.labels(language)
            assertEquals(3,labels.toSet().size)
            assertTrue(labels.all(String::isNotBlank))
        }
    }

    @Test fun galleryOpensPhotosInsteadOfDriveOnModernAndOlderAndroid() {
        val files=SitePhotoSources.filesIntent()
        assertEquals(Intent.ACTION_OPEN_DOCUMENT,files.action)
        assertTrue(files.hasCategory(Intent.CATEGORY_OPENABLE))
        for(modern in listOf(false,true)){
            val intents=SitePhotoSources.galleryIntents(modern)
            assertEquals(
                if(modern)listOf(MediaStore.ACTION_PICK_IMAGES,Intent.ACTION_PICK,Intent.ACTION_GET_CONTENT)
                else listOf(Intent.ACTION_PICK,Intent.ACTION_GET_CONTENT),
                intents.map{it.action}
            )
            assertEquals(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,intents.single{it.action==Intent.ACTION_PICK}.data)
            assertTrue(intents.none{it.action==files.action})
            assertTrue((intents+files).all{it.type=="image/*" && (it.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0})
        }
        assertEquals(if(SitePhotoSources.systemPhotoPickerAvailable())MediaStore.ACTION_PICK_IMAGES else Intent.ACTION_PICK,
            SitePhotoSources.galleryIntents().first().action)
    }
}
