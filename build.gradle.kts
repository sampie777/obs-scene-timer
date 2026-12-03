import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.compose.desktop.application.tasks.AbstractProguardTask
import java.nio.file.Files
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

group = "nl.sajansen"
version = "2.3.0-SNAPSHOT"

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

sourceSets {
    main {
        resources {
            srcDir("static")
        }
    }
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
    implementation(libs.jna)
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

val macSigningIdentity = providers.environmentVariable("APPLE_SIGNING_IDENTITY")
    .orElse(providers.gradleProperty("compose.desktop.mac.signing.identity"))
    .orNull
    ?.takeIf { it.isNotBlank() }

val macCodesignIdentity = macSigningIdentity?.let { identity ->
    if (identity.startsWith("Developer ID Application:") ||
        identity.startsWith("Apple Distribution:") ||
        identity.startsWith("Apple Development:")
    ) {
        identity
    } else {
        "Developer ID Application: $identity"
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
                entitlementsFile.set(project.file("macos/entitlements.plist"))
                runtimeEntitlementsFile.set(project.file("macos/entitlements.plist"))

                if (macSigningIdentity != null) {
                    signing {
                        sign.set(true)
                        identity.set(macSigningIdentity)
                    }
                }
            }
            linux {
                iconFile.set(project.file("src/main/resources/nl/sajansen/obsscenetimer/icon-512.png"))
            }
        }
    }
}

tasks.withType<AbstractProguardTask>().configureEach {
    val identityForSigning = if (osName.contains("mac")) macCodesignIdentity else null
    inputs.property("macSigningEnabled", identityForSigning != null)
    if (identityForSigning == null) return@configureEach

    doLast {
        outputs.files.asFileTree.matching { include("**/*.jar") }.forEach { jarFile ->
            val nativeEntries = ZipFile(jarFile).use { zip ->
                val header = ByteArray(8)
                zip.entries().asSequence()
                    .filter { entry ->
                        if (entry.isDirectory || entry.name.endsWith(".class", ignoreCase = true)) {
                            return@filter false
                        }
                        val len = zip.getInputStream(entry).use { input ->
                            var read = 0
                            while (read < header.size) {
                                val n = input.read(header, read, header.size - read)
                                if (n < 0) break
                                read += n
                            }
                            read
                        }
                        if (len < 4) return@filter false
                        val magic = ((header[0].toInt() and 0xFF) shl 24) or
                            ((header[1].toInt() and 0xFF) shl 16) or
                            ((header[2].toInt() and 0xFF) shl 8) or
                            (header[3].toInt() and 0xFF)
                        when (magic) {
                            0xFEEDFACE.toInt(),
                            0xCEFAEDFE.toInt(),
                            0xFEEDFACF.toInt(),
                            0xCFFAEDFE.toInt(),
                            0xBEBAFECA.toInt(),
                            0xCAFEBABF.toInt(),
                            0xBFBAFECA.toInt() -> true
                            0xCAFEBABE.toInt() -> {
                                if (len < 8) return@filter false
                                val nfatArch = ((header[4].toInt() and 0xFF) shl 24) or
                                    ((header[5].toInt() and 0xFF) shl 16) or
                                    ((header[6].toInt() and 0xFF) shl 8) or
                                    (header[7].toInt() and 0xFF)
                                nfatArch in 1..20
                            }
                            else -> false
                        }
                    }
                    .map { it.name }
                    .toList()
            }
            if (nativeEntries.isEmpty()) return@forEach

            val tempDir = Files.createTempDirectory("macos-jar-sign-").toFile()
            try {
                ZipFile(jarFile).use { zip ->
                    for (entryName in nativeEntries) {
                        val outFile = tempDir.resolve(entryName)
                        outFile.parentFile.mkdirs()
                        zip.getInputStream(zip.getEntry(entryName)).use { input ->
                            outFile.outputStream().use { output -> input.copyTo(output) }
                        }

                        val codesignProc = ProcessBuilder(
                            "codesign",
                            "--force",
                            "--timestamp",
                            "--options",
                            "runtime",
                            "--sign",
                            identityForSigning,
                            outFile.absolutePath,
                        ).redirectErrorStream(true).start()
                        val codesignOutput = codesignProc.inputStream.bufferedReader().readText()
                        if (codesignProc.waitFor() != 0) {
                            error("Failed to codesign '$entryName' in '${jarFile.name}': $codesignOutput")
                        }
                    }
                }

                val jarCommand = mutableListOf("jar", "uf", jarFile.absolutePath).apply { addAll(nativeEntries) }
                val jarProc = ProcessBuilder(jarCommand)
                    .directory(tempDir)
                    .redirectErrorStream(true)
                    .start()
                val jarOutput = jarProc.inputStream.bufferedReader().readText()
                if (jarProc.waitFor() != 0) {
                    error("Failed to repack signed natives into '${jarFile.name}': $jarOutput")
                }
            } finally {
                tempDir.deleteRecursively()
            }
        }
    }
}

tasks.withType<JavaExec>().configureEach {
    if (System.getProperty("os.name").lowercase().contains("mac")) {
        jvmArgs("-Xdock:icon=${project.file("src/main/resources/nl/sajansen/obsscenetimer/icon-512.png").absolutePath}")
    }
}
