package nl.sajansen.obsscenetimer.objects

import getTimeAsClock
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.notifications.NotificationSeverity
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.obs.ObsSceneProcessor
import nl.sajansen.obsscenetimer.remotesync.objects.TimerMessage
import org.slf4j.LoggerFactory
import java.util.*
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max

class SceneTimerTask : TimerTask() {
    override fun run() {
        OBSSceneTimer.increase()
        AppState.refreshTimer()
    }
}

object OBSSceneTimer {
    private val logger = LoggerFactory.getLogger(OBSSceneTimer::class.java.name)

    private var timerValue = 0L
    @Volatile
    private var maxTimerValue = 0L
    private var startTimeNanos: Long? = null
    private var lastNotifiedSeconds = 0L
    private var timerGeneration = 0L
    private var paused = false
    private var autoAdvanceTriggered = false

    internal var nanoTimeProvider: () -> Long = System::nanoTime

    private val executor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "OBSSceneTimer").apply {
            isDaemon = true
        }
    }
    private var scheduledTask: ScheduledFuture<*>? = null

    private const val timerIntervalSecond = 1000L
    private const val NANOS_PER_SECOND = 1_000_000_000L
    private const val MIN_RESCHEDULE_DELAY_NANOS = 1_000_000L
    internal const val MEDIA_DRIFT_THRESHOLD_MS = 700L

    var timerMessage: TimerMessage? = null

    fun reset() {
        logger.info("Resetting timer")
        if (Config.remoteSyncClientEnabled) {
            logger.warn("Can't reset Scene Timer because Client mode is enabled")
            Notifications.add(
                "Can't restart Timer while in client mode",
                "Timer",
                severity = NotificationSeverity.WARNING,
            )
            return
        }

        synchronized(this) {
            stopLocked()
            resetValueLocked()

            val now = nanoTimeProvider()
            val startNanos = now + calculateStartOffsetNanos()
            startTimeNanos = startNanos
            lastNotifiedSeconds = 0L

            val firstTargetNanos = startNanos + NANOS_PER_SECOND
            val initialDelayNanos = max(0L, firstTargetNanos - now)
            val generation = timerGeneration
            scheduledTask = executor.schedule(
                { onTimerTick(generation) },
                initialDelayNanos,
                TimeUnit.NANOSECONDS
            )
        }
    }

    fun resetValue() {
        logger.info("Resetting timer value")
        synchronized(this) {
            resetValueLocked()
        }
    }

    fun stop(): Boolean {
        try {
            logger.info("Trying to cancel timer")
            synchronized(this) {
                stopLocked()
            }
            logger.info("Timer canceled")
            return true
        } catch (e: Exception) {
            logger.error("Error occurred during canceling timer: ${e.localizedMessage}")
            e.printStackTrace()
        }
        return false
    }

    fun isPaused(): Boolean = synchronized(this) { paused }

    fun getElapsedMillis(): Long {
        if (Config.remoteSyncClientEnabled) {
            return (timerMessage?.elapsedTimeRaw ?: 0L) * 1000L
        }
        return synchronized(this) {
            startTimeNanos?.let {
                max(0L, TimeUnit.NANOSECONDS.toMillis(nanoTimeProvider() - it))
            } ?: (timerValue * 1000L)
        }
    }

    fun syncToMedia(cursorMillis: Long, isPlaying: Boolean, forceResync: Boolean = false) {
        if (Config.remoteSyncClientEnabled) return

        val clampedCursorMs = max(0L, cursorMillis)
        val cursorSeconds = clampedCursorMs / 1000L

        var shouldAutoAdvance = false
        val shouldNotify = synchronized(this) {
            val now = nanoTimeProvider()
            if (isPlaying) {
                val currentStart = startTimeNanos
                val currentElapsedMs = currentStart?.let {
                    max(0L, TimeUnit.NANOSECONDS.toMillis(now - it))
                }
                val driftMs = currentElapsedMs?.let { abs(it - clampedCursorMs) } ?: Long.MAX_VALUE
                val wasPaused = paused
                val needsReanchor = forceResync || wasPaused || currentStart == null || driftMs >= MEDIA_DRIFT_THRESHOLD_MS

                if (!needsReanchor) {
                    shouldAutoAdvance = consumeAutoAdvanceIfReachedLocked(cursorSeconds)
                    return@synchronized false
                }

                timerGeneration++
                scheduledTask?.cancel(false)
                scheduledTask = null

                paused = false
                val newStartNanos = now - TimeUnit.MILLISECONDS.toNanos(clampedCursorMs)
                startTimeNanos = newStartNanos
                timerValue = cursorSeconds
                val changed = wasPaused || (cursorSeconds != lastNotifiedSeconds)
                lastNotifiedSeconds = cursorSeconds

                if (maxTimerValue > 0L && cursorSeconds < maxTimerValue) {
                    autoAdvanceTriggered = false
                }
                shouldAutoAdvance = consumeAutoAdvanceIfReachedLocked(cursorSeconds)
                scheduleNextTick(timerGeneration, newStartNanos, cursorSeconds, now)
                changed
            } else {
                val wasRunning = startTimeNanos != null
                val wasPaused = paused
                val valueChanged = cursorSeconds != timerValue || cursorSeconds != lastNotifiedSeconds

                timerGeneration++
                scheduledTask?.cancel(false)
                scheduledTask = null
                startTimeNanos = null
                timerValue = cursorSeconds
                lastNotifiedSeconds = cursorSeconds
                paused = true

                if (maxTimerValue > 0L && cursorSeconds < maxTimerValue) {
                    autoAdvanceTriggered = false
                }
                shouldAutoAdvance = consumeAutoAdvanceIfReachedLocked(cursorSeconds)
                wasRunning || !wasPaused || valueChanged
            }
        }

        if (shouldNotify) {
            AppState.refreshTimer()
        }
        if (shouldAutoAdvance) {
            ObsSceneProcessor.autoAdvanceToNextSceneIfEnabled()
        }
    }

    fun resume() {
        val currentMs = synchronized(this) {
            if (!paused && startTimeNanos != null) return
            timerValue * 1000L
        }
        syncToMedia(cursorMillis = currentMs, isPlaying = true, forceResync = true)
    }

    fun increase() {
        val shouldAutoAdvance = synchronized(this) {
            val startNanos = startTimeNanos
            val elapsed = if (startNanos == null) {
                timerValue++
                timerValue
            } else {
                val shiftedStart = startNanos - NANOS_PER_SECOND
                startTimeNanos = shiftedStart
                calculateElapsedSeconds(shiftedStart).also {
                    timerValue = it
                    lastNotifiedSeconds = it
                }
            }
            consumeAutoAdvanceIfReachedLocked(elapsed)
        }

        if (shouldAutoAdvance) {
            ObsSceneProcessor.autoAdvanceToNextSceneIfEnabled()
        }
    }

    internal fun onTimerTick(expectedGeneration: Long? = null) {
        var shouldAutoAdvance = false
        val shouldNotify = synchronized(this) {
            if (expectedGeneration != null && expectedGeneration != timerGeneration) {
                return
            }
            val startNanos = startTimeNanos ?: return

            val now = nanoTimeProvider()
            val elapsedSeconds = calculateElapsedSeconds(startNanos, now)
            timerValue = elapsedSeconds

            val notify = elapsedSeconds != lastNotifiedSeconds
            if (notify) {
                lastNotifiedSeconds = elapsedSeconds
            }

            shouldAutoAdvance = consumeAutoAdvanceIfReachedLocked(elapsedSeconds)

            if (expectedGeneration != null) {
                scheduleNextTick(expectedGeneration, startNanos, elapsedSeconds, now)
            }
            notify
        }

        if (shouldNotify) {
            AppState.refreshTimer()
        }
        if (shouldAutoAdvance) {
            ObsSceneProcessor.autoAdvanceToNextSceneIfEnabled()
        }
    }

    fun getValue(): Long {
        if (Config.remoteSyncClientEnabled) {
            return timerMessage?.elapsedTimeRaw ?: 0
        }
        return synchronized(this) {
            startTimeNanos?.let { calculateElapsedSeconds(it) } ?: timerValue
        }
    }

    private fun stopLocked() {
        timerGeneration++
        scheduledTask?.cancel(false)
        scheduledTask = null
        startTimeNanos?.let {
            timerValue = calculateElapsedSeconds(it)
        }
        startTimeNanos = null
        paused = false
    }

    fun resetAutoAdvance() {
        synchronized(this) {
            autoAdvanceTriggered = false
        }
    }

    private fun consumeAutoAdvanceIfReachedLocked(elapsedSeconds: Long): Boolean {
        if (Config.remoteSyncClientEnabled || maxTimerValue <= 0L) {
            return false
        }
        if (elapsedSeconds < maxTimerValue || autoAdvanceTriggered) {
            return false
        }
        autoAdvanceTriggered = true
        return true
    }

    private fun resetValueLocked() {
        timerValue = 0L
        lastNotifiedSeconds = 0L
        paused = false
        autoAdvanceTriggered = false
        if (startTimeNanos != null) {
            startTimeNanos = nanoTimeProvider() + calculateStartOffsetNanos()
        }
    }

    private fun calculateStartOffsetNanos(): Long {
        val startOffsetMillis = max(0L, timerIntervalSecond + Config.timerStartDelay) - timerIntervalSecond
        return TimeUnit.MILLISECONDS.toNanos(startOffsetMillis)
    }

    private fun calculateElapsedSeconds(startNanos: Long, nowNanos: Long = nanoTimeProvider()): Long {
        return max(0L, (nowNanos - startNanos) / NANOS_PER_SECOND)
    }

    private fun scheduleNextTick(
        generation: Long,
        startNanos: Long,
        currentElapsedSeconds: Long,
        nowNanos: Long,
    ) {
        val nextTargetNanos = startNanos + (currentElapsedSeconds + 1L) * NANOS_PER_SECOND
        val delayNanos = max(MIN_RESCHEDULE_DELAY_NANOS, nextTargetNanos - nowNanos)
        scheduledTask = executor.schedule(
            { onTimerTick(generation) },
            delayNanos,
            TimeUnit.NANOSECONDS
        )
    }

    fun getRemainingTime(): Long {
        if (Config.remoteSyncClientEnabled) {
            return timerMessage?.remainingTimeRaw ?: 0
        }
        return getMaxTimerValue() - getValue()
    }

    fun getTimerAsClock(): String {
        return getTimeAsClock(getValue())
    }

    fun setMaxTimerValue(value: Long) {
        synchronized(this) {
            maxTimerValue = value
            val currentElapsed = startTimeNanos?.let { calculateElapsedSeconds(it) } ?: timerValue
            if (value <= 0L || currentElapsed < value) {
                autoAdvanceTriggered = false
            }
        }
    }

    fun getMaxTimerValue(): Long {
        if (Config.remoteSyncClientEnabled) {
            return timerMessage?.maximumTime ?: 0
        }
        return maxTimerValue
    }

    fun getTimerState(): TimerState {
        if (Config.remoteSyncClientEnabled) {
            return timerMessage?.timerState ?: TimerState.NEUTRAL
        }

        if (getMaxTimerValue() == 0L) {
            return TimerState.NEUTRAL
        }

        if (getValue() >= getMaxTimerValue()) {
            return TimerState.EXCEEDED

        } else if (getMaxTimerValue() >= Config.largeMinLimitForLimitApproaching
            && getValue() + Config.largeTimeDifferenceForLimitApproaching >= getMaxTimerValue()
        ) {
            return TimerState.APPROACHING

        } else if (getMaxTimerValue() < Config.largeMinLimitForLimitApproaching
            && getMaxTimerValue() >= Config.smallMinLimitForLimitApproaching
            && getValue() + Config.smallTimeDifferenceForLimitApproaching >= getMaxTimerValue()
        ) {
            return TimerState.APPROACHING

        } else {
            return TimerState.NEUTRAL
        }
    }
}