package fi.vladi.tarkastussite

import android.content.Context
import com.android.billingclient.api.*

/** Queries Play only. Purchase callbacks never grant an entitlement locally. */
internal class SiteBilling(context: Context, onPurchases: (BillingResult, List<Purchase>) -> Unit) {
    private val client = BillingClient.newBuilder(context.applicationContext)
        .setListener { result, purchases -> onPurchases(result, purchases.orEmpty()) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    fun connect(onResult: (BillingResult) -> Unit) {
        if(client.isReady){onResult(BillingResult.newBuilder().setResponseCode(BillingClient.BillingResponseCode.OK).build());return}
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) = onResult(result)
            override fun onBillingServiceDisconnected() = Unit
        })
    }

    fun queryPurchases(onResult: (BillingResult, List<Purchase>) -> Unit) {
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS).includeSuspendedSubscriptions(true).build()) { result, purchases ->
            onResult(result, purchases.filter { SITE_PREMIUM_PRODUCT in it.products })
        }
    }

    fun queryOffer(onResult: (BillingResult, ProductDetails?, ProductDetails.SubscriptionOfferDetails?) -> Unit) {
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(SITE_PREMIUM_PRODUCT).setProductType(BillingClient.ProductType.SUBS).build()
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build()) { result, response ->
            val details = response.productDetailsList.firstOrNull { it.productId == SITE_PREMIUM_PRODUCT }
            val offer = details?.subscriptionOfferDetails?.firstOrNull {
                it.basePlanId == SITE_PREMIUM_PLAN && it.offerId == null
            }
            onResult(result, details, offer)
        }
    }

    // Caller must have a verified backend configured before enabling checkout.
    fun launchPurchase(activity: android.app.Activity, details: ProductDetails,
        offer: ProductDetails.SubscriptionOfferDetails, accountHash: String): BillingResult {
        require(details.productId == SITE_PREMIUM_PRODUCT && offer.basePlanId == SITE_PREMIUM_PLAN)
        require(accountHash.matches(Regex("[a-f0-9]{64}")))
        return client.launchBillingFlow(activity, BillingFlowParams.newBuilder()
            .setObfuscatedAccountId(accountHash)
            .setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(details).setOfferToken(offer.offerToken).build())).build())
    }

    fun close() = client.endConnection()
}

internal const val SITE_PREMIUM_PRODUCT = "tarkastus_site_premium"
internal const val SITE_PREMIUM_PLAN = "monthly"
