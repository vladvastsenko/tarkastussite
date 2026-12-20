package fi.vladi.tarkastussite

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors

internal object SiteReviewAccess {
    private val digestFormat=Regex("[0-9a-f]{64}")
    private val codeFormat=Regex("[A-Za-z0-9]{24,64}")
    fun enabled(digest:String=BuildConfig.SITE_REVIEW_CODE_SHA256)=digestFormat.matches(digest)
    fun accepts(code:CharSequence,digest:String=BuildConfig.SITE_REVIEW_CODE_SHA256):Boolean {
        if(!enabled(digest) || !codeFormat.matches(code))return false
        val expected=ByteArray(32){index->digest.substring(index*2,index*2+2).toInt(16).toByte()}
        val entered=ByteArray(code.length){code[it].code.toByte()}
        val given=try { MessageDigest.getInstance("SHA-256").digest(entered) } finally { entered.fill(0) }
        return try { MessageDigest.isEqual(expected,given) } finally { given.fill(0);expected.fill(0) }
    }
    fun intent(context:Context,language:String)=Intent(context,SiteReviewActivity::class.java).putExtra("site-review-language",language)
}

/** The review session is activity-local, not an entitlement. Exiting, rotation or process loss closes it. */
class SiteReviewActivity : Activity() {
    private val worker=Executors.newSingleThreadExecutor()
    private var workspace:SiteReviewSession?=null
    private var busy=false
    private var localSaved=false
    private var privateSaved=false
    private var sharedSaved=false
    private var notes=""
    private var notice=""
    private lateinit var panel:LinearLayout
    private var language="en"
    private val words get()=SiteReviewLabels.get(language)
    private fun t(key:Int)=Labels.text(language,key)
    private fun dp(value:Int)=(value*resources.displayMetrics.density+.5f).toInt()

    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        if(!SiteReviewAccess.enabled()){finish();return}
        language=intent.getStringExtra("site-review-language")?.takeIf{it in Labels.names} ?: "en"
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        render()
    }

    private fun title(value:String,size:Float=16f)=TextView(this).apply{
        text=value;SiteSuiteStyle.text(this,size);setPadding(dp(6),dp(8),dp(6),dp(8))
    }
    private fun button(value:String,tag:String,enabled:Boolean=true,action:()->Unit) {
        panel.addView(Button(this).apply{
            text=value;this.tag=tag;SiteSuiteStyle.button(this);isEnabled=enabled&&!busy
            setOnClickListener{if(!busy)action()}
        })
    }

    private fun render() {
        panel=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL
            setBackgroundColor(SiteSuiteStyle.CANVAS)
        }
        ScrollView(this).apply{
            isFillViewport=true
            addView(panel)
            setOnApplyWindowInsetsListener{v,i->
                @Suppress("DEPRECATION")
                v.setPadding(i.systemWindowInsetLeft+dp(12),i.systemWindowInsetTop+dp(8),i.systemWindowInsetRight+dp(12),i.systemWindowInsetBottom+dp(8))
                i
            }
            setContentView(this)
            requestApplyInsets()
        }
        panel.addView(title(words.title,24f))
        val session=workspace
        if(session==null) {
            panel.addView(title(words.description))
            if(notice.isNotEmpty())panel.addView(title(notice).apply{tag="site-review-status"})
            val field=EditText(this).apply{
                hint=words.code;tag="site-review-code";contentDescription=words.code
                inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                filters=arrayOf(InputFilter.LengthFilter(64));setSingleLine(true);isSaveEnabled=false;importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO
                SiteSuiteStyle.field(this);setPadding(dp(12),dp(8),dp(12),dp(8))
            }
            panel.addView(field)
            button(words.open,"site-review-activate"){
                val ok=SiteReviewAccess.accepts(field.text)
                field.text.clear()
                if(ok) runAction({SiteReviewSession(applicationContext,language,words.sample)}){
                    workspace=it;notes=words.sample
                    // Allow reviewer screenshots of sample workflows, never of the code form.
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                else {notice=words.invalid;render()}
            }
        } else {
            panel.addView(title(words.description,14f))
            panel.addView(title(notes).apply{tag="site-review-current-notes"})
            if(notice.isNotEmpty())panel.addView(title(notice).apply{tag="site-review-status"})
            button(t(21),"site-review-edit"){
                val input=EditText(this).apply{setText(notes);hint=t(21);filters=arrayOf(InputFilter.LengthFilter(300));tag="site-review-notes"}
                AlertDialog.Builder(this).setTitle(t(21)).setView(input).setNegativeButton(t(14),null)
                    .setPositiveButton(t(13)){_,_->val newNotes=input.text.toString();runAction({session.editNotes(newNotes)}){notes=it;notice=t(13)}}.show()
            }
            button(t(36),"site-review-preview"){runAction({renderPdf(session.report())}){showPdf(it)}}
            panel.addView(title(SiteBackupLabels.title(language),20f))
            button(t(263),"site-review-local-save"){runAction({session.localSave()}){localSaved=true;notice=BackupLabels.saved(language)}}
            button(t(264),"site-review-local-restore",localSaved){runAction({session.localRestore()}){notes=it;notice=t(264)}}
            panel.addView(title(words.simulation,20f))
            button(t(372),"site-review-private-save"){runAction({session.privateSave()}){privateSaved=true;notice=BackupLabels.saved(language)+" · "+it}}
            button(t(373),"site-review-private-restore",privateSaved){runAction({session.privateRestore()}){notes=it;notice=t(264)}}
            button(CommonDrivePdf.publishLabel(language),"site-review-shared-publish"){
                runAction({session.publishShared()}){sharedSaved=true;notice=it}
            }
            button(CommonDrivePdf.openLabel(language),"site-review-shared-open",sharedSaved){
                runAction({session.sharedNames()}){files->
                    AlertDialog.Builder(this).setTitle(CommonDrivePdf.openLabel(language))
                        .setItems(files.toTypedArray()){_,index->
                            runAction({renderPdf(session.sharedPdf(files[index]))}){showPdf(it)}
                        }.setNegativeButton(t(14),null).show()
                }
            }
        }
        if(busy)panel.addView(title(t(19)).apply{tag="site-review-progress"})
        button(words.exit,"site-review-exit"){finish()}
    }

    private fun <T> runAction(action:()->T,accept:(T)->Unit) {
        busy=true
        notice=""
        render()
        worker.execute {
            val result=runCatching(action)
            runOnUiThread {
                if(isDestroyed || isFinishing){
                    val v=result.getOrNull()
                    if(v is SiteReviewSession)v.close() else if(v is Bitmap)v.recycle()
                    return@runOnUiThread
                }
                busy=false
                result.onSuccess(accept).onFailure{notice=t(18)}
                render()
            }
        }
    }

    private fun renderPdf(file:File):Bitmap =
        ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY).use{fd->
            PdfRenderer(fd).use{pdf->
                pdf.openPage(0).use{page->
                    val width=900
                    val height=(width.toLong()*page.height/page.width).toInt().coerceIn(1,1800)
                    Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888).apply{
                        eraseColor(android.graphics.Color.WHITE)
                        page.render(this,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
        }

    private fun showPdf(bitmap:Bitmap) {
        val preview=ImageView(this).apply{
            adjustViewBounds=true
            contentDescription=t(36)
            setImageBitmap(bitmap)
        }
        AlertDialog.Builder(this).setTitle(t(36)).setView(ScrollView(this).apply{addView(preview)})
            .setPositiveButton(android.R.string.ok,null).create().apply{
                setOnDismissListener{preview.setImageDrawable(null);bitmap.recycle()}
                show()
            }
    }

    override fun onDestroy() {
        val snapshot=workspace
        workspace=null
        worker.execute { snapshot?.close() }
        worker.shutdown()
        super.onDestroy()
    }
}
