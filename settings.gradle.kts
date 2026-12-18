// Maven Central answers CI runners with 429 (Too Many Requests) at busy times.
// Google's mirror of Maven Central serves the same files and is tried first;
// Gradle verifies the module metadata either way.
pluginManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralMirror" }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralMirror" }
        mavenCentral()
    }
}
rootProject.name = "CarLifeProtocolSDK"

// The protocol engine (plain JVM), the Android SDK and an example app.
include(":engine", ":sdk", ":example")
project(":engine").projectDir = file("CarLife-Phone-Lib")
