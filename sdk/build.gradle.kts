plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    `maven-publish`
}

// Keep Gradle output apart from sdk/build, which ./sdk/build.sh uses.
layout.buildDirectory.set(file("build/gradle"))

android {
    namespace = "carlife.phone.sdk"
    compileSdk = 35
    defaultConfig { minSdk = 29 }
    sourceSets["main"].apply {
        java.srcDirs("src")
        manifest.srcFile("gradle/AndroidManifest.xml")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        moduleName = "carlifepro_android"
    }
    publishing { singleVariant("release") { withSourcesJar() } }
}

dependencies {
    api(project(":engine"))
}

publishing {
    publications {
        create<MavenPublication>("sdk") {
            artifactId = "carlife-sdk"
            afterEvaluate { from(components["release"]) }
            pom {
                name.set("CarLife Android SDK")
                description.set("Projects an Android app's screen and audio to a CarLife head unit")
                url.set("https://github.com/hp8crn9vmd-code/CarLifeProtocolSDK")
                licenses { license { name.set("GPL-3.0"); url.set("https://www.gnu.org/licenses/gpl-3.0.txt") } }
            }
        }
    }
    repositories {
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/hp8crn9vmd-code/CarLifeProtocolSDK")
            credentials {
                username = System.getenv("GITHUB_ACTOR")
                password = System.getenv("GITHUB_TOKEN")
            }
        }
    }
}
