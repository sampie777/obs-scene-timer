package nl.sajansen.obsscenetimer.obs

import com.google.gson.JsonArray
import invokeWithCatch
import io.obswebsocket.community.client.message.response.inputs.GetInputSettingsResponse
import io.obswebsocket.community.client.message.response.sceneitems.GetSceneItemListResponse
import io.obswebsocket.community.client.message.response.scenes.GetCurrentProgramSceneResponse
import io.obswebsocket.community.client.message.response.scenes.GetSceneListResponse
import io.obswebsocket.community.client.model.Scene
import io.obswebsocket.community.client.model.SceneItem
import isAddressLocalhost
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.*
import nl.sajansen.obsscenetimer.objects.notifications.NotificationSeverity
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.utils.Rollbar
import nl.sajansen.obsscenetimer.utils.getVideoLengthOrZeroForFile
import org.slf4j.LoggerFactory
import java.net.ConnectException
import java.util.concurrent.atomic.AtomicInteger

object ObsSceneProcessor {
    private var logger = LoggerFactory.getLogger(ObsSceneProcessor::class.java.name)

    private val videoSources = listOf("ffmpeg_source", "vlc_source")
    private val sceneListUpdateLock = Any()

    fun isVideoSourceKind(kind: String?): Boolean = kind != null && videoSources.contains(kind)

    /**
     * Actively request the current scene from BOS
     */
    fun getCurrentSceneFromOBS() {
        logger.debug("Retrieving current scene")
        OBSClient.getController()?.getCurrentProgramScene { response: GetCurrentProgramSceneResponse ->
            if (OBSState.currentScene.name == response.currentProgramSceneName) {
                return@getCurrentProgramScene
            }

            try {
                processNewScene(response.currentProgramSceneName)
            } catch (t: Throwable) {
                logger.error("Could not process current scene. ${t.localizedMessage}")
                Rollbar.error(t, mapOf("response" to response), "Could not process current scene")
                t.printStackTrace()
                Notifications.add(
                    "Could not process current scene: ${t.localizedMessage}",
                    "OBS",
                    severity = NotificationSeverity.ERROR,
                )
            }
        }
    }

    /**
     * Set the new scene name as new current scene and notify everyone of this change
     */
    fun processNewScene(sceneName: String) {
        logger.info("New scene: $sceneName")

        val newScene: TScene = OBSState.scenesSnapshot().find { it.name == sceneName } ?: run {
            logger.warn("New scene is not found in scene list. Creating new scene for it.")
            TScene(sceneName)
        }

        val isSameGroup = newScene.isInSameGroupAs(OBSState.currentScene)
        OBSState.currentScene = newScene

        if (!isSameGroup) {
            OBSSceneTimer.reset()
        } else {
            OBSSceneTimer.resetAutoAdvance()
        }

        OBSSceneTimer.setMaxTimerValue(newScene.getFinalTimeLimit().toLong())
        AppState.switchedScenes()
        AppState.refreshTimer()

        SceneLogger.log(OBSState.currentScene.name)
        ObsMediaSync.onSceneChanged(newScene)
    }

    fun autoAdvanceToNextSceneIfEnabled() {
        if (Config.remoteSyncClientEnabled) return
        if (OBSState.connectionStatus != OBSConnectionStatus.CONNECTED) return

        val scenes = OBSState.scenesSnapshot()
        val currentScene = OBSState.currentScene
        val activeScene = scenes.find { it.name == currentScene.name } ?: currentScene
        if (!activeScene.autoAdvanceToNextScene) return

        val currentIndex = scenes.indexOfFirst { it.name == activeScene.name }
        if (currentIndex < 0 || currentIndex + 1 >= scenes.size) {
            logger.debug("No next scene available after '${activeScene.name}' for auto-advance")
            return
        }

        val nextScene = scenes[currentIndex + 1]
        logger.info("Countdown reached 0 for '${activeScene.name}', auto-advancing to '${nextScene.name}'")
        OBSClient.switchToScene(nextScene.name)
    }

