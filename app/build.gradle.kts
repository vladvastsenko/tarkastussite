plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("kapt")
}
android {
    namespace = "fi.vladi.tarkastussite"
    compileSdk = 36
    defaultConfig {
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
    implementation(project(":tep-core"))
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.core:core:1.15.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    kapt("androidx.room:room-compiler:2.7.2")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
}
