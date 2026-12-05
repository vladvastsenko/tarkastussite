package fi.vladi.tarkastussite

import android.graphics.BitmapFactory
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

internal object ReceiptOcr {
    /** Run only on the background executor; model is bundled. */
    fun read(jpeg:ByteArray):String {
        val bitmap=requireNotNull(BitmapFactory.decodeByteArray(jpeg,0,jpeg.size))
        val recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            return Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap,0))).text
        } finally { recognizer.close(); bitmap.recycle() }
    }
}
