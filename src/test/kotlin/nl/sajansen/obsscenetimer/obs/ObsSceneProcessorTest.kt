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
import kotlin.test.*

class ObsSceneProcessorTest {

    @BeforeTest
    fun before() {
        resetConfig()
        ObsMediaSync.stop()
        OBSSceneTimer.stop()
        OBSSceneTimer.resetValue()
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
}