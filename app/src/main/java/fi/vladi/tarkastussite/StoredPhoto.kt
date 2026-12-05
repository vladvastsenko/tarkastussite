package fi.vladi.tarkastussite

import android.graphics.Bitmap
import android.graphics.BitmapFactory

/** Stored images should already be bounded by DiaryPhotoCodec. Recheck before decoding,
 * including images originating from a restored database. */
internal object StoredPhoto {
    fun decode(bytes:ByteArray,mutable:Boolean=false):Bitmap {
        require(bytes.size in 1..350000)
        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
        require(bounds.outWidth in 1..2048 && bounds.outHeight in 1..2048)
        require(bounds.outWidth.toLong()*bounds.outHeight<=4L*1024*1024)
        val options=BitmapFactory.Options().apply{inPreferredConfig=Bitmap.Config.ARGB_8888;inMutable=mutable}
        val bitmap=requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size,options))
        if(bitmap.width>2048 || bitmap.height>2048 || (mutable && !bitmap.isMutable)){
            bitmap.recycle();error("Unsupported stored photo")
        }
        return bitmap
    }
}
