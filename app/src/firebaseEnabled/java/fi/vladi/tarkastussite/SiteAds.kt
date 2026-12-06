package fi.vladi.tarkastussite

import android.app.Activity
import android.view.ViewGroup
import android.widget.LinearLayout
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform

internal class SiteAds(private val activity:Activity){
    private val info=UserMessagingPlatform.getConsentInformation(activity)
    private var requested=false
    private var initialized=false
    private var initializing=false
    private var closed=false
    private var banner:AdView?=null
    private var container:LinearLayout?=null
    private var eligible=false
    fun privacyRequired()=info.privacyOptionsRequirementStatus==ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    fun privacy(done:()->Unit){
        UserMessagingPlatform.showPrivacyOptionsForm(activity){update();done()}
    }
    fun detach(){
        container=null
        (banner?.parent as? ViewGroup)?.removeView(banner)
    }
    fun attach(target:LinearLayout,allowed:Boolean){
        container=target
        eligible=allowed
        if(!requested && !closed){
            requested=true
            info.requestConsentInfoUpdate(activity,ConsentRequestParameters.Builder().build(),{
                if(!closed && !activity.isDestroyed && !activity.isFinishing)
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity){update()}
            },{update()})
        }
        update()
    }
    private fun update(){
        if(closed || activity.isFinishing || activity.isDestroyed)return
        if(!eligible || !info.canRequestAds()){
            (banner?.parent as? ViewGroup)?.removeView(banner)
            banner?.destroy();banner=null
            return
        }
        val parent=container ?: return
        if(!initialized){
            if(!initializing){
                initializing=true
                MobileAds.initialize(activity){activity.runOnUiThread{
                    initializing=false;initialized=true;update()
                }}
            }
            return
        }
        val ad=banner ?: AdView(activity).apply{
            setAdSize(AdSize.BANNER);adUnitId=BuildConfig.SITE_BANNER_ID
            banner=this;loadAd(AdRequest.Builder().build())
        }
        if(ad.parent!==parent){
            (ad.parent as? ViewGroup)?.removeView(ad)
            parent.addView(ad,LinearLayout.LayoutParams(-1,-2))
        }
    }
    fun close(){closed=true;detach();banner?.destroy();banner=null}
}
