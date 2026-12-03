package nl.sajansen.obsscenetimer.obs

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import io.obswebsocket.community.client.model.Scene
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.mocks.GetInputSettingsResponseMock
import nl.sajansen.obsscenetimer.mocks.SceneMock
import nl.sajansen.obsscenetimer.objects.*
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.resetConfig
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.*

class ObsSceneProcessorTest {

    @BeforeTest
    fun before() {
        resetConfig()
        ObsMediaSync.stop()
        OBSSceneTimer.stop()
        OBSSceneTimer.resetValue()
        OBSClient.stop(false)
        OBSState.currentScene = TScene("")
        OBSState.scenes.clear()
        OBSState.connectionStatus = OBSConnectionStatus.UNKNOWN
        OBSClient.sceneSwitcher = null
        Notifications.clear()
        AppState.refreshAll()
    }

    @AfterTest
    fun after() {
        OBSClient.sceneSwitcher = null
    }

    @Test
    fun testProcessNewScene() {
        OBSSceneTimer.increase()   // 1
        assertEquals(1, OBSSceneTimer.getValue())

        // When
        ObsSceneProcessor.processNewScene("scene1")

        assertEquals("scene1", OBSState.currentScene.name)
        assertEquals("scene1", AppState.scenesState.value.currentSceneName)
        assertEquals(0, OBSSceneTimer.getValue())
        assertEquals(0, AppState.timerState.value.elapsedSeconds)
    }

    @Test
    fun `test processing OBS scenes for non localhost processes only scene names`() {
        OBSState.clientActivityStatus = OBSClientStatus.LOADING_SCENES
        Config.obsHost = "somewhereNotLocalhost"

        val scenes = ArrayList<Scene>()
        scenes.add(SceneMock("Scene 1"))
        scenes.add(SceneMock("Scene 2", 0))
        scenes.add(SceneMock("Scene 3"))

        // When
        ObsSceneProcessor.processOBSScenesToOBSStateScenes(scenes)

        assertEquals(3, OBSState.scenes.size)
        assertEquals(3, AppState.scenesState.value.scenes.size)
        assertNull(OBSState.clientActivityStatus)
        assertNull(AppState.statusState.value.obsClientActivityStatus)

        assertEquals("Scene 1", OBSState.scenes[0].name)
        assertEquals(0, OBSState.scenes[0].sources.size)
        assertEquals(0, OBSState.scenes[1].sources.size)
        assertEquals("Scene 3", OBSState.scenes[2].name)
        assertEquals(0, OBSState.scenes[2].sources.size)
    }

    @Test
    fun testAutoCalculateSceneLimitsBySourcesPreventsSourceLoading() {
        Config.autoCalculateSceneLimitsBySources = false
        val scenes = ArrayList<Scene>()
        scenes.add(SceneMock("Scene 1"))
        scenes.add(SceneMock("Scene 2"))
        scenes.add(SceneMock("Scene 3"))

        // When
        ObsSceneProcessor.processOBSScenesToOBSStateScenes(scenes)

        assertEquals(0, OBSState.scenes[0].sources.size)
        assertEquals(0, OBSState.scenes[1].sources.size)
        assertEquals(0, OBSState.scenes[2].sources.size)
    }

    @Test
    fun testAutoCalculateSceneLimitsBySourcesPreventsSourceSettingsLoading() {
        Config.autoCalculateSceneLimitsBySources = false
        Config.obsHost = "123.123.123.123"

        assertFalse(ObsSceneProcessor.loadSourceSettingsForScene(TScene()))
    }

    @Test
    fun testGetSourceLengthForMediaSourceWithValidSource() {
        val filename =
            File(javaClass.classLoader.getResource("nl/sajansen/obsscenetimer/video2seconds.mkv")!!.file).absolutePath
        val source = TSource(name = "Media source 1", kind = "ffmpeg_source")
        source.file = TVideoFile(name = filename)

        ObsSceneProcessor.getSourceLengthForMediaSource(source)

        assertEquals(filename, source.file!!.name)
        assertEquals(2, source.file!!.duration)
        assertEquals(0, Notifications.list.size)
    }

