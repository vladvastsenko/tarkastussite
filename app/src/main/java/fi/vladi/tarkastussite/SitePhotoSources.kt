package fi.vladi.tarkastussite

import android.content.Intent
import android.os.Build
import android.os.ext.SdkExtensions
import android.provider.MediaStore

internal enum class SitePhotoSource(val labelKey:Int) { CAMERA(284), GALLERY(285), FILES(339) }

internal object SitePhotoSources {
    private const val IMAGES="image/*"

    fun labels(language:String):Array<String> = SitePhotoSource.entries
        .map{Labels.text(language,it.labelKey)}.toTypedArray()

    fun systemPhotoPickerAvailable():Boolean = Build.VERSION.SDK_INT>=33 ||
        (Build.VERSION.SDK_INT>=30 && SdkExtensions.getExtensionVersion(30)>=2)

    // Start with the actual photo picker, not the document browser, for the Gallery choice.
    fun galleryIntents(systemPicker:Boolean=systemPhotoPickerAvailable()):List<Intent> = buildList {
        if(systemPicker)add(Intent(MediaStore.ACTION_PICK_IMAGES).setType(IMAGES))
        add(Intent(Intent.ACTION_PICK).setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,IMAGES))
        // Devices without a compatible gallery can still select a user-approved image.
        add(Intent(Intent.ACTION_GET_CONTENT).setType(IMAGES).addCategory(Intent.CATEGORY_OPENABLE))
    }.onEach{it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)}

    fun filesIntent()=Intent(Intent.ACTION_OPEN_DOCUMENT).setType(IMAGES)
        .addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}
