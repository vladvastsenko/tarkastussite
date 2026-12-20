package fi.vladi.tarkastussite

import android.app.Activity
import android.view.ViewGroup
import android.widget.LinearLayout
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform

internal class SiteAds(private val activity:Activity){
    private val info=UserMessagingPlatform.getConsentInformation(activity)
    private var requested=false
    private var requesting=false
    private var lastAttempt:Long?=null
    private var initialized=false
    private var initializing=false
    private var closed=false
    private var banner:AdView?=null
    private var reportInterstitial: InterstitialAd? = null
    private var interstitialGeneration = 0
    private var container:LinearLayout?=null
    private var eligible=false
    fun privacyRequired()=info.privacyOptionsRequirementStatus==ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    fun privacy(done:()->Unit){
        clearReportInterstitial()
        UserMessagingPlatform.showPrivacyOptionsForm(activity){update();done()}
    }
    fun detach(){
        container=null
        eligible=false
        (banner?.parent as? ViewGroup)?.removeView(banner)
    }
    fun attach(target:LinearLayout,allowed:Boolean){
        container=target
        eligible=allowed
        val now=android.os.SystemClock.elapsedRealtime()
        if(eligible && !requested && !requesting && !closed && (lastAttempt?.let{now-it>=60000L} ?: true)){
            requesting=true;lastAttempt=now
            info.requestConsentInfoUpdate(activity,ConsentRequestParameters.Builder().build(),{
                if(!closed && !activity.isDestroyed && !activity.isFinishing && eligible){
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity){error->
                        requesting=false;requested=error==null;update()
                    }
                }else{requesting=false;update()}
            },{requesting=false;update()})
        }
        update()
    }
    private fun update(){
        if(closed || activity.isFinishing || activity.isDestroyed)return
        if(!eligible || !requested || !info.canRequestAds()){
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
    private fun canUseReportInterstitial(allowed: () -> Boolean) =
        BuildConfig.SITE_PRODUCTION_ADS && !BuildConfig.DEBUG && !closed && initialized &&
            !activity.isFinishing && !activity.isDestroyed && requested && !requesting &&
            info.canRequestAds() && allowed()

    fun clearReportInterstitial() {
        interstitialGeneration++
        reportInterstitial = null
    }

    fun prepareReportInterstitial(allowed: () -> Boolean) {
        clearReportInterstitial()
        if (!canUseReportInterstitial(allowed) || !BalancedInterstitialRate.available(activity)) return
        val generation = interstitialGeneration
        runCatching {
            InterstitialAd.load(activity, BuildConfig.SITE_INTERSTITIAL_ID, AdRequest.Builder().build(),
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        if (generation == interstitialGeneration && canUseReportInterstitial(allowed))
                            reportInterstitial = ad
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        if (generation == interstitialGeneration) reportInterstitial = null
                    }
                })
        }
    }

    fun showReportInterstitial(allowed: () -> Boolean) {
        val ad = reportInterstitial
        clearReportInterstitial() // Never show later after the user has left this transition.
        if (ad == null || !canUseReportInterstitial(allowed) || !activity.hasWindowFocus()) return
        val reservation = BalancedInterstitialRate.reserve(activity) ?: return
        try {
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdShowedFullScreenContent() {
                    BalancedInterstitialRate.displayed(activity, reservation)
                }
                override fun onAdDismissedFullScreenContent() = BalancedInterstitialRate.release(reservation)
                override fun onAdFailedToShowFullScreenContent(error: AdError) = BalancedInterstitialRate.release(reservation)
            }
            ad.show(activity)
        } catch (_: Exception) { BalancedInterstitialRate.release(reservation) }
    }

    fun close(){closed=true;clearReportInterstitial();detach();banner?.destroy();banner=null}
}