    @Test
    fun testGetSourceLengthForVLCSourceWithValidSource() {
        val filename =
            File(javaClass.classLoader.getResource("nl/sajansen/obsscenetimer/video2seconds.mkv")!!.file).absolutePath
        val source = TSource(name = "VLC source 1", kind = "vlc_source")
        source.playlist = TPlayList(listOf(TVideoFile(name = filename)))

        ObsSceneProcessor.getSourceLengthForVLCVideoSource(source)

        assertEquals(filename, source.file!!.name)
        assertEquals(2, source.file!!.duration)
        assertEquals(0, Notifications.list.size)
    }

    @Test
    fun testGetSourceLengthForVLCSourceWithMultipleFilesAndChooseLongest() {
        Config.sumVlcPlaylistSourceLengths = false
        val filename =
            File(javaClass.classLoader.getResource("nl/sajansen/obsscenetimer/video2seconds.mkv")!!.file).absolutePath
        val source = TSource(name = "VLC source 1", kind = "vlc_source")
        source.playlist = TPlayList(
            listOf(
                TVideoFile(name = filename),
                TVideoFile(name = filename),
            )
        )

        ObsSceneProcessor.getSourceLengthForVLCVideoSource(source)

        assertEquals(filename, source.file!!.name)
        assertEquals(2, source.file!!.duration)
        assertEquals(0, Notifications.list.size)
    }

    @Test
    fun testGetSourceLengthForVLCSourceWithMultipleFilesAndSumVideos() {
        Config.sumVlcPlaylistSourceLengths = true
        val filename =
            File(javaClass.classLoader.getResource("nl/sajansen/obsscenetimer/video2seconds.mkv")!!.file).absolutePath
        val source = TSource(name = "VLC source 1", kind = "vlc_source")
        source.playlist = TPlayList(
            listOf(
                TVideoFile(name = filename),
                TVideoFile(name = filename),
            )
        )

        ObsSceneProcessor.getSourceLengthForVLCVideoSource(source)

        assertEquals(filename, source.file!!.name)
        assertEquals(4, source.file!!.duration)
        assertEquals(0, Notifications.list.size)
    }

    @Test
    fun `test get source length for playlist with an empty file name`() {
        val source = TSource(name = "VLC source 1", kind = "vlc_source")
        source.playlist = TPlayList(
            listOf(
                TVideoFile(),
            )
        )

        ObsSceneProcessor.getSourceLengthForVLCVideoSource(source)

        assertEquals("", source.file!!.name)
        assertEquals(0, source.file!!.duration)
        assertEquals(0, Notifications.list.size)
    }

    @Test
    fun testGetSourceLengthForVLCSourceWithMissingPlaylistItemValueProperty() {
        val source = TSource(name = "VLC source 1", kind = "vlc_source")

        val responsePlaylistEntry = JsonObject()
        responsePlaylistEntry.addProperty("hidden", false)
        responsePlaylistEntry.addProperty("selected", false)
        val responsePlaylist = JsonArray()
        responsePlaylist.add(responsePlaylistEntry)

        val response = GetInputSettingsResponseMock(
            inputKind = "vlc_source",
            inputSettings = JsonObject().also { it.add("playlist", responsePlaylist) })

        ObsSceneProcessor.processGetInputSettingsResponse(source, response)

        assertEquals("", source.file!!.name)
        assertEquals(0, source.file!!.duration)
        assertEquals(0, Notifications.list.size)
    }

