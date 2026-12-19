package fi.vladi.tarkastussite
import android.app.Activity
import android.widget.LinearLayout
internal class SiteAds(activity:Activity){
    fun privacyRequired()=false
    fun privacy(done:()->Unit)=done()
    fun detach(){}
    fun attach(target:LinearLayout,allowed:Boolean){}
    fun prepareReportInterstitial(allowed: () -> Boolean) {}
    fun showReportInterstitial(allowed: () -> Boolean) {}
    fun clearReportInterstitial() {}
    fun close(){}
}
