package nl.sajansen.obsscenetimer.obs

import com.google.gson.JsonObject
import io.obswebsocket.community.client.model.MediaState
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.mocks.GetInputSettingsResponseMock
import nl.sajansen.obsscenetimer.mocks.GetMediaInputStatusResponseMock
import nl.sajansen.obsscenetimer.mocks.GetSceneItemListResponseMock
import nl.sajansen.obsscenetimer.mocks.sceneItemMock
import nl.sajansen.obsscenetimer.objects.*
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.resetConfig
import kotlin.test.*

class ObsMediaSyncTest {

    private var fakeNowNanos = 100_000_000_000L

    @BeforeTest
    fun before() {
        resetConfig()
        ObsMediaSync.stop()
        OBSSceneTimer.stop()
        OBSSceneTimer.resetValue()
        OBSSceneTimer.setMaxTimerValue(0L)
        fakeNowNanos = 100_000_000_000L
        OBSSceneTimer.nanoTimeProvider = { fakeNowNanos }
        OBSState.scenes.clear()
        OBSState.currentScene = TScene("")
        OBSState.connectionStatus = OBSConnectionStatus.CONNECTED
        Notifications.clear()
        resetRequesters()
        AppState.refreshAll()
    }

    @AfterTest
    fun after() {
        ObsMediaSync.stop()
        OBSSceneTimer.stop()
        OBSSceneTimer.nanoTimeProvider = System::nanoTime
        resetRequesters()
    }

    private fun resetRequesters() {
        ObsMediaSync.mediaStatusRequester = { inputName, callback ->
            OBSClient.getController()?.getMediaInputStatus(inputName, callback)
        }
        ObsMediaSync.sceneItemListRequester = { sceneName, callback ->
            OBSClient.getController()?.getSceneItemList(sceneName, callback)
        }
        ObsMediaSync.inputSettingsRequester = { inputName, callback ->
            OBSClient.getController()?.getInputSettings(inputName, callback)
        }
    }

    @Test
    fun testRemoteObsLoadsSceneItemsAndSyncsDurationAndCursor() {
        Config.obsHost = "192.168.1.42"
        val scene = TScene("RemoteVideoScene")
        OBSState.scenes.add(scene)
        OBSState.currentScene = scene

        ObsMediaSync.sceneItemListRequester = { sceneName, callback ->
            assertEquals("RemoteVideoScene", sceneName)
            callback(
                GetSceneItemListResponseMock(
                    items = listOf(sceneItemMock(name = "RemoteVideo", kind = "ffmpeg_source", id = 7))
                )
            )
        }
        ObsMediaSync.inputSettingsRequester = { inputName, callback ->
            assertEquals("RemoteVideo", inputName)
            callback(
                GetInputSettingsResponseMock(
                    inputKind = "ffmpeg_source",
                    inputSettings = JsonObject().apply {
                        addProperty("local_file", "D:\\remote\\video.mp4")
                        addProperty("looping", false)
                    }
                )
            )
        }
        ObsMediaSync.mediaStatusRequester = { inputName, callback ->
            assertEquals("RemoteVideo", inputName)
            callback(
                GetMediaInputStatusResponseMock(
                    mediaStateValue = MediaState.PLAYING,
                    mediaDurationValue = 45_000L,
                    mediaCursorValue = 12_000L,
                )
            )
        }

        ObsMediaSync.onSceneChanged(scene)

        assertTrue(scene.sourcesAreLoaded)
        assertEquals(1, scene.sources.size)
        assertEquals(45, scene.sources[0].file?.duration)
        assertEquals(45L, OBSSceneTimer.getMaxTimerValue())
        assertEquals(12L, OBSSceneTimer.getValue())
        assertEquals(33L, OBSSceneTimer.getRemainingTime())
        assertFalse(OBSSceneTimer.isPaused())
        assertFalse(AppState.timerState.value.isLooping)
    }

