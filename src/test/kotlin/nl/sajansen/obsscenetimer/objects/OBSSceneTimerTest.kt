package nl.sajansen.obsscenetimer.objects

import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.config.PropertyLoader
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.obs.OBSClient
import nl.sajansen.obsscenetimer.obs.OBSConnectionStatus
import nl.sajansen.obsscenetimer.obs.OBSState
import nl.sajansen.obsscenetimer.resetConfig
import java.nio.file.Files
import kotlin.test.*

class OBSSceneTimerTest {

    @BeforeTest
    fun before() {
        resetConfig()
        Notifications.clear()
        OBSSceneTimer.stop()
        OBSSceneTimer.resetValue()
        OBSSceneTimer.setMaxTimerValue(0)
        OBSSceneTimer.nanoTimeProvider = System::nanoTime
        OBSClient.stop(false)
        OBSState.scenes.clear()
        OBSState.currentScene = TScene("")
        OBSState.connectionStatus = OBSConnectionStatus.UNKNOWN
        OBSClient.sceneSwitcher = null
    }

    @AfterTest
    fun after() {
        OBSSceneTimer.stop()
        OBSSceneTimer.nanoTimeProvider = System::nanoTime
        OBSClient.sceneSwitcher = null
    }

    @Test
    fun testResetTimerValue() {
        // Given
        OBSSceneTimer.increase()
        OBSSceneTimer.increase()

        assertNotEquals(0, OBSSceneTimer.getValue())

        // When
        OBSSceneTimer.resetValue()

        // Then
        assertEquals(0, OBSSceneTimer.getValue())
    }

    @Test
    fun testIncreaseTimer() {
        // Given
        val valueBefore = OBSSceneTimer.getValue()

        // When
        OBSSceneTimer.increase()

        // Then
        assertEquals(valueBefore + 1, OBSSceneTimer.getValue())
    }

    @Test
    fun setAndGetMaxTimerValue() {
        val maxTimerValue = 100L

        OBSSceneTimer.setMaxTimerValue(0)
        assertNotEquals(maxTimerValue, OBSSceneTimer.getMaxTimerValue())

        OBSSceneTimer.setMaxTimerValue(maxTimerValue)
        assertEquals(maxTimerValue, OBSSceneTimer.getMaxTimerValue())
    }

    @Test
    fun testResetTimerWhenRunning() {
        OBSSceneTimer.reset()
        OBSSceneTimer.increase()
        assertEquals(1, OBSSceneTimer.getValue())

        OBSSceneTimer.reset()
        assertEquals(0, OBSSceneTimer.getValue())
    }

    @Test
    fun testStopTimerWhenRunning() {
        OBSSceneTimer.reset()

        assertTrue(OBSSceneTimer.stop())
    }

    @Test
    fun testCantResetTimerWhenInRemoteSyncClientMode() {
        Config.remoteSyncClientEnabled = true
        OBSSceneTimer.reset()

        assertEquals(1, Notifications.unreadNotifications)
        assertEquals("Can't restart Timer while in client mode", Notifications.list[0].message)
    }

    @Test
    fun testGetTimerState() {
        Config.remoteSyncClientEnabled = false
        Config.smallMinLimitForLimitApproaching = 0
        Config.smallTimeDifferenceForLimitApproaching = 1
        Config.largeMinLimitForLimitApproaching = 100
        OBSSceneTimer.setMaxTimerValue(3)

        OBSSceneTimer.increase()   // 1
        assertEquals(TimerState.NEUTRAL, OBSSceneTimer.getTimerState())

        OBSSceneTimer.increase()   // 2
        assertEquals(TimerState.APPROACHING, OBSSceneTimer.getTimerState())

        OBSSceneTimer.increase()   // 3
        assertEquals(TimerState.EXCEEDED, OBSSceneTimer.getTimerState())
    }

