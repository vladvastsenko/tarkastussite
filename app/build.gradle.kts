plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("kapt")
}
val siteFirebase = providers.gradleProperty("siteFirebase").orNull == "true"
val siteCheckout = siteFirebase && providers.gradleProperty("sitePremiumCheckout").orNull == "true"
val siteTrialServer = siteFirebase && providers.gradleProperty("siteTrialServer").orNull == "true"
val siteProductionAdsValue = providers.gradleProperty("siteProductionAds").orNull
require(siteProductionAdsValue in listOf(null, "true", "false")) { "siteProductionAds must be true or false" }
val siteProductionAds = siteProductionAdsValue == "true"
val siteAdsAppId = providers.gradleProperty("siteAdMobAppId").orNull
val siteBannerId = providers.gradleProperty("siteBannerId").orNull
val siteTestPublisher = "3940256099942544"
val siteTestAppId = "ca-app-pub-$siteTestPublisher~3347511713"
val siteTestBannerId = "ca-app-pub-$siteTestPublisher/6300978111"
if (siteProductionAds) {
    require(siteFirebase) { "Production Site ads require siteFirebase=true" }
    val appPublisher = Regex("ca-app-pub-([0-9]{16})~[0-9]{10}").matchEntire(siteAdsAppId.orEmpty())?.groupValues?.get(1)
    val bannerPublisher = Regex("ca-app-pub-([0-9]{16})/[0-9]{10}").matchEntire(siteBannerId.orEmpty())?.groupValues?.get(1)
    require(appPublisher != null && appPublisher == bannerPublisher && appPublisher != siteTestPublisher) {
        "Production Site ads require the owner's non-test siteAdMobAppId and siteBannerId from the same AdMob publisher"
    }
} else {
    require(siteAdsAppId == null && siteBannerId == null) { "AdMob production IDs require siteProductionAds=true" }
}
if (siteFirebase) {
    require(file("google-services.json").isFile) { "Firebase configuration required for siteFirebase" }
    apply(plugin = "com.google.gms.google-services")
}
android {
    sourceSets.getByName("main") {
        java.srcDir(if (siteFirebase) "src/firebaseEnabled/java" else "src/localOnly/java")
        if (siteFirebase) manifest.srcFile("src/firebaseEnabled/AndroidManifest.xml")
    }
    namespace = "fi.vladi.tarkastussite"
    compileSdk = 36
    buildFeatures { buildConfig = true }
    buildTypes {
        create("developer") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            buildConfigField("boolean","SITE_DEVELOPER_TEST",(siteFirebase && !siteCheckout && !siteTrialServer).toString())
        }
    }
    for (variant in listOf("debug", "developer", "release")) {
        val isLive = variant == "release" && siteProductionAds
        val isTest = variant != "release" && siteFirebase
        buildTypes.getByName(variant).apply {
            buildConfigField("boolean", "SITE_ADS_ENABLED", (isLive || isTest).toString())
            buildConfigField("boolean", "SITE_PRODUCTION_ADS", isLive.toString())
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
        buildConfigField("boolean","SITE_CHECKOUT",siteCheckout.toString())
        buildConfigField("boolean","SITE_TRIAL_SERVER",siteTrialServer.toString())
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
    if (siteFirebase) {
        implementation(platform("com.google.firebase:firebase-bom:33.15.0"))
        implementation("com.google.firebase:firebase-auth")
        implementation("com.google.firebase:firebase-functions")
        implementation("com.google.firebase:firebase-appcheck-playintegrity")
        implementation("com.android.billingclient:billing:8.1.0")
        val adVariants = if (siteProductionAds) listOf("debug", "developer", "release") else listOf("debug", "developer")
        for (variant in adVariants) {
            add("${variant}Implementation", "com.google.android.gms:play-services-ads:24.7.0")
            add("${variant}Implementation", "com.google.android.ump:user-messaging-platform:3.2.0")
        }
        implementation("androidx.credentials:credentials:1.3.0")
        implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
        implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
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