    @Test
    fun testPauseResumeAndSeekSyncsCountdown() {
        val scene = TScene("VideoScene").apply {
            sourcesAreLoaded = true
            sources.add(
                TSource(
                    name = "Clip",
                    kind = "ffmpeg_source",
                    file = TVideoFile(name = "clip.mp4", duration = 60),
                    settingsLoaded = true,
                )
            )
        }
        OBSState.scenes.add(scene)
        OBSState.currentScene = scene
        OBSSceneTimer.setMaxTimerValue(60L)

        var currentStatus = GetMediaInputStatusResponseMock(
            mediaStateValue = MediaState.PLAYING,
            mediaDurationValue = 60_000L,
            mediaCursorValue = 5_000L,
        )
        ObsMediaSync.mediaStatusRequester = { _, callback -> callback(currentStatus) }

        ObsMediaSync.onSceneChanged(scene)
        assertEquals(5L, OBSSceneTimer.getValue())
        assertEquals(55L, OBSSceneTimer.getRemainingTime())
        assertFalse(OBSSceneTimer.isPaused())

        // Pause in OBS at 20s
        currentStatus = GetMediaInputStatusResponseMock(
            mediaStateValue = MediaState.PAUSED,
            mediaDurationValue = 60_000L,
            mediaCursorValue = 20_000L,
        )
        ObsMediaSync.onMediaInputActionTriggered("Clip", "OBS_WEBSOCKET_MEDIA_INPUT_ACTION_PAUSE")

        assertTrue(OBSSceneTimer.isPaused())
        assertTrue(AppState.timerState.value.isPaused)
        assertEquals(20L, OBSSceneTimer.getValue())
        assertEquals(40L, OBSSceneTimer.getRemainingTime())

        // Advancing wall clock while paused must NOT advance timer
        fakeNowNanos += 15_000_000_000L
        OBSSceneTimer.onTimerTick()
        assertEquals(20L, OBSSceneTimer.getValue())
        assertEquals(40L, OBSSceneTimer.getRemainingTime())

        // Seek while paused to 10s
        currentStatus = GetMediaInputStatusResponseMock(
            mediaStateValue = MediaState.PAUSED,
            mediaDurationValue = 60_000L,
            mediaCursorValue = 10_000L,
        )
        ObsMediaSync.queryMediaStatus("Clip", "VideoScene")
        assertEquals(10L, OBSSceneTimer.getValue())
        assertEquals(50L, OBSSceneTimer.getRemainingTime())
        assertTrue(OBSSceneTimer.isPaused())

        // Resume playback at 10s
        currentStatus = GetMediaInputStatusResponseMock(
            mediaStateValue = MediaState.PLAYING,
            mediaDurationValue = 60_000L,
            mediaCursorValue = 10_000L,
        )
        ObsMediaSync.onMediaInputActionTriggered("Clip", "OBS_WEBSOCKET_MEDIA_INPUT_ACTION_PLAY")
        assertFalse(OBSSceneTimer.isPaused())
        assertFalse(AppState.timerState.value.isPaused)
        assertEquals(10L, OBSSceneTimer.getValue())

        fakeNowNanos += 3_000_000_000L
        OBSSceneTimer.onTimerTick()
        assertEquals(13L, OBSSceneTimer.getValue())
        assertEquals(47L, OBSSceneTimer.getRemainingTime())
    }

    @Test
    fun testLoopingMediaResetsCountdownOnWrapAndPlaybackStarted() {
        val scene = TScene("LoopScene").apply {
            sourcesAreLoaded = true
            sources.add(
                TSource(
                    name = "LoopClip",
                    kind = "ffmpeg_source",
                    file = TVideoFile(name = "loop.mp4", duration = 10),
                    settingsLoaded = true,
                    isLooping = true,
                )
            )
        }
        OBSState.scenes.add(scene)
        OBSState.currentScene = scene
        OBSSceneTimer.setMaxTimerValue(10L)

        var currentStatus = GetMediaInputStatusResponseMock(
            mediaStateValue = MediaState.PLAYING,
            mediaDurationValue = 10_000L,
            mediaCursorValue = 9_000L,
        )
        ObsMediaSync.mediaStatusRequester = { _, callback -> callback(currentStatus) }

        ObsMediaSync.onSceneChanged(scene)
        assertEquals(9L, OBSSceneTimer.getValue())
        assertEquals(1L, OBSSceneTimer.getRemainingTime())
        assertTrue(AppState.timerState.value.isLooping)

        // Media loops back to 100ms
        currentStatus = GetMediaInputStatusResponseMock(
            mediaStateValue = MediaState.PLAYING,
            mediaDurationValue = 10_000L,
            mediaCursorValue = 100L,
        )
        ObsMediaSync.onMediaInputPlaybackStarted("LoopClip")

        assertEquals(0L, OBSSceneTimer.getValue())
        assertEquals(10L, OBSSceneTimer.getRemainingTime())
        assertFalse(OBSSceneTimer.isPaused())
    }

