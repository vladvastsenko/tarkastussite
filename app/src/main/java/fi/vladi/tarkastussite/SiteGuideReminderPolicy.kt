package fi.vladi.tarkastussite

internal fun shouldOfferSiteGuide(
    homeReady: Boolean, foreground: Boolean, showing: Boolean, alreadyHandled: Boolean, suppressed: Boolean
): Boolean = homeReady && foreground && !showing && !alreadyHandled && !suppressed
