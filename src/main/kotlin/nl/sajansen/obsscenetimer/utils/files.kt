package nl.sajansen.obsscenetimer.utils

import nl.sajansen.obsscenetimer.ApplicationInfo
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.global.avformat.*
import org.bytedeco.ffmpeg.global.avutil.AV_NOPTS_VALUE
import org.bytedeco.javacpp.PointerPointer
import org.slf4j.LoggerFactory
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

private val logger = LoggerFactory.getLogger("utils.files")

fun getAppDataDirectory(
    osName: String = System.getProperty("os.name").orEmpty(),
    userHome: String = System.getProperty("user.home"),
    appDataEnv: String? = System.getenv("APPDATA"),
    xdgConfigHomeEnv: String? = System.getenv("XDG_CONFIG_HOME"),
): File {
    val normalizedOs = osName.lowercase(Locale.getDefault())
    return when {
        normalizedOs.contains("mac") -> {
            File(userHome).resolve("Library").resolve("Application Support").resolve(ApplicationInfo.name)
        }

        normalizedOs.contains("win") -> {
            val baseDir = appDataEnv?.takeIf { it.isNotBlank() }?.let(::File)
                ?: File(userHome).resolve("AppData").resolve("Roaming")
            baseDir.resolve(ApplicationInfo.name)
        }

        else -> {
            val baseDir = xdgConfigHomeEnv?.takeIf { it.isNotBlank() }?.let(::File)
                ?: File(userHome).resolve(".config")
            baseDir.resolve(ApplicationInfo.artifactId)
        }
    }
}

fun getReadableFileSize(file: File): String {
    return when {
        file.length() > 1024 * 1024 -> {
            val fileSize = file.length().toDouble() / (1024 * 1024)
            String.format("%.2f MB", fileSize)
        }

        file.length() > 1024 -> {
            val fileSize = file.length().toDouble() / 1024
            String.format("%.2f kB", fileSize)
        }

        else -> {
            String.format("%d bytes", file.length())
        }
    }
}

fun getFileNameWithoutExtension(file: File): String {
    return file.name.substring(0, file.name.lastIndexOf('.'))
}

fun getFileExtension(file: File): String {
    return file.name.substring(file.name.lastIndexOf('.') + 1)
}

fun getVideoLengthOrZeroForFile(filename: String): Int {
    return try {
        logger.info("Trying to get video length for: $filename")
        getVideoLength(filename).toInt()
    } catch (t: Throwable) {
        logger.error("Failed to get video length for '$filename': ${t.message}")
        Rollbar.error(t, "Failed to get video length for '$filename'")
        t.printStackTrace()
        0
    }
}

/**
 * Returns video length in seconds, or 0 if file not found
 *
 * @param filename
 * @return
 */
fun getVideoLength(filename: String): Long {
    val file = File(filename)
    if (!file.exists()) {
        logger.warn("File does not exists: $filename")
        return 0
    }

    logger.info("Getting duration of: $filename")

    val fmtCtx = AVFormatContext(null)
    try {
        val openRet = avformat_open_input(fmtCtx, filename, null, null)
        if (openRet < 0) {
            throw RuntimeException("Failed to open media file '$filename': error $openRet")
        }

        val infoRet = avformat_find_stream_info(fmtCtx, null as PointerPointer<*>?)
        if (infoRet < 0) {
            throw RuntimeException("Failed to find stream info for '$filename': error $infoRet")
        }

        val rawDuration = fmtCtx.duration()
        val duration = if (rawDuration != AV_NOPTS_VALUE) {
            TimeUnit.MICROSECONDS.toSeconds(rawDuration)
        } else {
            0L
        }
        logger.info("Duration is: $duration for $filename")

        return duration
    } finally {
        if (!fmtCtx.isNull) {
            avformat_close_input(fmtCtx)
        }
    }
}