    @Test
    fun testMediaPlaybackEndedFreezesAtDurationEvenWhenCursorIsNull() {
        val scene = TScene("EndedScene").apply {
            sourcesAreLoaded = true
            sources.add(
                TSource(
                    name = "Outro",
                    kind = "ffmpeg_source",
                    file = TVideoFile(name = "outro.mp4", duration = 30),
                    settingsLoaded = true,
                    isLooping = false,
                )
            )
        }
        OBSState.scenes.add(scene)
        OBSState.currentScene = scene
        OBSSceneTimer.setMaxTimerValue(30L)

        var currentStatus = GetMediaInputStatusResponseMock(
            mediaStateValue = MediaState.PLAYING,
            mediaDurationValue = 30_000L,
            mediaCursorValue = 28_000L,
        )
        ObsMediaSync.mediaStatusRequester = { _, callback -> callback(currentStatus) }

        ObsMediaSync.onSceneChanged(scene)
        assertEquals(28L, OBSSceneTimer.getValue())

        // Playback ends and OBS clears mediaDuration & mediaCursor
        currentStatus = GetMediaInputStatusResponseMock(
            mediaStateValue = MediaState.ENDED,
            mediaDurationValue = null,
            mediaCursorValue = null,
        )
        ObsMediaSync.onMediaInputPlaybackEnded("Outro")

        assertEquals(30L, OBSSceneTimer.getValue())
        assertEquals(0L, OBSSceneTimer.getRemainingTime())
        assertEquals(TimerState.EXCEEDED, OBSSceneTimer.getTimerState())
        assertTrue(OBSSceneTimer.isPaused())
    }

    @Test
    fun testMultipleSourcesPrioritizePlayingOverStoppedAndManualLimitIsPreserved() {
        val scene = TScene("MultiSource", timeLimit = 25).apply {
            sourcesAreLoaded = true
            sources.add(TSource(name = "StoppedClip", kind = "ffmpeg_source", settingsLoaded = true))
            sources.add(TSource(name = "PlayingClip", kind = "ffmpeg_source", settingsLoaded = true))
        }
        OBSState.scenes.add(scene)
        OBSState.currentScene = scene
        OBSSceneTimer.setMaxTimerValue(25L)

        ObsMediaSync.mediaStatusRequester = { inputName, callback ->
            when (inputName) {
                "StoppedClip" -> callback(GetMediaInputStatusResponseMock(MediaState.STOPPED, 10_000L, 0L))
                "PlayingClip" -> callback(GetMediaInputStatusResponseMock(MediaState.PLAYING, 60_000L, 15_000L))
            }
        }

        ObsMediaSync.onSceneChanged(scene)

        // Manual scene timeLimit (25s) is preserved even though PlayingClip is 60s
        assertEquals(25L, OBSSceneTimer.getMaxTimerValue())
        assertEquals(15L, OBSSceneTimer.getValue())
        assertEquals(10L, OBSSceneTimer.getRemainingTime())
        assertFalse(OBSSceneTimer.isPaused())
    }

