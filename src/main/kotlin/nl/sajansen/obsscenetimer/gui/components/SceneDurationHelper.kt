package nl.sajansen.obsscenetimer.gui.components

import getTimeAsClock
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.TScene
import nl.sajansen.obsscenetimer.objects.notifications.NotificationSeverity
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import org.slf4j.LoggerFactory
import java.text.DateFormat
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.*

object SceneDurationHelper {
    private val logger = LoggerFactory.getLogger(SceneDurationHelper::class.java.name)

    private val patterns = arrayOf(
        "HH:mm:ss",
        "H:mm:ss",
        "mm:ss",
        "m:ss",
        "ss",
        "s",
    )

    fun formatDuration(scene: TScene): String {
        return getTimeAsClock(scene.getFinalTimeLimit().toLong(), looseFormat = true)
    }

    fun parseDurationSeconds(text: String): Int? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return null
        }

        trimmed.toIntOrNull()?.let { plainNumber ->
            return plainNumber
        }

        for (pattern in patterns) {
            val formatter = SimpleDateFormat(pattern) as DateFormat
            formatter.timeZone = TimeZone.getTimeZone("UTC")
            formatter.isLenient = true

            val date = try {
                formatter.parse(trimmed)
            } catch (_: ParseException) {
                continue
            } catch (t: Throwable) {
                logger.warn("Failed to parse duration input: '$trimmed'", t)
                Notifications.add(
                    "Failed to parse duration input: '$trimmed'. Error: ${t.localizedMessage}",
                    "Scene Duration",
                    severity = NotificationSeverity.WARNING,
                )
                continue
            }

            return (date.time / 1000L).toInt()
        }

        logger.warn("No input formatters matched text: '$trimmed'")
        return null
    }

    fun applyInputText(scene: TScene, text: String): Boolean {
        if (text.isEmpty() || text == formatDuration(scene)) {
            return false
        }

        val seconds = parseDurationSeconds(text) ?: return false
        logger.info("Setting new scene time limit to: $seconds (parsed from: $text)")
        setNewTime(scene, seconds)
        return true
    }

    fun stepTimeLimit(scene: TScene, deltaSeconds: Int) {
        val currentLimit = scene.timeLimit ?: scene.getFinalTimeLimit()
        setNewTime(scene, currentLimit + deltaSeconds)
    }

    fun setNewTime(scene: TScene, value: Int?) {
        scene.timeLimit = value

        if (value != null && value < 0) {
            scene.resetTimeLimit()
        }

        AppState.onSceneTimeLimitUpdated(scene)
        Config.save()
    }

    fun resetToAutoCalculated(scene: TScene) {
        scene.resetTimeLimit()
        AppState.onSceneTimeLimitUpdated(scene)
        Config.save()
    }
}
