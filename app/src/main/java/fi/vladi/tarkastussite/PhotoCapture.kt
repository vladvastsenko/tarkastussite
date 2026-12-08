package fi.vladi.tarkastussite

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

internal object PhotoCapture {
    const val REQUEST=111
    const val DEFECT=118
    val targets=setOf(101,103,104,105,106,112,DEFECT)
    const val FLAGS=Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    private val pattern=Regex("capture-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.]jpg")
    fun validName(name:String)=pattern.matches(name)
    fun file(context:Context,name:String):File {
        require(validName(name))
        val directory=File(context.cacheDir,"camera-captures")
        require(directory.isDirectory || directory.mkdirs())
        return File(directory,name)
    }
    fun newFile(context:Context):File=file(context,"capture-"+UUID.randomUUID()+".jpg").also{check(it.createNewFile())}
    fun uri(context:Context,file:File):Uri=FileProvider.getUriForFile(context,context.packageName+".camera",file)
    fun intent(uri:Uri)=Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply{
        putExtra(MediaStore.EXTRA_OUTPUT,uri)
        clipData=ClipData.newRawUri("capture",uri)
        addFlags(FLAGS)
    }
    fun cleanup(context:Context,file:File) {
        runCatching{context.revokeUriPermission(uri(context,file),FLAGS)}
        file.delete()
    }
}
