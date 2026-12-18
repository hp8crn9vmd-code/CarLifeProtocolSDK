import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-library`
    `maven-publish`
}

java {
    // Java 17 bytecode runs on desktop JVMs and in Android apps (D8 desugars it).
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
    withSourcesJar()
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        moduleName.set("carlife_original")
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    useJUnit()
    // The end-to-end tests drive the Python head unit emulator from tools/headunit-emulator when python3 exists.
    systemProperty("carlife.emulator.dir", layout.projectDirectory.dir("tools/headunit-emulator").asFile.absolutePath)
    testLogging {
        events("failed", "skipped")
        exceptionFormat = TestExceptionFormat.FULL
    }
}

publishing {
    publications {
        create<MavenPublication>("engine") {
            artifactId = "carlife-engine"
            from(components["java"])
            pom {
                name.set("CarLife protocol engine")
                description.set("Phone-side CarLife protocol engine for the JVM and Android")
                url.set("https://github.com/hp8crn9vmd-code/CarLifeProtocolSDK")
                licenses { license { name.set("GPL-3.0"); url.set("https://www.gnu.org/licenses/gpl-3.0.txt") } }
            }
        }
    }
    repositories { githubPackages(project) }
}

fun RepositoryHandler.githubPackages(project: Project) = maven {
    name = "GitHubPackages"
    url = project.uri("https://maven.pkg.github.com/hp8crn9vmd-code/CarLifeProtocolSDK")
    credentials {
        username = System.getenv("GITHUB_ACTOR")
        password = System.getenv("GITHUB_TOKEN")
    }
}
