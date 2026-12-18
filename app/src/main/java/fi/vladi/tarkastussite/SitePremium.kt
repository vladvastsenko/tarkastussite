package fi.vladi.tarkastussite

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.android.billingclient.api.*
import org.json.JSONObject

/** Device-local Play subscription evidence. No account registration or app backend. */
internal class SitePremium(private val activity:Activity,private val online:()->Boolean,private val changed:()->Unit) {
    val enabled=BuildConfig.SITE_ONLINE_POLICY
    val checkoutEnabled=BuildConfig.SITE_CHECKOUT
    private val qa=DeveloperPremium.selection(activity.getSharedPreferences("site_qa_tier",0))
    private val cache=SitePlayCache(activity.applicationContext)
    private val main=Handler(Looper.getMainLooper())
    private var closed=false
    private var connecting=false
    private var querying=false
    private var rerun=false
    @Volatile private var verifiedInProcess:Long?=null
    private var managedPurchase=false
    private var inventoryKnown=!checkoutEnabled
    private val acknowledgementAttempts=mutableSetOf<String>()
    private var details:ProductDetails?=null
    private var offer:ProductDetails.SubscriptionOfferDetails?=null
    var pending=false
        private set
    val price get()=offer?.pricingPhases?.pricingPhaseList?.firstOrNull()?.formattedPrice
    val purchaseReady get()=checkoutEnabled && online() && !pending && !managedPurchase && details!=null && offer!=null
    val canManage get()=checkoutEnabled && managedPurchase
    private val client by lazy{
        BillingClient.newBuilder(activity.applicationContext)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .setListener{result,_ -> deliver{
                // Never grant from a purchase callback; use a full inventory query.
                if(result.responseCode in setOf(BillingClient.BillingResponseCode.OK,BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED))refresh()
            }}.build()
    }

    fun developerFree()=qa.free(BuildConfig.SITE_DEVELOPER_TEST)
    fun offlinePremium()=qa.premium(BuildConfig.SITE_DEVELOPER_TEST) || checkoutEnabled && verifiedPaidAccess()
    private fun verifiedPaidAccess()=cache.active() || online() && recentlyChecked()
    fun verifiedPaidForBadge()=SitePaidPremiumBadge.show(checkoutEnabled,BuildConfig.SITE_DEVELOPER_TEST,::verifiedPaidAccess)
    /** Paid Drive eligibility requires a freshly verified purchase; MainActivity checks trial access separately. */
    fun premium()=qa.premium(BuildConfig.SITE_DEVELOPER_TEST) || checkoutEnabled && online() && recentlyChecked()
    private fun recentlyChecked()=verifiedInProcess?.let{SystemClock.elapsedRealtime()-it in 0L..600_000L}==true
    fun adsAllowed()=inventoryKnown && !offlinePremium()
    fun setDeveloperFree(free:Boolean)=qa.select(BuildConfig.SITE_DEVELOPER_TEST,free)

    private fun deliver(action:()->Unit){ main.post{if(!closed)action()} }
    private fun queryOffer(){
        val product=QueryProductDetailsParams.Product.newBuilder()
            .setProductId(SITE_PREMIUM_PRODUCT).setProductType(BillingClient.ProductType.SUBS).build()
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build()){result,response->
            deliver{
                details=response.productDetailsList.firstOrNull{
                    result.responseCode==BillingClient.BillingResponseCode.OK && it.productId==SITE_PREMIUM_PRODUCT
                }
                offer=details?.subscriptionOfferDetails?.firstOrNull{it.basePlanId==SITE_PREMIUM_PLAN && it.offerId==null}
                changed()
            }
        }
    }

    fun refresh(){
        if(closed || !checkoutEnabled || !online())return
        if(querying || connecting){rerun=true;return}
        if(client.isReady){query();return}
        connecting=true
        client.startConnection(object:BillingClientStateListener{
            override fun onBillingSetupFinished(result:BillingResult)=deliver{
                connecting=false
                if(result.responseCode==BillingClient.BillingResponseCode.OK && online())query()
                else { rerun=false;changed() }
            }
            override fun onBillingServiceDisconnected()=Unit
        })
    }

    private fun query(){
        val requestAt=cache.stamp()
        querying=true
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS)
            .includeSuspendedSubscriptions(true).build()){result,purchases->deliver{
            querying=false
            if(result.responseCode==BillingClient.BillingResponseCode.OK && online()){
                inventoryKnown=true
                val matching=purchases.filter{SITE_PREMIUM_PRODUCT in it.products}
                pending=matching.any{it.purchaseState==Purchase.PurchaseState.PENDING}
                managedPurchase=matching.any{it.purchaseState==Purchase.PurchaseState.PURCHASED}
                val active=matching.sortedByDescending{it.isAcknowledged}.firstOrNull{
                    it.purchaseState==Purchase.PurchaseState.PURCHASED && !it.isSuspended &&
                        it.purchaseToken.isNotBlank() && validSignature(it)
                }
                if(active==null){
                    verifiedInProcess=null
                    cache.clear()
                }else if(active.isAcknowledged){
                    cache.verified(requestAt)
                    verifiedInProcess=SystemClock.elapsedRealtime()
                }else{
                    // Do not extend an existing offline lease before acknowledgement.
                    verifiedInProcess=null
                    if(acknowledgementAttempts.add(active.purchaseToken))client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(active.purchaseToken).build()){ack->
                        deliver{
                            if(ack.responseCode==BillingClient.BillingResponseCode.OK)refresh()
                            else acknowledgementAttempts.remove(active.purchaseToken)
                        }
                    }
                }
            }
            queryOffer()
            changed()
            if(rerun){rerun=false;refresh()}
        }}
    }

    private fun validSignature(purchase:Purchase):Boolean=runCatching{
        val record=JSONObject(purchase.originalJson)
        require(record.getString("packageName")==activity.packageName)
        PlayPurchaseSignature.verify(BuildConfig.SITE_PLAY_LICENSE_KEY,purchase.originalJson,purchase.signature)
    }.getOrDefault(false)

    fun buy(){
        val product=details ?: return
        val plan=offer ?: return
        if(!purchaseReady || !client.isReady)return
        val result=client.launchBillingFlow(activity,BillingFlowParams.newBuilder().setProductDetailsParamsList(
            listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(product).setOfferToken(plan.offerToken).build())
        ).build())
        if(result.responseCode==BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED)refresh()
        else if(result.responseCode!=BillingClient.BillingResponseCode.OK && result.responseCode!=BillingClient.BillingResponseCode.USER_CANCELED)changed()
    }

    fun manage():Intent=Intent(Intent.ACTION_VIEW,Uri.parse(
        "https://play.google.com/store/account/subscriptions?sku=$SITE_PREMIUM_PRODUCT&package="+activity.packageName))

    fun close(){ closed=true;main.removeCallbacksAndMessages(null);if(checkoutEnabled)client.endConnection() }
}
internal const val SITE_PREMIUM_PRODUCT="tarkastus_site_premium"
internal const val SITE_PREMIUM_PLAN="monthly"
