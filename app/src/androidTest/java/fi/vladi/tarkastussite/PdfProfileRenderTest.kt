package fi.vladi.tarkastussite

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PdfProfileRenderTest {
    @Test fun contactFieldsAreIndependentOptIn(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=ctx.getSharedPreferences("contact-test-"+java.util.UUID.randomUUID(),android.content.Context.MODE_PRIVATE)
        try{
            assertTrue(prefs.edit().putString("profile_phone","+358 40 123 4567").putString("profile_email","contact@example.com").commit())
            val hidden=PdfProfile.read(prefs,"fi")
            assertEquals("",hidden.phone);assertEquals("",hidden.email)
            assertTrue(prefs.edit().putBoolean("pdf_profile_show_phone",true).commit())
            val phone=PdfProfile.read(prefs,"fi")
            assertEquals("+358 40 123 4567",phone.phone);assertEquals("",phone.email)
            assertTrue(prefs.edit().putBoolean("pdf_profile_show_phone",false).putBoolean("pdf_profile_show_email",true).commit())
            val email=PdfProfile.read(prefs,"fi")
            assertEquals("",email.phone);assertEquals("contact@example.com",email.email)
            assertTrue(prefs.edit().putBoolean("pdf_profile_show_phone",true).commit())
            val both=PdfProfile.read(prefs,"fi")
            assertTrue(both.start(null,1)>hidden.start(null,1))
        }finally{prefs.edit().clear().commit()}
    }
    private fun transparentSignature():String{
        val b=Bitmap.createBitmap(100,50,Bitmap.Config.ARGB_8888)
        try{
            b.eraseColor(Color.TRANSPARENT)
            val canvas=android.graphics.Canvas(b)
            canvas.drawRect(20f,20f,80f,30f,android.graphics.Paint().apply{color=Color.BLACK})
            return ProfileImages.encode(b)
        }finally{b.recycle()}
    }

    @Test fun transparentSignatureIsFlattenedWithoutTint(){
        val b=Bitmap.createBitmap(20,20,Bitmap.Config.ARGB_8888)
        try{
            b.eraseColor(Color.TRANSPARENT)
            b.setPixel(10,10,Color.BLACK)
            val white=PdfProfile.whiteBitmap(b)
            try{
                assertEquals(Color.WHITE,white.getPixel(0,0))
                assertEquals(Color.BLACK,white.getPixel(10,10))
            }finally{white.recycle()}
        }finally{b.recycle()}
    }

    @Test fun logoOnAllPagesAndSignatureOnlyOnLastPhotoPage(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File.createTempFile("profile-",".pdf",context.cacheDir)
        fun image(color:Int):String {
            val b=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
            try { b.eraseColor(color);return ProfileImages.encode(b) } finally {b.recycle()}
        }
        try {
            val profile=PdfProfile(name="Test user",position="Supervisor",header="Header",footer="Footer",
                logo=image(Color.GREEN),signature=transparentSignature(),language="en")
            EstimatePdf.write(file,listOf("Report body"),listOf(EstimatePdf.PhotoPage("Photo"){
                Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.BLUE)}
            }),profile)
            PdfRenderer(ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)).use{renderer->
                assertEquals(2,renderer.pageCount)
                for(i in 0 until renderer.pageCount)renderer.openPage(i).use{page->
                    val b=Bitmap.createBitmap(page.width,page.height,Bitmap.Config.ARGB_8888)
                    try {
                        b.eraseColor(Color.WHITE)
                        page.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val logo=b.getPixel(530,30)
                        assertTrue(Color.green(logo)>200 && Color.red(logo)<40 && Color.blue(logo)<40)
                        // Signature contains black ink and transparent surroundings, which must be white in the PDF.
                        val signed=(735..778).any{y->(36..130).any{x->
                            val v=b.getPixel(x,y)
                            Color.red(v)<20 && Color.green(v)<20 && Color.blue(v)<20
                        }}
                        assertEquals(i==1,signed)
                        assertEquals(Color.WHITE,b.getPixel(37,777))
                    }finally{b.recycle()}
                }
            }
        }finally{file.delete()}
    }

    @Test fun portableProfileRestoresLayoutWithoutPrivateAccountOrFolderAccess(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=context.getSharedPreferences("pdf-source-"+java.util.UUID.randomUUID(),android.content.Context.MODE_PRIVATE)
        val restored=context.getSharedPreferences("pdf-restored-"+java.util.UUID.randomUUID(),android.content.Context.MODE_PRIVATE)
        try{
            assertTrue(source.edit()
                .putString("profile_first_name","Example")
                .putString("profile_last_name","Test")
                .putBoolean("pdf_profile_show_name",true)
                .putBoolean("pdf_profile_show_last_name",false)
                .putString("pdf_profile_company","Example Ltd")
                .putString("pdf_profile_legal_address","First line\nSecond line")
                .putBoolean("pdf_profile_show_legal_address",true)
                .putString("pdf_profile_place_legal_address_side","right")
                .putString("pdf_profile_place_legal_address_vertical","bottom")
                .putString("pdf_profile_place_legal_address_pages","ends")
                .putString(PdfLayoutOptions.COUNT,"6")
                .putString(PdfPhotoQuality.PREFERENCE,PdfPhotoQuality.HIGH.name)
                .putString("pdf_profile_signature",transparentSignature())
                .putBoolean("pdf_profile_show_signature",true)
                .putString("site_play_shared_tree","content://example/private")
                .putString("site_play_shared_tree_authorization","not-portable")
                .commit())
            val before=BackupProfile.snapshot(source)
            assertFalse(before.contains("site_play_shared_tree"))
            val edit=restored.edit()
            BackupProfile.apply(restored,edit,before)
            assertTrue(edit.commit())
            assertEquals(before,BackupProfile.snapshot(restored))
            val profile=PdfProfile.read(restored,"fr")
            assertEquals("fr",profile.language)
            assertEquals("Example",profile.name)
            assertEquals("First line\nSecond line",profile.extra.getValue("legal_address"))
            assertEquals("",profile.extra.getValue("company"))
            assertEquals(PdfLayoutOptions.Placement(right=true,bottom=true,pages="ends"),profile.placements["legal_address"])
            assertEquals(6,profile.photoCount)
            assertEquals(PdfPhotoQuality.HIGH,profile.photoQuality)
            assertEquals(source.getString("pdf_profile_signature",null),profile.signature)
            assertNull(restored.getString("site_play_shared_tree",null))
        }finally{
            source.edit().clear().commit()
            restored.edit().clear().commit()
        }
    }

    @Test fun longFieldsCanShareOneBandAndHonorFirstAndLastPages(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File.createTempFile("profile-placements-",".pdf",context.cacheDir)
        try{
            val last=PdfLayoutOptions.Placement(right=true,bottom=true,pages="last")
            val profile=PdfProfile(header="FIRST HEADING",
                footer="Der untere Text bleibt sichtbar.\nUne deuxième ligne visible.",
                extra=mapOf("legal_address" to "456 Rue de la longue adresse, Bâtiment A\n75000 Paris, France"),
                placements=mapOf("header" to PdfLayoutOptions.Placement(pages="first"),"footer" to last,"legal_address" to last),
                language="fr")
            // No caption here: the photo page starts at y=36 and caption ink would
            // appear in the sampled first-page header band without being a header.
            EstimatePdf.write(file,listOf("Report body"),listOf(EstimatePdf.PhotoPage(""){
                Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.BLUE)}
            }),profile)
            PdfRenderer(ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)).use{renderer->
                assertEquals(2,renderer.pageCount)
                for(i in 0 until renderer.pageCount)renderer.openPage(i).use{page->
                    val bitmap=Bitmap.createBitmap(page.width,page.height,Bitmap.Config.ARGB_8888)
                    try{
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        fun ink(x:IntRange,y:IntRange)=y.count{row->
                            x.any{column->
                                val color=bitmap.getPixel(column,row)
                                Color.red(color)<150 && Color.green(color)<150 && Color.blue(color)<150
                            }
                        }
                        assertEquals(i==0,ink(36..170,27..38)>0)
                        assertTrue(ink(309..558,710..778).let{if(i==1)it>=16 else it==0})
                    }finally{bitmap.recycle()}
                }
            }
        }finally{file.delete()}
    }
}