    fun loadScenes() {
        val controller = OBSClient.getController()
        if (OBSState.connectionStatus != OBSConnectionStatus.CONNECTED || controller == null) {
            logger.info("Skipping loadScenes because OBS is not connected")
            return
        }

        logger.info("Retrieving scenes")
        OBSState.clientActivityStatus = OBSClientStatus.LOADING_SCENES
        AppState.refreshOBSStatus()

        try {
            controller.getSceneList { response: GetSceneListResponse ->
                logger.info("${response.scenes.size} scenes retrieved")

                try {
                    processOBSScenesToOBSStateScenes(if (Config.reverseSceneOrder) response.scenes else response.scenes.reversed())
                } catch (t: Throwable) {
                    logger.error("Failed to process scenes. ${t.localizedMessage}")
                    Rollbar.error(t, mapOf("response" to response), "Failed to process scenes")
                    t.printStackTrace()
                    Notifications.add(
                        "Something went wrong during scenes processing: ${t.localizedMessage}",
                        "OBS",
                        severity = NotificationSeverity.ERROR,
                    )
                    refreshGuiWithNewScenes()
                }
            }
        } catch (t: Throwable) {
            logger.error("Failed to retrieve scenes. ${t.localizedMessage}")
            Rollbar.error(t, "Failed to retrieve scenes")
            t.printStackTrace()
            Notifications.add(
                "Something went wrong during retrieving scenes: ${t.localizedMessage}",
                "OBS",
                severity = NotificationSeverity.ERROR,
            )
            refreshGuiWithNewScenes()
        }
    }

    fun processOBSScenesToOBSStateScenes(scenes: List<Scene>) {
        logger.info("Set the OBS Scenes")

        val newScenes = ArrayList<TScene>(scenes.size)
        synchronized(sceneListUpdateLock) {
            val oldScenes: List<TScene> = OBSState.scenesSnapshot()

            for (scene in scenes) {
                val tScene = TScene(scene.sceneName)

                newScenes.add(tScene)

                // Reassign pointer from currentScene to scene in new scenes list
                if (OBSState.currentScene.name == tScene.name) {
                    OBSState.currentScene = tScene
                }

                // Copy old scene properties to new scene, if available
                oldScenes.find { it.name == tScene.name }
                    ?.let { oldScene ->
                        tScene.timeLimit = oldScene.timeLimit
                        tScene.setGroupsFrom(oldScene)
                        tScene.autoAdvanceToNextScene = oldScene.autoAdvanceToNextScene
                    }
                // Else (if not available), copy properties from config, if available
                    ?: Config.sceneProperties.tScenes.find { it.name == tScene.name }
                        ?.let { configScene ->
                            tScene.timeLimit = configScene.timeLimit
                            tScene.setGroups(configScene.groups)
                            tScene.autoAdvanceToNextScene = configScene.autoAdvanceToNextScene
                        }
            }

            OBSState.replaceScenes(newScenes)
        }

        val currentSceneLimit = newScenes.find { it.name == OBSState.currentScene.name }?.getFinalTimeLimit() ?: 0
        OBSSceneTimer.setMaxTimerValue(currentSceneLimit.toLong())
        AppState.refreshScenes()

        loadSceneItems(callback = {
            OBSState.clientActivityStatus = null
            AppState.refreshOBSStatus()
        })
    }

