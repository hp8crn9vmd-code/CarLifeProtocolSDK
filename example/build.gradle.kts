import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The head-unit authentication key is injected at build time, never committed: CI passes the repository secret MY
// as CARLIFE_HU_AUTH_KEY. It is stored Base64-encoded in BuildConfig and installed with HuAuth.configure at start.
// Anyone holding the APK can extract it; fetch it from your own server instead if that matters for your app.
val authKey: String = System.getenv("CARLIFE_HU_AUTH_KEY")?.trim().orEmpty()
val authKeyField = Base64.getEncoder().encodeToString(authKey.toByteArray())

android {
    namespace = "carlife.example"
    compileSdk = 35
    defaultConfig {
        applicationId = "carlife.example"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = providers.gradleProperty("VERSION_NAME").get()
        buildConfigField("String", "HU_AUTH_KEY_BASE64", "\"$authKeyField\"")
    }
    buildFeatures { buildConfig = true }
    buildTypes {
        release {
            // The SDK needs no keep rules; R8 shrinks and obfuscates it with the app.
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Signed with the debug key so CI can install it; use your own signing config for a store build.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(project(":sdk"))
}
