package fi.vladi.tarkastussite

import android.content.ContentResolver
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest

internal object DiaryPhotoCodec {
    fun digest(input: InputStream): String {
        val digest=MessageDigest.getInstance("SHA-256")
        val b=ByteArray(8192)
        while(true) { val n=input.read(b); if(n<0) break; digest.update(b,0,n) }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }
    fun read(resolver: ContentResolver,uri: Uri): ByteArray {
        val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
        requireNotNull(resolver.openInputStream(uri)).use { BitmapFactory.decodeStream(it,null,bounds) }
        require(bounds.outWidth in 1..50000 && bounds.outHeight in 1..50000)
        var sample=1
        while(maxOf(bounds.outWidth,bounds.outHeight)/sample>1600) sample*=2
        val orientation=runCatching { requireNotNull(resolver.openInputStream(uri)).use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION,1) } }.getOrDefault(1)
        val options=BitmapFactory.Options().apply { inSampleSize=sample }
        val source=requireNotNull(resolver.openInputStream(uri)).use { requireNotNull(BitmapFactory.decodeStream(it,null,options)) }
        val matrix=Matrix().apply {
            when(orientation) {
                2 -> setScale(-1f,1f)
                3 -> setRotate(180f)
                4 -> setScale(1f,-1f)
                5 -> { setRotate(90f); postScale(-1f,1f) }
                6 -> setRotate(90f)
                7 -> { setRotate(-90f); postScale(-1f,1f) }
                8 -> setRotate(-90f)
            }
        }
        var bitmap=source
        try {
            if(!matrix.isIdentity) { bitmap=Bitmap.createBitmap(source,0,0,source.width,source.height,matrix,true); if(bitmap!==source) source.recycle() }
            for(quality in listOf(88,76,64,52,40)) {
                val out=ByteArrayOutputStream()
                check(bitmap.compress(Bitmap.CompressFormat.JPEG,quality,out))
                if(out.size()<=350_000) return out.toByteArray()
            }
            val scaled=Bitmap.createScaledBitmap(bitmap,(bitmap.width*0.5).toInt().coerceAtLeast(1),(bitmap.height*0.5).toInt().coerceAtLeast(1),true)
            try {
                val out=ByteArrayOutputStream()
                check(scaled.compress(Bitmap.CompressFormat.JPEG,65,out) && out.size()<=350_000)
                return out.toByteArray()
            } finally { if(scaled!==bitmap) scaled.recycle() }
        } finally { bitmap.recycle() }
    }
}