    private fun loadSceneItems(callback: (() -> Unit)? = null) {
        if (!Config.autoCalculateSceneLimitsBySources) {
            logger.info("Auto calculation of scene time limits by source files is disabled")
            callback?.invokeWithCatch(logger, { "Failed to invoke callback when skipping loadSceneItems" })
            return
        }

        if (OBSState.connectionStatus != OBSConnectionStatus.CONNECTED || OBSClient.getController() == null) {
            logger.info("Skipping loadSceneItems because OBS is not connected")
            callback?.invokeWithCatch(logger, { "Failed to invoke callback when skipping loadSceneItems" })
            return
        }

        val scenes = OBSState.scenesSnapshot()
        if (scenes.isEmpty()) {
            callback?.invokeWithCatch(
                logger,
                { "Failed to invoke callback during loadSceneItems" },
                { "Something went wrong after loading scene items: ${it.localizedMessage}" }
            )
            return
        }

        val remainingScenes = AtomicInteger(scenes.size)
        val onSceneCompleted: () -> Unit = {
            if (remainingScenes.decrementAndGet() == 0) {
                callback?.invokeWithCatch(
                    logger,
                    { "Failed to invoke callback during loadSceneItems" },
                    { "Something went wrong after loading scene items: ${it.localizedMessage}" }
                )
            }
        }

        scenes.forEach { scene ->
            try {
                loadItemsForScene(scene) { loadSourceSettingsForScene(scene = scene, callback = onSceneCompleted) }
            } catch (e: ConnectException) {
                logger.error("Failed to load scene items for scene '${scene.name}'. ${e.localizedMessage}")
                e.printStackTrace()
                Notifications.add(
                    "Could not load scene items for scene '${scene.name}': ${e.localizedMessage}",
                    "OBS",
                    severity = NotificationSeverity.ERROR,
                )

                onSceneCompleted()
            } catch (t: Throwable) {
                logger.error("Failed to load scene items for scene '${scene.name}'. ${t.localizedMessage}")
                Rollbar.error(t, mapOf("scene" to scene), "Failed to load scene items for scene '${scene.name}'")
                t.printStackTrace()
                Notifications.add(
                    "Could not load scene items for scene '${scene.name}': ${t.localizedMessage}",
                    "OBS",
                    severity = NotificationSeverity.ERROR,
                )

                onSceneCompleted()
            }
        }
    }

    fun reloadSceneItems(sceneName: String) {
        if (OBSState.connectionStatus != OBSConnectionStatus.CONNECTED || OBSClient.getController() == null) {
            return
        }
        val scene = OBSState.scenesSnapshot().find { it.name == sceneName }
            ?: if (OBSState.currentScene.name == sceneName) OBSState.currentScene else return

        if (!Config.autoCalculateSceneLimitsBySources &&
            (!Config.liveMediaSyncEnabled || scene.name != OBSState.currentScene.name)
        ) {
            return
        }

        scene.sources.clear()
        scene.sourcesAreLoaded = false
        try {
            loadItemsForScene(scene) {
                if (Config.autoCalculateSceneLimitsBySources) {
                    loadSourceSettingsForScene(scene = scene)
                }
            }
        } catch (t: Throwable) {
            logger.warn("Failed to reload scene items for scene '$sceneName': ${t.localizedMessage}")
        }
    }

    private fun loadItemsForScene(scene: TScene, callback: (() -> Unit)? = null) {
        val controller = OBSClient.getController()
        if (OBSState.connectionStatus != OBSConnectionStatus.CONNECTED || controller == null) {
            throw ConnectException("OBS not connected")
        }

        scene.sourcesAreLoading = true
        controller.getSceneItemList(scene.name) { response: GetSceneItemListResponse ->
            scene.sources.clear()
            response.sceneItems.forEach { item ->
                if (item.sourceType == "OBS_SOURCE_TYPE_INPUT" && videoSources.contains(item.inputKind)) {
                    addSceneItemToTScene(scene, item)
                }
//                else if (item.isGroup) {
//                    OBSClient.getSourcesForGroup(scene, item)
//                }
            }
            scene.sourcesAreLoaded = true
            scene.sourcesAreLoading = false

            if (scene.sources.isEmpty()) {
                AppState.onSceneTimeLimitUpdated(scene)
            }

            ObsMediaSync.onSceneSourcesLoaded(scene)

            callback?.invokeWithCatch(
                logger,
                { "Failed to invoke callback after loading scene items for scene '${scene.name}'" },
                { "Something went wrong while loading scene items: ${it.localizedMessage}" }
            )
        }
    }

    private fun addSceneItemToTScene(scene: TScene, item: SceneItem) {
        logger.info("Adding item '${item.sourceName}' to scene: '${scene.name}'")
        scene.sources.add(
            TSource(
                name = item.sourceName,
                kind = item.inputKind ?: "unknown",
                sceneItemId = item.sceneItemId,
            )
        )
    }