    @Test
    fun `test get video length for empty playlist`() {
        val source = TSource(name = "VLC source 1", kind = "vlc_source")
        val response = GetInputSettingsResponseMock(
            inputKind = "vlc_source",
            inputSettings = JsonObject().also { it.add("playlist", JsonArray()) })

        ObsSceneProcessor.processGetInputSettingsResponse(source, response)

        assertEquals("", source.file!!.name)
        assertEquals(0, source.file!!.duration)
        assertEquals(0, Notifications.list.size)
    }

    @Test
    fun testAssignSourceSettingsFromOBSResponseWithVLCSource() {
        val filename =
            File(javaClass.classLoader.getResource("nl/sajansen/obsscenetimer/video2seconds.mkv")!!.file).absolutePath
        val source = TSource(name = "VLC source 1", kind = "vlc_source")

        val responsePlaylistEntry = JsonObject()
        responsePlaylistEntry.addProperty("hidden", false)
        responsePlaylistEntry.addProperty("selected", false)
        responsePlaylistEntry.addProperty("value", filename)
        val responsePlaylist = JsonArray()
        responsePlaylist.add(responsePlaylistEntry)

        val response = GetInputSettingsResponseMock(
            inputKind = "vlc_source",
            inputSettings = JsonObject().also { it.add("playlist", responsePlaylist) })

        ObsSceneProcessor.processGetInputSettingsResponse(source, response)

        assertEquals("VLC source 1", source.name)   // Doesn't change
        assertEquals(1, source.playlist!!.entries.size)
        assertEquals(filename, source.file!!.name)
        assertEquals(2, source.file!!.duration)
        assertEquals(0, Notifications.list.size)
    }

    @Test
    fun testAssignSourceSettingsFromOBSResponseWithFFMPEGSource() {
        val filename =
            File(javaClass.classLoader.getResource("nl/sajansen/obsscenetimer/video2seconds.mkv")!!.file).absolutePath
        val source = TSource(name = "Media source 1", kind = "ffmpeg_source")
        val response = GetInputSettingsResponseMock(
            inputKind = "ffmpeg_source",
            inputSettings = JsonObject().also { it.addProperty("local_file", filename) })

        ObsSceneProcessor.processGetInputSettingsResponse(source, response)

        assertEquals("Media source 1", source.name)   // Doesn't change
        assertEquals(filename, source.file!!.name)
        assertEquals(2, source.file!!.duration)
        assertEquals(0, Notifications.list.size)
    }

    @Test
    fun testRemoteObsProcessGetInputSettingsParsesLoopingAndPreservesLiveDuration() {
        Config.obsHost = "192.168.1.99"
        val source = TSource(
            name = "RemoteMedia",
            kind = "ffmpeg_source",
            file = TVideoFile(name = "RemoteMedia", duration = 42),
        )
        val response = GetInputSettingsResponseMock(
            inputKind = "ffmpeg_source",
            inputSettings = JsonObject().apply {
                addProperty("local_file", "/nonexistent/remote/path/video.mp4")
                addProperty("looping", true)
            }
        )

        ObsSceneProcessor.processGetInputSettingsResponse(source, response)

        assertTrue(source.isLooping)
        assertTrue(source.settingsLoaded)
        assertEquals(42, source.file?.duration)
        assertEquals("/nonexistent/remote/path/video.mp4", source.file?.name)
    }

    @Test
    fun testVlcInputSettingsParsesLoopProperty() {
        Config.obsHost = "192.168.1.99"
        val source = TSource(name = "RemoteVLC", kind = "vlc_source")
        val response = GetInputSettingsResponseMock(
            inputKind = "vlc_source",
            inputSettings = JsonObject().apply {
                addProperty("loop", true)
                add("playlist", JsonArray())
            }
        )

        ObsSceneProcessor.processGetInputSettingsResponse(source, response)

        assertTrue(source.isLooping)
        assertTrue(source.settingsLoaded)
    }

