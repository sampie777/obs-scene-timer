import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

group = "nl.sajansen"
version = "2.2.0-SNAPSHOT"

val appName = "OBS Scene Timer"
val appAuthor = "Samuel-Anton Jansen"
val appUrl = "https://github.com/sampie777/obs-scene-timer"
val latestVersionsUrl = "https://api.github.com/repos/sampie777/obs-scene-timer/releases/latest"
val updatesInfoUrl = "https://obsproject.com/forum/resources/obs-scene-timer.920/updates"
val downloadsUrl = "https://github.com/sampie777/obs-scene-timer/releases"
val donationUrl = "https://www.buymeacoffee.com/sajansen"

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.logback.classic)
    implementation(libs.jetty.websocket.server)
    implementation(libs.jetty.websocket.client)
    implementation(libs.gson)
    implementation(libs.obs.websocket.client) {
        exclude(group = "org.slf4j", module = "slf4j-simple")
    }
    implementation(libs.bytedeco.ffmpeg.platform)
    implementation(libs.bridj)
    implementation(libs.rollbar.java)

    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.mockito.core)
    testImplementation(libs.junit)
    testImplementation(libs.compose.ui.test.junit4)
}

tasks.processResources {
    val props = mapOf(
        "project" to mapOf(
            "version" to project.version.toString(),
            "artifactId" to rootProject.name,
            "name" to appName,
            "url" to appUrl,
        ),
        "author" to appAuthor,
        "latestVersionsUrl" to latestVersionsUrl,
        "updatesInfoUrl" to updatesInfoUrl,
        "downloadsUrl" to downloadsUrl,
        "donationUrl" to donationUrl,
    )

    inputs.properties(props)
    filesMatching("**/application.properties") {
        expand(props)
    }
}

compose.desktop {
    application {
        mainClass = "nl.sajansen.obsscenetimer.ApplicationKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Deb)
            packageName = appName
            packageVersion = project.version.toString().substringBefore("-")
            description = appName
            copyright = "© $appAuthor"
            vendor = "SAJansen"

            modules("jdk.unsupported", "java.management")

            windows {
                iconFile.set(project.file("src/main/resources/nl/sajansen/obsscenetimer/icon.ico"))
                menuGroup = appName
                upgradeUuid = "9B7E7E6E-4D1F-4B5D-9E6A-2A4E8F5B1C01"
            }
            macOS {
                iconFile.set(project.file("src/main/resources/nl/sajansen/obsscenetimer/icon.icns"))
                bundleID = "nl.sajansen.obsscenetimer"
            }
            linux {
                iconFile.set(project.file("src/main/resources/nl/sajansen/obsscenetimer/icon-512.png"))
            }
        }
    }
}

tasks.withType<JavaExec>().configureEach {
    if (System.getProperty("os.name").lowercase().contains("mac")) {
        jvmArgs("-Xdock:icon=${project.file("src/main/resources/nl/sajansen/obsscenetimer/icon-512.png").absolutePath}")
    }
}
