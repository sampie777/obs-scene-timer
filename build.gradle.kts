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

val osName = System.getProperty("os.name").lowercase()
val osArch = System.getProperty("os.arch").lowercase()
val javacppPlatform = when {
    osName.contains("mac") -> if (osArch.contains("aarch64") || osArch.contains("arm64")) "macosx-arm64" else "macosx-x86_64"
    osName.contains("win") -> if (osArch.contains("64")) "windows-x86_64" else "windows-x86"
    osName.contains("linux") -> when {
        osArch.contains("aarch64") || osArch.contains("arm64") -> "linux-arm64"
        osArch.contains("arm") -> "linux-armhf"
        else -> "linux-x86_64"
    }
    else -> error("Unsupported OS for JavaCPP/FFmpeg: $osName ($osArch)")
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(libs.compose.material3)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.logback.classic)
    implementation(libs.jetty.websocket.server)
    implementation(libs.jetty.websocket.client)
    implementation(libs.gson)
    implementation(libs.obs.websocket.client) {
        exclude(group = "org.slf4j", module = "slf4j-simple")
    }
    implementation(libs.bytedeco.ffmpeg)
    implementation(variantOf(libs.bytedeco.ffmpeg) { classifier(javacppPlatform) })
    implementation(libs.bytedeco.javacpp)
    implementation(variantOf(libs.bytedeco.javacpp) { classifier(javacppPlatform) })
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

        buildTypes.release.proguard {
            configurationFiles.from(project.file("proguard-rules.pro"))
            obfuscate.set(false)
        }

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
