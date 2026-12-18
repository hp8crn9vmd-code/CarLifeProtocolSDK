pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "CarLifeProtocolSDK"

// The protocol engine (plain JVM), the Android SDK and an example app.
include(":engine", ":sdk", ":example")
project(":engine").projectDir = file("CarLife-Phone-Lib")
