package fi.vladi.tarkastussite

internal object SiteAdEligibility {
    /** Do not infer the tier of a signed-in or unavailable production account without verification. */
    fun withoutBackend(developer:Boolean, production:Boolean, status:AccountStatus):Boolean =
        developer && !status.signedIn || production && status.available && !status.signedIn
}