    @Test
    fun testLocalMultiItemSummedVlcPlaylistPreservesDurationAndPausesWithoutResettingCursor() {
        Config.obsHost = "localhost"
        Config.sumVlcPlaylistSourceLengths = true
        val scene = TScene("VlcScene").apply {
            sourcesAreLoaded = true
            sources.add(
                TSource(
                    name = "VLC",
                    kind = "vlc_source",
                    file = TVideoFile(name = "a.mp4", duration = 50),
                    playlist = TPlayList(listOf(TVideoFile("a.mp4", 20), TVideoFile("b.mp4", 30))),
                    settingsLoaded = true,
                )
            )
        }
        OBSState.scenes.add(scene)
        OBSState.currentScene = scene
        OBSSceneTimer.setMaxTimerValue(50L)
        OBSSceneTimer.reset()
        fakeNowNanos += 22_000_000_000L
        OBSSceneTimer.onTimerTick()

        // Track 2 reports duration=30s and cursor=2s; summed duration (50s) and elapsed (22s) must be preserved
        ObsMediaSync.mediaStatusRequester = { _, callback ->
            callback(GetMediaInputStatusResponseMock(MediaState.PLAYING, 30_000L, 2_000L))
        }
        ObsMediaSync.onSceneSourcesLoaded(scene)

        assertEquals(50, scene.sources[0].file?.duration)
        assertEquals(50L, OBSSceneTimer.getMaxTimerValue())
        assertEquals(22L, OBSSceneTimer.getValue())
    }

    @Test
    fun testStaleResponseFromPreviousSceneIsIgnored() {
        val sceneA = TScene("SceneA").apply {
            sourcesAreLoaded = true
            sources.add(TSource(name = "VideoA", kind = "ffmpeg_source", settingsLoaded = true))
        }
        val sceneB = TScene("SceneB").apply {
            sourcesAreLoaded = true
        }
        OBSState.scenes.addAll(listOf(sceneA, sceneB))
        OBSState.currentScene = sceneA

        var deferredCallback: ((io.obswebsocket.community.client.message.response.mediainputs.GetMediaInputStatusResponse) -> Unit)? = null
        ObsMediaSync.mediaStatusRequester = { _, callback -> deferredCallback = callback }

        ObsMediaSync.onSceneChanged(sceneA)

        // Switch to SceneB before SceneA's response arrives
        OBSState.currentScene = sceneB
        OBSSceneTimer.reset()
        ObsMediaSync.onSceneChanged(sceneB)

        deferredCallback?.invoke(GetMediaInputStatusResponseMock(MediaState.PLAYING, 99_000L, 42_000L))

        assertEquals(0L, OBSSceneTimer.getValue())
        assertEquals(0L, OBSSceneTimer.getMaxTimerValue())
    }

    @Test
    fun testInputNameChangedAndInputRemovedUpdatesSceneSources() {
        val scene = TScene("Scene1").apply {
            sourcesAreLoaded = true
            sources.add(TSource(name = "OldVideo", kind = "ffmpeg_source", settingsLoaded = true))
        }
        OBSState.scenes.add(scene)
        OBSState.currentScene = scene

        ObsMediaSync.mediaStatusRequester = { inputName, callback ->
            assertEquals("NewVideo", inputName)
            callback(GetMediaInputStatusResponseMock(MediaState.PLAYING, 15_000L, 3_000L))
        }

        ObsMediaSync.onInputNameChanged("OldVideo", "NewVideo")
        assertEquals("NewVideo", scene.sources[0].name)
        assertEquals(3L, OBSSceneTimer.getValue())

        ObsMediaSync.onInputRemoved("NewVideo")
        assertTrue(scene.sources.isEmpty())
        assertEquals(0L, OBSSceneTimer.getMaxTimerValue())
    }

    @Test
    fun testLiveMediaSyncDisabledDoesNotQueryObs() {
        Config.liveMediaSyncEnabled = false
        val scene = TScene("VideoScene").apply {
            sourcesAreLoaded = true
            sources.add(TSource(name = "Clip", kind = "ffmpeg_source", settingsLoaded = true))
        }
        OBSState.scenes.add(scene)
        OBSState.currentScene = scene

        var queried = false
        ObsMediaSync.mediaStatusRequester = { _, _ -> queried = true }

        ObsMediaSync.onSceneChanged(scene)
        ObsMediaSync.onMediaInputPlaybackStarted("Clip")

        assertFalse(queried)
    }

