package fi.vladi.tarkastussite

internal object SitePaidPremiumBadge {
    val GOLD = 0xffa8750a.toInt()

    // Trial and developer access are separate from proven Play purchase evidence.
    fun show(checkoutEnabled:Boolean,developerBuild:Boolean,verifiedPurchase:()->Boolean): Boolean =
        checkoutEnabled && !developerBuild && verifiedPurchase()

    fun tint(paid:Boolean): Int = if(paid) GOLD else SiteSuiteStyle.ACCENT
}