    fun loadSourceSettingsForScene(
        scene: TScene,
        forceAutoCalculation: Boolean = false,
        callback: (() -> Unit)? = null
    ): Boolean {
        if (!forceAutoCalculation && !Config.autoCalculateSceneLimitsBySources) {
            logger.info("Auto calculation of scene time limits by source files is disabled")
            callback?.invokeWithCatch(logger, { "Failed to invoke callback when skipping loadSourceSettingsForScene" })
            return false
        }

        val sources = scene.sources.filter { !it.settingsLoaded }

        if (sources.isEmpty()) {
            callback?.invokeWithCatch(
                logger,
                { "Failed to invoke callback during loadSourceSettingsForScene" },
                { "Something went wrong after loading scene item sources: ${it.localizedMessage}" })
            return true
        }

        OBSState.clientActivityStatus = OBSClientStatus.LOADING_SCENE_SOURCES
        AppState.refreshOBSStatus()

        val remainingSources = AtomicInteger(sources.size)
        val onSourceCompleted: () -> Unit = {
            if (remainingSources.decrementAndGet() == 0) {
                callback?.invokeWithCatch(
                    logger,
                    { "Failed to invoke callback during loadSourceSettingsForScene" },
                    { "Something went wrong after loading scene item sources: ${it.localizedMessage}" }
                )
            }
        }

        sources.forEach { source ->
            try {
                loadSourceSettingsForSource(source, callback = onSourceCompleted)
            } catch (e: ConnectException) {
                source.settingsAreLoading = false
                logger.error("Failed to load scene item sources settings for item '${source.name}'. ${e.localizedMessage}")
                e.printStackTrace()
                Notifications.add(
                    "Could not process scene item sources settings for item '${source.name}': ${e.localizedMessage}",
                    "OBS",
                    severity = NotificationSeverity.ERROR,
                )

                onSourceCompleted()
            } catch (t: Throwable) {
                source.settingsAreLoading = false
                logger.error("Failed to load scene item sources settings for item '${source.name}'. ${t.localizedMessage}")
                Rollbar.error(
                    t,
                    mapOf("source" to source),
                    "Failed to load scene item sources settings for item '${source.name}'"
                )
                t.printStackTrace()
                Notifications.add(
                    "Could not process scene item sources settings for item '${source.name}': ${t.localizedMessage}",
                    "OBS",
                    severity = NotificationSeverity.ERROR,
                )

                onSourceCompleted()
            }
        }
        return true
    }

    private fun loadSourceSettingsForSource(source: TSource, callback: (() -> Unit)? = null) {
        source.settingsAreLoading = true

        // First check our scenes for matching sources
        val scenes = OBSState.scenesSnapshot()
        val existingSource = scenes.flatMap { it.sources }
            .find { it.settingsLoaded && it != source && it.name == source.name }

        if (existingSource != null) {
            logger.info("Copying existing settings from matching source '${source.name}'.")
            existingSource.copyTo(source)
            source.settingsLoaded = true
            source.settingsAreLoading = false

            scenes.filter { it.sources.contains(source) }
                .forEach(AppState::onSceneTimeLimitUpdated)

            callback?.invokeWithCatch(
                logger,
                { "Failed to invoke callback after copying source settings for source '${source.name}'" },
                { "Something went wrong while loading scene items source settings: ${it.localizedMessage}" })
            return
        }

        val controller = OBSClient.getController()
        if (OBSState.connectionStatus != OBSConnectionStatus.CONNECTED || controller == null) {
            throw ConnectException("OBS not connected")
        }

        controller.getInputSettings(source.name) { response: GetInputSettingsResponse ->
            processGetInputSettingsResponse(source, response, callback)
        }
    }