    @Test
    fun testPollTickSyncsForwardAndBackwardSeekWhilePlaying() {
        val scene = TScene("SeekScene").apply {
            sourcesAreLoaded = true
            sources.add(
                TSource(
                    name = "Clip",
                    kind = "ffmpeg_source",
                    file = TVideoFile(name = "clip.mp4", duration = 60),
                    settingsLoaded = true,
                )
            )
        }
        OBSState.scenes.add(scene)
        OBSState.currentScene = scene
        OBSSceneTimer.setMaxTimerValue(60L)

        var currentStatus = GetMediaInputStatusResponseMock(
            mediaStateValue = MediaState.PLAYING,
            mediaDurationValue = 60_000L,
            mediaCursorValue = 5_000L,
        )
        ObsMediaSync.mediaStatusRequester = { _, callback -> callback(currentStatus) }

        ObsMediaSync.onSceneChanged(scene)
        val gen = ObsMediaSync.currentPollGeneration()
        assertEquals(5L, OBSSceneTimer.getValue())

        // Forward seek in OBS from 5s to 28s detected on next pollTick
        currentStatus = GetMediaInputStatusResponseMock(
            mediaStateValue = MediaState.PLAYING,
            mediaDurationValue = 60_000L,
            mediaCursorValue = 28_000L,
        )
        ObsMediaSync.pollTick("SeekScene", gen)
        assertEquals(28L, OBSSceneTimer.getValue())
        assertEquals(32L, OBSSceneTimer.getRemainingTime())
        assertFalse(OBSSceneTimer.isPaused())

        // Backward seek in OBS from 28s back to 12s detected on next pollTick
        currentStatus = GetMediaInputStatusResponseMock(
            mediaStateValue = MediaState.PLAYING,
            mediaDurationValue = 60_000L,
            mediaCursorValue = 12_000L,
        )
        ObsMediaSync.pollTick("SeekScene", gen)
        assertEquals(12L, OBSSceneTimer.getValue())
        assertEquals(48L, OBSSceneTimer.getRemainingTime())
        assertFalse(OBSSceneTimer.isPaused())
    }

    @Test
    fun testPlayActionResumesImmediatelyAndPollTickSurvivesRequesterExceptions() {
        val scene = TScene("ResumeScene").apply {
            sourcesAreLoaded = true
            sources.add(
                TSource(
                    name = "Clip",
                    kind = "ffmpeg_source",
                    file = TVideoFile(name = "clip.mp4", duration = 60),
                    settingsLoaded = true,
                )
            )
        }
        OBSState.scenes.add(scene)
        OBSState.currentScene = scene
        OBSSceneTimer.setMaxTimerValue(60L)

        var shouldThrow = false
        var currentStatus = GetMediaInputStatusResponseMock(
            mediaStateValue = MediaState.PLAYING,
            mediaDurationValue = 60_000L,
            mediaCursorValue = 10_000L,
        )
        ObsMediaSync.mediaStatusRequester = { _, callback ->
            if (shouldThrow) throw IllegalStateException("Transient network error")
            callback(currentStatus)
        }

        ObsMediaSync.onSceneChanged(scene)
        val gen = ObsMediaSync.currentPollGeneration()

        // Pause at 15s
        currentStatus = GetMediaInputStatusResponseMock(MediaState.PAUSED, 60_000L, 15_000L)
        ObsMediaSync.onMediaInputActionTriggered("Clip", "OBS_WEBSOCKET_MEDIA_INPUT_ACTION_PAUSE")
        assertTrue(OBSSceneTimer.isPaused())

        // Even if status request throws transiently during PLAY action, resume() still unpauses immediately
        shouldThrow = true
        ObsMediaSync.onMediaInputActionTriggered("Clip", "OBS_WEBSOCKET_MEDIA_INPUT_ACTION_PLAY")
        assertFalse(OBSSceneTimer.isPaused())

        // pollTick catches transient error without crashing
        ObsMediaSync.pollTick("ResumeScene", gen)

        // Recovery on subsequent pollTick
        shouldThrow = false
        currentStatus = GetMediaInputStatusResponseMock(MediaState.PLAYING, 60_000L, 18_000L)
        ObsMediaSync.pollTick("ResumeScene", gen)
        assertEquals(18L, OBSSceneTimer.getValue())
        assertFalse(OBSSceneTimer.isPaused())
    }
}