    @Test
    fun testProcessOBSScenesPreservesAutoAdvanceToNextScene() {
        Config.autoCalculateSceneLimitsBySources = false
        Config.sceneProperties.tScenes.add(
            Json.TScene(name = "Scene 2", timeLimit = 15, groups = emptySet(), autoAdvanceToNextScene = true)
        )
        OBSState.scenes.add(TScene("Scene 1").apply { autoAdvanceToNextScene = true })

        val scenes = arrayListOf<Scene>(
            SceneMock("Scene 1"),
            SceneMock("Scene 2"),
            SceneMock("Scene 3"),
        )

        ObsSceneProcessor.processOBSScenesToOBSStateScenes(scenes)

        assertTrue(OBSState.scenes[0].autoAdvanceToNextScene)
        assertTrue(OBSState.scenes[1].autoAdvanceToNextScene)
        assertFalse(OBSState.scenes[2].autoAdvanceToNextScene)
    }

    @Test
    fun testAutoAdvanceToNextSceneIfEnabledSwitchesWhenNotLastScene() {
        val scene1 = TScene("Scene 1", timeLimit = 10).apply { autoAdvanceToNextScene = true }
        val scene2 = TScene("Scene 2", timeLimit = 20)
        OBSState.scenes.addAll(listOf(scene1, scene2))
        OBSState.currentScene = scene1
        OBSState.connectionStatus = OBSConnectionStatus.CONNECTED

        val switchedTo = mutableListOf<String>()
        OBSClient.sceneSwitcher = { switchedTo.add(it) }

        ObsSceneProcessor.autoAdvanceToNextSceneIfEnabled()

        assertEquals(listOf("Scene 2"), switchedTo)
    }

    @Test
    fun testAutoAdvanceToNextSceneDoesNothingWhenDisabledOrOnLastSceneOrDisconnected() {
        val scene1 = TScene("Scene 1", timeLimit = 10).apply { autoAdvanceToNextScene = false }
        val scene2 = TScene("Scene 2", timeLimit = 20).apply { autoAdvanceToNextScene = true }
        OBSState.scenes.addAll(listOf(scene1, scene2))
        OBSState.connectionStatus = OBSConnectionStatus.CONNECTED

        val switchedTo = mutableListOf<String>()
        OBSClient.sceneSwitcher = { switchedTo.add(it) }

        // Disabled on scene1
        OBSState.currentScene = scene1
        ObsSceneProcessor.autoAdvanceToNextSceneIfEnabled()
        assertTrue(switchedTo.isEmpty())

        // Last scene (scene2)
        OBSState.currentScene = scene2
        ObsSceneProcessor.autoAdvanceToNextSceneIfEnabled()
        assertTrue(switchedTo.isEmpty())

        // Disconnected on enabled non-last scene
        scene1.autoAdvanceToNextScene = true
        OBSState.currentScene = scene1
        OBSState.connectionStatus = OBSConnectionStatus.DISCONNECTED
        ObsSceneProcessor.autoAdvanceToNextSceneIfEnabled()
        assertTrue(switchedTo.isEmpty())

        // Remote sync client mode
        OBSState.connectionStatus = OBSConnectionStatus.CONNECTED
        Config.remoteSyncClientEnabled = true
        ObsSceneProcessor.autoAdvanceToNextSceneIfEnabled()
        assertTrue(switchedTo.isEmpty())
    }

    @Test
    fun testLoadScenesWhenDisconnectedDoesNotThrowOrNotifyError() {
        OBSState.connectionStatus = OBSConnectionStatus.DISCONNECTED
        OBSState.clientActivityStatus = null

        ObsSceneProcessor.loadScenes()

        assertEquals(0, Notifications.list.size)
        assertNull(OBSState.clientActivityStatus)
    }