    fun processGetInputSettingsResponse(
        source: TSource,
        response: GetInputSettingsResponse,
        callback: (() -> Unit)? = null
    ) {
        logger.info("Processing received source settings for source '${source.name}'.")

        try {
            val settings = response.inputSettings
            if (settings != null) {
                applyLoopSettingsFromInputSettings(source, response)

                if (settings.has("local_file")) {
                    val existingDuration = if (!isAddressLocalhost(Config.obsHost)) source.file?.duration ?: 0 else 0
                    source.file = TVideoFile(name = settings["local_file"].asString, duration = existingDuration)
                }
                if (settings.has("playlist")) {
                    try {
                        source.playlist = responsePlaylistToTPlaylist(settings["playlist"].asJsonArray)
                    } catch (t: Throwable) {
                        logger.warn("Could not process 'playlist' property '${settings["playlist"]}' for source '${source.name}'")
                        t.printStackTrace()
                        Notifications.add(
                            "Could not process playlist for source '${source.name}'",
                            "OBS",
                            severity = NotificationSeverity.WARNING,
                        )
                    }
                }
            }

            if (isAddressLocalhost(Config.obsHost)) {
                getSourceVideoLength(source)
            } else {
                logger.info("Skipping local FFmpeg duration scan for remote OBS source '${source.name}'")
            }

            source.settingsLoaded = true
            source.settingsAreLoading = false

            OBSState.scenesSnapshot().filter { it.sources.contains(source) }
                .forEach(AppState::onSceneTimeLimitUpdated)

            if (Config.liveMediaSyncEnabled && OBSState.currentScene.sources.contains(source)) {
                ObsMediaSync.queryMediaStatus(source.name, OBSState.currentScene.name)
                AppState.refreshTimer()
            }
        } finally {
            source.settingsAreLoading = false
            callback?.invokeWithCatch(
                logger,
                { "Failed to invoke callback after loading source settings for source '${source.name}'" },
                { "Something went wrong while loading scene items source settings: ${it.localizedMessage}" })
        }
    }

    fun applyLoopSettingsFromInputSettings(source: TSource, response: GetInputSettingsResponse) {
        val settings = response.inputSettings ?: return
        if (source.kind == "ffmpeg_source" && settings.has("looping")) {
            source.isLooping = settings["looping"].asBoolean
        } else if (source.kind == "vlc_source" && settings.has("loop")) {
            source.isLooping = settings["loop"].asBoolean
        }
    }

    private fun responsePlaylistToTPlaylist(playlist: JsonArray): TPlayList {
        val videos = playlist
            .map { it.asJsonObject }
            .filter { it.has("value") }
            .map { TVideoFile(name = it["value"].asString) }

        return TPlayList(videos)
    }

    private fun getSourceVideoLength(source: TSource) {
        when (source.kind) {
            "ffmpeg_source" -> getSourceLengthForMediaSource(source)
            "vlc_source" -> getSourceLengthForVLCVideoSource(source)
            else -> logger.info("Unknown kind for source '${source.name}': '${source.kind}'")
        }
    }

    fun getSourceLengthForMediaSource(source: TSource) {
        if (source.file == null) {
            logger.info("Can't load video length for ffmpeg_source if file is null for source '${source.name}")
            return
        }

        source.file!!.duration = getVideoLengthOrZeroForFile(source.file!!.name)
    }

    fun getSourceLengthForVLCVideoSource(source: TSource) {
        if (source.playlist == null) {
            logger.info("Can't load video length for vlc_source if playlist is missing for source '${source.name}")
            return
        }

        val representativeFile = TVideoFile()
        source.file = representativeFile

        source.playlist?.entries?.forEach {
            it.duration = getVideoLengthOrZeroForFile(it.name)

            if (Config.sumVlcPlaylistSourceLengths) {
                // Set first video file as source file name
                if (representativeFile.name.isEmpty()) {
                    representativeFile.name = it.name
                }

                representativeFile.duration += it.duration
            } else {
                if (it.duration <= representativeFile.duration) {
                    return@forEach
                }

                representativeFile.name = it.name
                representativeFile.duration = it.duration
            }
        }
    }

    private fun refreshGuiWithNewScenes() {
        logger.info("Refreshing GUI with new scenes")
        OBSState.clientActivityStatus = null
        AppState.refreshScenes()
        AppState.refreshOBSStatus()
    }
}