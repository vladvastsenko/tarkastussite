package fi.vladi.tarkastussite

internal fun balancedInterstitialIntervalAllows(latestAge: Long?, previousAge: Long?): Boolean =
    (latestAge == null || latestAge >= 10 * 60_000L) &&
        (previousAge == null || previousAge >= 30 * 60_000L)
