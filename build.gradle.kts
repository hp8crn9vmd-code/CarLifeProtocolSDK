plugins {
    id("com.android.application") version "8.7.3" apply false
    id("com.android.library") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.1.20" apply false
    id("org.jetbrains.kotlin.jvm") version "2.1.20" apply false
}

allprojects {
    // JitPack builds a tag with its own coordinates (com.github.<owner>.<repo>); everywhere else carlife.phone.
    val jitpack = System.getenv("JITPACK") == "true"
    group = if (jitpack) "${System.getenv("GROUP")}.${System.getenv("ARTIFACT")}" else "carlife.phone"
    version = if (jitpack) System.getenv("VERSION") else providers.gradleProperty("VERSION_NAME").get()
}