    @Test
    fun testSceneTimerTaskDoesNotSaveConfig() {
        val originalFile = PropertyLoader.getPropertiesFile()
        val originalWriteToFile = PropertyLoader.writeToFile
        val tempDir = Files.createTempDirectory("obs-scene-timer-tick-test-").toFile()
        try {
            val targetFile = tempDir.resolve("obs-scene-timer.properties")
            PropertyLoader.setPropertiesFileForTest(targetFile)
            PropertyLoader.writeToFile = true
            Config.obsHost = "initial-host"
            Config.save()

            Config.obsHost = "unsaved-host"
            val valueBefore = OBSSceneTimer.getValue()

            SceneTimerTask().run()

            assertEquals(valueBefore + 1, OBSSceneTimer.getValue())
            assertEquals("initial-host", PropertyLoader.getUserProperties().getProperty("obsHost"))
            assertFalse(targetFile.readText().contains("unsaved-host"))
        } finally {
            PropertyLoader.setPropertiesFileForTest(originalFile)
            PropertyLoader.writeToFile = originalWriteToFile
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testMonotonicNanoTimeTrackingAcrossPausesAndStop() {
        var fakeNowNanos = 10_000_000_000L
        OBSSceneTimer.nanoTimeProvider = { fakeNowNanos }
        Config.timerStartDelay = -300L

        OBSSceneTimer.reset()
        assertEquals(0L, OBSSceneTimer.getValue())

        // At +700ms (with -300ms start delay), elapsed reaches 1s
        fakeNowNanos += 700_000_000L
        OBSSceneTimer.onTimerTick()
        assertEquals(1L, OBSSceneTimer.getValue())

        // Simulate a 60.5s OS sleep / GC pause without intermediate ticks
        fakeNowNanos += 60_500_000_000L
        OBSSceneTimer.onTimerTick()
        assertEquals(61L, OBSSceneTimer.getValue())

        // Stop freezes the elapsed time even if monotonic clock continues advancing
        assertTrue(OBSSceneTimer.stop())
        fakeNowNanos += 10_000_000_000L
        assertEquals(61L, OBSSceneTimer.getValue())
    }

    @Test
    fun testPositiveTimerStartDelayWithMonotonicTracking() {
        var fakeNowNanos = 5_000_000_000L
        OBSSceneTimer.nanoTimeProvider = { fakeNowNanos }
        Config.timerStartDelay = 2000L

        OBSSceneTimer.reset()
        assertEquals(0L, OBSSceneTimer.getValue())

        fakeNowNanos += 2_999_000_000L
        OBSSceneTimer.onTimerTick()
        assertEquals(0L, OBSSceneTimer.getValue())

        fakeNowNanos += 1_000_000L
        OBSSceneTimer.onTimerTick()
        assertEquals(1L, OBSSceneTimer.getValue())
    }

    @Test
    fun testSyncToMediaDriftPauseResumeAndLoop() {
        var fakeNowNanos = 10_000_000_000L
        OBSSceneTimer.nanoTimeProvider = { fakeNowNanos }

        // Initial sync while playing at 5.0s
        OBSSceneTimer.syncToMedia(cursorMillis = 5_000L, isPlaying = true, forceResync = true)
        assertEquals(5L, OBSSceneTimer.getValue())
        assertFalse(OBSSceneTimer.isPaused())

        // Advance 2s locally -> 7s
        fakeNowNanos += 2_000_000_000L
        assertEquals(7L, OBSSceneTimer.getValue())

        // Small network drift (200ms) without forceResync does not jitter local clock
        OBSSceneTimer.syncToMedia(cursorMillis = 6_800L, isPlaying = true, forceResync = false)
        assertEquals(7L, OBSSceneTimer.getValue())

        // Large seek / drift (>= 700ms) snaps immediately
        OBSSceneTimer.syncToMedia(cursorMillis = 20_000L, isPlaying = true, forceResync = false)
        assertEquals(20L, OBSSceneTimer.getValue())

        // Pause freezes timer even as monotonic clock advances
        OBSSceneTimer.syncToMedia(cursorMillis = 22_000L, isPlaying = false)
        assertTrue(OBSSceneTimer.isPaused())
        assertEquals(22L, OBSSceneTimer.getValue())
        fakeNowNanos += 10_000_000_000L
        assertEquals(22L, OBSSceneTimer.getValue())

        // Resume continues from cursor
        OBSSceneTimer.syncToMedia(cursorMillis = 22_000L, isPlaying = true)
        assertFalse(OBSSceneTimer.isPaused())
        fakeNowNanos += 3_000_000_000L
        assertEquals(25L, OBSSceneTimer.getValue())

        // Loop back to 0s resets cursor
        OBSSceneTimer.syncToMedia(cursorMillis = 150L, isPlaying = true, forceResync = true)
        assertEquals(0L, OBSSceneTimer.getValue())
    }

    @Test
    fun testAutoAdvanceTriggersOnceWhenCountdownReachesZeroAndResetsOnTimerReset() {
        var fakeNowNanos = 10_000_000_000L
        OBSSceneTimer.nanoTimeProvider = { fakeNowNanos }
        Config.timerStartDelay = 0L

        val scene1 = TScene("Scene 1", timeLimit = 5).apply { autoAdvanceToNextScene = true }
        val scene2 = TScene("Scene 2", timeLimit = 10)
        OBSState.scenes.addAll(listOf(scene1, scene2))
        OBSState.currentScene = scene1
        OBSState.connectionStatus = OBSConnectionStatus.CONNECTED

        val switchedTo = mutableListOf<String>()
        OBSClient.sceneSwitcher = { switchedTo.add(it) }

        OBSSceneTimer.reset()
        OBSSceneTimer.setMaxTimerValue(5)

        fakeNowNanos += 4_000_000_000L
        OBSSceneTimer.onTimerTick()
        assertTrue(switchedTo.isEmpty())

        fakeNowNanos += 1_000_000_000L
        OBSSceneTimer.onTimerTick()
        assertEquals(listOf("Scene 2"), switchedTo)

        // Subsequent ticks on the same countdown do not trigger again
        fakeNowNanos += 2_000_000_000L
        OBSSceneTimer.onTimerTick()
        assertEquals(listOf("Scene 2"), switchedTo)

        // Extending limit allows triggering again at the new limit
        OBSSceneTimer.setMaxTimerValue(10)
        fakeNowNanos += 3_000_000_000L
        OBSSceneTimer.onTimerTick()
        assertEquals(listOf("Scene 2", "Scene 2"), switchedTo)

        // Resetting timer resets the trigger state
        OBSSceneTimer.reset()
        OBSSceneTimer.setMaxTimerValue(5)
        fakeNowNanos += 5_000_000_000L
        OBSSceneTimer.onTimerTick()
        assertEquals(listOf("Scene 2", "Scene 2", "Scene 2"), switchedTo)
    }

    @Test
    fun testAutoAdvanceDoesNotTriggerWhenMaxTimerValueIsZero() {
        var fakeNowNanos = 10_000_000_000L
        OBSSceneTimer.nanoTimeProvider = { fakeNowNanos }
        Config.timerStartDelay = 0L

        val scene1 = TScene("Scene 1", timeLimit = 0).apply { autoAdvanceToNextScene = true }
        val scene2 = TScene("Scene 2", timeLimit = 10)
        OBSState.scenes.addAll(listOf(scene1, scene2))
        OBSState.currentScene = scene1
        OBSState.connectionStatus = OBSConnectionStatus.CONNECTED

        val switchedTo = mutableListOf<String>()
        OBSClient.sceneSwitcher = { switchedTo.add(it) }

        OBSSceneTimer.reset()
        OBSSceneTimer.setMaxTimerValue(0)
        fakeNowNanos += 5_000_000_000L
        OBSSceneTimer.onTimerTick()

        assertTrue(switchedTo.isEmpty())
    }

    @Test
    fun testAutoAdvanceTriggersWhenSyncToMediaReachesMaxDuration() {
        val scene1 = TScene("Scene 1", timeLimit = 10).apply { autoAdvanceToNextScene = true }
        val scene2 = TScene("Scene 2", timeLimit = 10)
        OBSState.scenes.addAll(listOf(scene1, scene2))
        OBSState.currentScene = scene1
        OBSState.connectionStatus = OBSConnectionStatus.CONNECTED

        val switchedTo = mutableListOf<String>()
        OBSClient.sceneSwitcher = { switchedTo.add(it) }

        OBSSceneTimer.setMaxTimerValue(10)
        OBSSceneTimer.syncToMedia(cursorMillis = 5_000L, isPlaying = true, forceResync = true)
        assertTrue(switchedTo.isEmpty())

        OBSSceneTimer.syncToMedia(cursorMillis = 10_000L, isPlaying = false, forceResync = true)
        assertEquals(listOf("Scene 2"), switchedTo)
    }
}