    @Test
    fun testProcessGetInputSettingsResponseInvokesCallbackAfterVideoLengthAndFlags() {
        val filename =
            File(javaClass.classLoader.getResource("nl/sajansen/obsscenetimer/video2seconds.mkv")!!.file).absolutePath
        val source = TSource(name = "Media source 1", kind = "ffmpeg_source")
        val response = GetInputSettingsResponseMock(
            inputKind = "ffmpeg_source",
            inputSettings = JsonObject().also { it.addProperty("local_file", filename) }
        )

        var callbackInvoked = false
        var durationInCallback: Int? = null
        var settingsLoadedInCallback = false
        var settingsAreLoadingInCallback = true

        ObsSceneProcessor.processGetInputSettingsResponse(source, response) {
            callbackInvoked = true
            durationInCallback = source.file?.duration
            settingsLoadedInCallback = source.settingsLoaded
            settingsAreLoadingInCallback = source.settingsAreLoading
        }

        assertTrue(callbackInvoked)
        assertEquals(2, durationInCallback)
        assertTrue(settingsLoadedInCallback)
        assertFalse(settingsAreLoadingInCallback)
    }

    @Test
    fun testLoadSourceSettingsForSceneInvokesCallbackOnceAfterAllSourcesComplete() {
        val loadedSource1 = TSource(
            name = "Source 1",
            kind = "ffmpeg_source",
            file = TVideoFile(name = "a.mp4", duration = 10),
            settingsLoaded = true
        )
        val loadedSource2 = TSource(
            name = "Source 2",
            kind = "ffmpeg_source",
            file = TVideoFile(name = "b.mp4", duration = 20),
            settingsLoaded = true
        )
        val existingScene = TScene("Existing Scene").apply {
            sources.addAll(listOf(loadedSource1, loadedSource2))
        }

        val targetSource1 = TSource(name = "Source 1", kind = "ffmpeg_source")
        val targetSource2 = TSource(name = "Source 2", kind = "ffmpeg_source")
        val targetScene = TScene("Target Scene").apply {
            sources.addAll(listOf(targetSource1, targetSource2))
        }
        OBSState.scenes.addAll(listOf(existingScene, targetScene))

        val callbackCount = AtomicInteger(0)
        val bothLoadedInCallback = AtomicBoolean(false)

        ObsSceneProcessor.loadSourceSettingsForScene(targetScene) {
            callbackCount.incrementAndGet()
            bothLoadedInCallback.set(targetSource1.settingsLoaded && targetSource2.settingsLoaded)
        }

        assertEquals(1, callbackCount.get())
        assertTrue(bothLoadedInCallback.get())
    }

    @Test
    fun testProcessOBSScenesConcurrentReadsDoNotThrowOrObservePartialList() {
        Config.autoCalculateSceneLimitsBySources = false
        val sceneCount = 20
        val obsScenes = (0 until sceneCount).map { SceneMock("Scene $it") }
        ObsSceneProcessor.processOBSScenesToOBSStateScenes(obsScenes)

        val startLatch = CountDownLatch(1)
        val done = AtomicBoolean(false)
        val errors = ConcurrentLinkedQueue<Throwable>()

        val writer = thread(start = true) {
            startLatch.await()
            try {
                repeat(250) {
                    ObsSceneProcessor.processOBSScenesToOBSStateScenes(obsScenes)
                }
            } catch (t: Throwable) {
                errors.add(t)
            } finally {
                done.set(true)
            }
        }

        val reader = thread(start = true) {
            startLatch.await()
            try {
                while (!done.get()) {
                    val snapshot = OBSState.scenes.toList()
                    if (snapshot.size != sceneCount) {
                        errors.add(AssertionError("Observed partial scene list size ${snapshot.size} instead of $sceneCount"))
                        break
                    }
                    AppState.refreshScenes()
                }
            } catch (t: Throwable) {
                errors.add(t)
            }
        }

        startLatch.countDown()
        writer.join(10_000)
        reader.join(10_000)

        assertTrue(errors.isEmpty(), "Concurrent errors/partial reads observed: ${errors.joinToString { "${it::class.simpleName}: ${it.message}" }}")
    }
}