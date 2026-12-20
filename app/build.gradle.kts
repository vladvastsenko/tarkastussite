import java.security.KeyFactory
import java.security.interfaces.RSAPublicKey
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("kapt")
}
val siteCheckout = providers.gradleProperty("sitePremiumCheckout").orNull == "true"
val sitePlayLicenseKey = providers.gradleProperty("sitePlayLicenseKey").orNull.orEmpty()
val siteQaAds = providers.gradleProperty("siteQaAds").orNull == "true"
val siteTrialUiTest = providers.gradleProperty("siteTrialUiTest").orNull == "true"
val siteReviewUiTest = providers.gradleProperty("siteReviewUiTest").orNull == "true"
val siteReviewCodeSha256 = providers.gradleProperty("siteReviewCodeSha256")
    .orElse(providers.environmentVariable("SITE_REVIEW_CODE_SHA256")).orNull.orEmpty()
val siteReviewFixtureHash = "f117d1854c48facbd5bcda5d91baba528248b2baa3a465c6987cec0d519531d0"
require(siteReviewCodeSha256.isEmpty() || siteReviewCodeSha256.matches(Regex("[0-9a-f]{64}")) &&
        siteReviewCodeSha256 != siteReviewFixtureHash) { "Invalid production Site review configuration" }
require(!siteReviewUiTest || !siteCheckout && !siteQaAds && siteReviewCodeSha256.isEmpty()) {
    "Site review UI test must not include checkout, ads or production review credentials"
}
require(!siteTrialUiTest || !siteCheckout && !siteQaAds) { "Trial UI instrumentation must not enable billing or ads" }
if (siteCheckout) {
    require(runCatching {
        val key=KeyFactory.getInstance("RSA").generatePublic(
            X509EncodedKeySpec(Base64.getDecoder().decode(sitePlayLicenseKey)))
        (key as RSAPublicKey).modulus.bitLength() >= 2048
    }.getOrDefault(false)) { "Site Play checkout requires the app's public RSA licensing key (sitePlayLicenseKey)" }
}
require(!siteQaAds || !siteCheckout) { "Private ad tests cannot enable checkout" }
val siteProductionAdsValue = providers.gradleProperty("siteProductionAds").orNull
require(siteProductionAdsValue in listOf(null, "true", "false")) { "siteProductionAds must be true or false" }
val siteProductionAds = siteProductionAdsValue == "true"
val siteAdsAppId = providers.gradleProperty("siteAdMobAppId").orNull
val siteBannerId = providers.gradleProperty("siteBannerId").orNull
val siteInterstitialId = providers.gradleProperty("siteInterstitialId").orNull
val siteTestPublisher = "3940256099942544"
val siteTestAppId = "ca-app-pub-$siteTestPublisher~3347511713"
val siteTestBannerId = "ca-app-pub-$siteTestPublisher/6300978111"
if (siteProductionAds) {
    val appPublisher = Regex("ca-app-pub-([0-9]{16})~[0-9]{10}").matchEntire(siteAdsAppId.orEmpty())?.groupValues?.get(1)
    val bannerPublisher = Regex("ca-app-pub-([0-9]{16})/[0-9]{10}").matchEntire(siteBannerId.orEmpty())?.groupValues?.get(1)
    val interstitialPublisher = Regex("ca-app-pub-([0-9]{16})/[0-9]{10}").matchEntire(siteInterstitialId.orEmpty())?.groupValues?.get(1)
    require(appPublisher != null && appPublisher == bannerPublisher && appPublisher == interstitialPublisher &&
        appPublisher != siteTestPublisher && siteBannerId != siteInterstitialId) {
        "Production Site ads require non-test app ID and distinct banner/interstitial IDs from the same publisher"
    }
} else {
    require(siteAdsAppId == null && siteBannerId == null && siteInterstitialId == null) { "AdMob production IDs require siteProductionAds=true" }
}
android {
    namespace = "fi.vladi.tarkastussite"
    compileSdk = 36
    buildFeatures { buildConfig = true }
    buildTypes {
        create("developer") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            buildConfigField("boolean","SITE_DEVELOPER_TEST",(!siteCheckout).toString())
        }
    }
    for (variant in listOf("debug", "developer", "release")) {
        val isLive = variant == "release" && siteProductionAds
        val isTest = !siteCheckout && (variant == "developer" || variant == "debug" && siteQaAds)
        buildTypes.getByName(variant).apply {
            buildConfigField("boolean", "SITE_CHECKOUT", (variant == "release" && siteCheckout).toString())
            val reviewConfig = when {
                variant == "release" && siteCheckout -> siteReviewCodeSha256
                variant == "debug" && siteReviewUiTest -> siteReviewFixtureHash
                else -> ""
            }
            buildConfigField("String","SITE_REVIEW_CODE_SHA256", "\"$reviewConfig\"")
            buildConfigField("boolean", "SITE_TRIAL_UI_TEST", (variant == "debug" && siteTrialUiTest).toString())
            buildConfigField("boolean", "SITE_ONLINE_POLICY", (variant != "debug" || siteQaAds || siteTrialUiTest).toString())
            buildConfigField("String", "SITE_PLAY_LICENSE_KEY", "\"${if (variant == "release" && siteCheckout) sitePlayLicenseKey else ""}\"")
            buildConfigField("boolean", "SITE_ADS_ENABLED", (isLive || isTest).toString())
            buildConfigField("boolean", "SITE_PRODUCTION_ADS", isLive.toString())
            buildConfigField("String", "SITE_INTERSTITIAL_ID", "\"${if (isLive) requireNotNull(siteInterstitialId) else ""}\"")
            if (isLive || isTest) {
                val banner = if (isLive) requireNotNull(siteBannerId) else siteTestBannerId
                buildConfigField("String", "SITE_BANNER_ID", "\"$banner\"")
                manifestPlaceholders["siteAdMobAppId"] = if (isLive) requireNotNull(siteAdsAppId) else siteTestAppId
            }
        }
        sourceSets.getByName(variant).apply {
            java.srcDir(if (isLive || isTest) "src/adsEnabled/java" else "src/adsDisabled/java")
            if (isLive || isTest) manifest.srcFile("src/adsEnabled/AndroidManifest.xml")
        }
    }
    defaultConfig {
        buildConfigField("boolean","SITE_DEVELOPER_TEST","false")
        applicationId = "fi.vladi.tarkastussite"
        minSdk = 26
        targetSdk = 36
        versionCode = providers.gradleProperty("siteVersionCode").orNull?.toInt() ?: 1
        versionName = providers.gradleProperty("siteVersionName").orNull ?: "0.1.0"
        if (providers.gradleProperty("siteArm64").orNull == "true") {
            ndk { abiFilters.add("arm64-v8a") }
        }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
kapt { arguments { arg("room.schemaLocation", "$projectDir/schemas") } }
dependencies {
    implementation("com.android.billingclient:billing:8.1.0")
    val adVariants = buildList {
        if (!siteCheckout) add("developer")
        if (siteQaAds) add("debug")
        if (siteProductionAds) add("release")
    }
    for (variant in adVariants) {
        add("${variant}Implementation", "com.google.android.gms:play-services-ads:24.7.0")
        add("${variant}Implementation", "com.google.android.ump:user-messaging-platform:3.2.0")
    }
    implementation(project(":tep-core"))
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.core:core:1.15.0")
    implementation("androidx.activity:activity:1.10.1") // Platform Back dispatch on Android 13+
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    kapt("androidx.room:room-compiler:2.7.2")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
}
