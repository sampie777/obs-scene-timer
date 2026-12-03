package nl.sajansen.obsscenetimer.obs

import io.obswebsocket.community.client.message.response.inputs.GetInputSettingsResponse
import io.obswebsocket.community.client.message.response.mediainputs.GetMediaInputStatusResponse
import io.obswebsocket.community.client.message.response.sceneitems.GetSceneItemListResponse
import io.obswebsocket.community.client.model.MediaState
import isAddressLocalhost
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.OBSSceneTimer
import nl.sajansen.obsscenetimer.objects.TScene
import nl.sajansen.obsscenetimer.objects.TSource
import nl.sajansen.obsscenetimer.objects.TVideoFile
import org.slf4j.LoggerFactory
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

data class MediaPlaybackInfo(
    val inputName: String,
    val mediaState: MediaState,
    val durationMillis: Long?,
    val cursorMillis: Long?,
)

object ObsMediaSync {
    private val logger = LoggerFactory.getLogger(ObsMediaSync::class.java.name)

    internal const val POLL_INTERVAL_MS = 500L
    private const val LOOP_BACKWARD_THRESHOLD_MS = 300L

    private val lock = Any()
    private val mediaStatusByInput = HashMap<String, MediaPlaybackInfo>()
    private var trackedSceneName: String = ""
    private var activeInputName: String? = null
    private var hasActiveMediaPlayback: Boolean = false
    private var pollGeneration: Long = 0L

    private val pollExecutor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "ObsMediaSync").apply {
            isDaemon = true
        }
    }
    private var pollTask: ScheduledFuture<*>? = null

    internal var mediaStatusRequester: (inputName: String, callback: (GetMediaInputStatusResponse) -> Unit) -> Unit =
        { inputName, callback ->
            OBSClient.getController()?.getMediaInputStatus(inputName, callback)
        }

    internal var sceneItemListRequester: (sceneName: String, callback: (GetSceneItemListResponse) -> Unit) -> Unit =
        { sceneName, callback ->
            OBSClient.getController()?.getSceneItemList(sceneName, callback)
        }

    internal var inputSettingsRequester: (inputName: String, callback: (GetInputSettingsResponse) -> Unit) -> Unit =
        { inputName, callback ->
            OBSClient.getController()?.getInputSettings(inputName, callback)
        }

    fun onSceneChanged(scene: TScene) {
        if (!Config.liveMediaSyncEnabled || Config.remoteSyncClientEnabled) {
            stop()
            return
        }

        val shouldLoadItems: Boolean
        val sourcesToQuery: List<TSource>

        synchronized(lock) {
            pollGeneration++
            pollTask?.cancel(false)
            pollTask = null
            mediaStatusByInput.clear()
            trackedSceneName = scene.name
            activeInputName = null
            hasActiveMediaPlayback = false
            shouldLoadItems = !scene.sourcesAreLoaded && !scene.sourcesAreLoading
            sourcesToQuery = if (scene.sourcesAreLoaded) snapshotSources(scene) else emptyList()
        }

        if (shouldLoadItems) {
            loadCurrentSceneItems(scene)
            return
        }

        if (sourcesToQuery.isNotEmpty()) {
            querySceneSources(scene, sourcesToQuery, forceResync = true)
            startPolling(scene.name)
        }
    }

    fun onSceneSourcesLoaded(scene: TScene) {
        if (!Config.liveMediaSyncEnabled || Config.remoteSyncClientEnabled) {
            return
        }

        val currentScene = OBSState.currentScene
        if (scene.name != currentScene.name) {
            return
        }

        val sourcesToQuery: List<TSource>
        synchronized(lock) {
            if (trackedSceneName != scene.name) {
                trackedSceneName = scene.name
                mediaStatusByInput.clear()
                activeInputName = null
                hasActiveMediaPlayback = false
            }
            sourcesToQuery = snapshotSources(scene)
        }

        if (sourcesToQuery.isNotEmpty()) {
            querySceneSources(scene, sourcesToQuery, forceResync = true)
            startPolling(scene.name)
        } else {
            stopPolling()
        }
    }

    fun onMediaInputPlaybackStarted(inputName: String?) {
        if (inputName.isNullOrBlank() || !Config.liveMediaSyncEnabled || Config.remoteSyncClientEnabled) {
            return
        }

        val scene = OBSState.currentScene
        if (snapshotSources(scene).none { it.name == inputName }) {
            return
        }

        logger.debug("MediaInputPlaybackStarted for '$inputName' in scene '${scene.name}'")
        queryMediaStatus(inputName, scene.name, forceResync = true)
    }

    fun onMediaInputPlaybackEnded(inputName: String?) {
        if (inputName.isNullOrBlank() || !Config.liveMediaSyncEnabled || Config.remoteSyncClientEnabled) {
            return
        }

        val scene = OBSState.currentScene
        val source = snapshotSources(scene).find { it.name == inputName } ?: return

        logger.debug("MediaInputPlaybackEnded for '$inputName' in scene '${scene.name}'")

        val prevInfo = synchronized(lock) { mediaStatusByInput[inputName] }
        queryMediaStatus(inputName, scene.name, forceResync = true)

        // If the source is non-looping and was active, ensure ENDED is processed even if status is queried while closing
        if (!source.isLooping && prevInfo != null && isActivePlaybackState(prevInfo.mediaState)) {
            logger.debug("Media '$inputName' ended (previous state=${prevInfo.mediaState})")
        }
    }

    fun onMediaInputActionTriggered(inputName: String?, mediaAction: String?) {
        if (inputName.isNullOrBlank() || !Config.liveMediaSyncEnabled || Config.remoteSyncClientEnabled) {
            return
        }

        val scene = OBSState.currentScene
        val sources = snapshotSources(scene)
        if (sources.none { it.name == inputName }) {
            return
        }

        logger.debug("MediaInputActionTriggered for '$inputName': $mediaAction")

        val isActiveOrSingle = synchronized(lock) {
            activeInputName == inputName || (activeInputName == null && sources.size == 1)
        }
        if (isActiveOrSingle) {
            when (mediaAction) {
                "OBS_WEBSOCKET_MEDIA_INPUT_ACTION_PAUSE" -> {
                    OBSSceneTimer.syncToMedia(
                        cursorMillis = OBSSceneTimer.getElapsedMillis(),
                        isPlaying = false,
                        forceResync = true,
                    )
                }

                "OBS_WEBSOCKET_MEDIA_INPUT_ACTION_PLAY" -> {
                    OBSSceneTimer.resume()
                }
            }
        }

        queryMediaStatus(inputName, scene.name, forceResync = true)
    }

    fun onSceneItemEnableStateChanged(sceneName: String?, sceneItemId: Int?, enabled: Boolean?) {
        if (sceneName.isNullOrBlank() || !Config.liveMediaSyncEnabled || Config.remoteSyncClientEnabled) {
            return
        }

        val scene = OBSState.currentScene
        if (scene.name != sceneName) {
            return
        }

        logger.debug("SceneItemEnableStateChanged in '$sceneName': item=$sceneItemId enabled=$enabled")
        val sources = scene.sources.toList()
        if (sources.isNotEmpty()) {
            querySceneSources(scene, sources, forceResync = true)
        }
    }

    fun onInputNameChanged(oldInputName: String?, newInputName: String?) {
        if (oldInputName.isNullOrBlank() || newInputName.isNullOrBlank()) {
            return
        }

        OBSState.scenes.forEach { scene ->
            scene.sources.filter { it.name == oldInputName }.forEach { it.name = newInputName }
        }
        OBSState.currentScene.sources.filter { it.name == oldInputName }.forEach { it.name = newInputName }

        synchronized(lock) {
            val prev = mediaStatusByInput.remove(oldInputName)
            if (prev != null) {
                mediaStatusByInput[newInputName] = prev.copy(inputName = newInputName)
            }
            if (activeInputName == oldInputName) {
                activeInputName = newInputName
            }
            if (trackedSceneName.isEmpty() && OBSState.currentScene.name.isNotBlank() &&
                OBSState.currentScene.sources.any { it.name == newInputName }
            ) {
                trackedSceneName = OBSState.currentScene.name
            }
        }

        if (Config.liveMediaSyncEnabled && OBSState.currentScene.sources.any { it.name == newInputName }) {
            queryMediaStatus(newInputName, OBSState.currentScene.name, forceResync = false)
        }
    }

    fun onInputRemoved(inputName: String?) {
        if (inputName.isNullOrBlank()) {
            return
        }

        var affectedCurrentScene = false
        OBSState.scenes.forEach { scene ->
            if (scene.sources.removeIf { it.name == inputName }) {
                if (scene.name == OBSState.currentScene.name) {
                    affectedCurrentScene = true
                }
                AppState.onSceneTimeLimitUpdated(scene)
            }
        }
        if (OBSState.currentScene.sources.removeIf { it.name == inputName }) {
            affectedCurrentScene = true
            AppState.onSceneTimeLimitUpdated(OBSState.currentScene)
        }

        synchronized(lock) {
            mediaStatusByInput.remove(inputName)
            if (activeInputName == inputName) {
                activeInputName = null
            }
        }

        if (affectedCurrentScene && Config.liveMediaSyncEnabled) {
            val sources = OBSState.currentScene.sources.toList()
            if (sources.isEmpty()) {
                stopPolling()
            } else {
                querySceneSources(OBSState.currentScene, sources, forceResync = true)
            }
        }
    }

    fun isActiveMediaLooping(): Boolean {
        if (!Config.liveMediaSyncEnabled || Config.remoteSyncClientEnabled) {
            return false
        }
        val activeName = synchronized(lock) { activeInputName } ?: return false
        return OBSState.currentScene.sources.find { it.name == activeName }?.isLooping ?: false
    }

    fun queryMediaStatus(inputName: String, expectedSceneName: String = OBSState.currentScene.name, forceResync: Boolean = false) {
        if (!Config.liveMediaSyncEnabled || Config.remoteSyncClientEnabled) {
            return
        }
        if (OBSState.connectionStatus != OBSConnectionStatus.CONNECTED) {
            return
        }

        try {
            mediaStatusRequester.invoke(inputName) { response ->
                if (!response.isSuccessful) {
                    logger.debug("GetMediaInputStatus unsuccessful for '$inputName'")
                    return@invoke
                }
                processMediaInputStatus(
                    inputName = inputName,
                    expectedSceneName = expectedSceneName,
                    mediaState = response.mediaState,
                    mediaDurationMs = response.mediaDuration?.toLong(),
                    mediaCursorMs = response.mediaCursor?.toLong(),
                    forceResync = forceResync,
                )
            }
        } catch (t: Throwable) {
            logger.warn("Failed to query GetMediaInputStatus for '$inputName': ${t.localizedMessage}")
        }
    }

    internal fun processMediaInputStatus(
        inputName: String,
        expectedSceneName: String = OBSState.currentScene.name,
        mediaState: MediaState?,
        mediaDurationMs: Long?,
        mediaCursorMs: Long?,
        forceResync: Boolean = false,
    ) {
        if (!Config.liveMediaSyncEnabled || Config.remoteSyncClientEnabled) {
            return
        }

        val currentScene = OBSState.currentScene
        if (currentScene.name != expectedSceneName) {
            return
        }

        val source = currentScene.sources.find { it.name == inputName } ?: return
        val state = mediaState ?: MediaState.NONE
        val durationMs = mediaDurationMs?.takeIf { it > 0L }
        val cursorMs = mediaCursorMs?.takeIf { it >= 0L }

        val prevInfo: MediaPlaybackInfo?
        val effectiveDurationMs: Long?
        val jumpedBackwards: Boolean
        val primarySource: TSource?
        val primaryInfo: MediaPlaybackInfo?
        val wasActivePlayback: Boolean

        synchronized(lock) {
            if (trackedSceneName != expectedSceneName) {
                return
            }

            prevInfo = mediaStatusByInput[inputName]
            effectiveDurationMs = durationMs ?: prevInfo?.durationMillis
            val prevCursorMs = prevInfo?.cursorMillis
            jumpedBackwards = cursorMs != null && prevCursorMs != null &&
                (cursorMs + LOOP_BACKWARD_THRESHOLD_MS < prevCursorMs)

            mediaStatusByInput[inputName] = MediaPlaybackInfo(
                inputName = inputName,
                mediaState = state,
                durationMillis = effectiveDurationMs,
                cursorMillis = cursorMs ?: if (state == MediaState.ENDED) effectiveDurationMs else prevCursorMs,
            )

            if (isActivePlaybackState(state)) {
                hasActiveMediaPlayback = true
            }
            wasActivePlayback = hasActiveMediaPlayback

            primarySource = selectPrimaryMediaSourceLocked(currentScene)
            activeInputName = primarySource?.name
            primaryInfo = primarySource?.let { mediaStatusByInput[it.name] }
        }

        // Update source duration if auto-calculation is enabled and we got a valid duration
        if (Config.autoCalculateSceneLimitsBySources && durationMs != null) {
            maybeUpdateSourceDuration(currentScene, source, durationMs)
        }

        if (primarySource == null || primaryInfo == null) {
            return
        }

        applyMediaPlaybackToTimer(
            source = primarySource,
            info = primaryInfo,
            wasActivePlayback = wasActivePlayback,
            forceResync = forceResync || (primarySource.name == inputName && jumpedBackwards),
        )
    }

    fun stop() {
        stopPolling()
        synchronized(lock) {
            mediaStatusByInput.clear()
            trackedSceneName = ""
            activeInputName = null
            hasActiveMediaPlayback = false
        }
    }

    private fun stopPolling() {
        synchronized(lock) {
            pollGeneration++
            pollTask?.cancel(false)
            pollTask = null
        }
    }

    private fun startPolling(sceneName: String) {
        val generation: Long
        synchronized(lock) {
            if (trackedSceneName != sceneName) {
                return
            }
            pollGeneration++
            generation = pollGeneration
            pollTask?.cancel(false)
            pollTask = pollExecutor.scheduleAtFixedRate(
                { pollTick(sceneName, generation) },
                POLL_INTERVAL_MS,
                POLL_INTERVAL_MS,
                TimeUnit.MILLISECONDS,
            )
        }
    }

    internal fun pollTick(sceneName: String, expectedGeneration: Long) {
        try {
            if (!Config.liveMediaSyncEnabled || Config.remoteSyncClientEnabled) {
                stopPolling()
                return
            }
            if (OBSState.connectionStatus != OBSConnectionStatus.CONNECTED) {
                return
            }

            val currentScene = OBSState.currentScene
            val shouldPoll = synchronized(lock) {
                expectedGeneration == pollGeneration &&
                    trackedSceneName == sceneName &&
                    currentScene.name == sceneName
            }
            if (!shouldPoll) {
                return
            }

            val sources = snapshotSources(currentScene)
            if (sources.isEmpty()) {
                return
            }

            sources.forEach { source ->
                queryMediaStatus(source.name, sceneName, forceResync = false)
            }
        } catch (t: Throwable) {
            logger.warn("Error during media sync poll tick for '$sceneName': ${t.localizedMessage}")
        }
    }

    private fun loadCurrentSceneItems(scene: TScene) {
        if (OBSState.connectionStatus != OBSConnectionStatus.CONNECTED) {
            return
        }

        scene.sourcesAreLoading = true
        try {
            sceneItemListRequester.invoke(scene.name) { response ->
                response.sceneItems.forEach { item ->
                    if (item.sourceType == "OBS_SOURCE_TYPE_INPUT" && ObsSceneProcessor.isVideoSourceKind(item.inputKind)) {
                        if (scene.sources.none { it.name == item.sourceName }) {
                            scene.sources.add(
                                TSource(
                                    name = item.sourceName,
                                    kind = item.inputKind ?: "unknown",
                                    sceneItemId = item.sceneItemId,
                                )
                            )
                        }
                    }
                }
                scene.sourcesAreLoaded = true
                scene.sourcesAreLoading = false

                scene.sources.filter { !it.settingsLoaded && !it.settingsAreLoading }.forEach { source ->
                    loadSourceLoopAndSettings(scene, source)
                }

                onSceneSourcesLoaded(scene)
            }
        } catch (t: Throwable) {
            scene.sourcesAreLoading = false
            logger.warn("Failed to load scene items for '${scene.name}': ${t.localizedMessage}")
        }
    }

    private fun loadSourceLoopAndSettings(scene: TScene, source: TSource) {
        if (OBSState.connectionStatus != OBSConnectionStatus.CONNECTED) {
            return
        }
        source.settingsAreLoading = true
        try {
            inputSettingsRequester.invoke(source.name) { response ->
                if (Config.autoCalculateSceneLimitsBySources) {
                    ObsSceneProcessor.processGetInputSettingsResponse(source, response)
                } else {
                    ObsSceneProcessor.applyLoopSettingsFromInputSettings(source, response)
                    source.settingsLoaded = true
                    source.settingsAreLoading = false
                }
                if (scene.name == OBSState.currentScene.name) {
                    queryMediaStatus(source.name, scene.name, forceResync = false)
                }
            }
        } catch (t: Throwable) {
            source.settingsAreLoading = false
            logger.warn("Failed to load input settings for '${source.name}': ${t.localizedMessage}")
        }
    }

    private fun querySceneSources(scene: TScene, sources: List<TSource>, forceResync: Boolean) {
        sources.forEach { source ->
            if (!source.settingsLoaded && !source.settingsAreLoading) {
                loadSourceLoopAndSettings(scene, source)
            }
            queryMediaStatus(source.name, scene.name, forceResync = forceResync)
        }
    }

    private fun maybeUpdateSourceDuration(scene: TScene, source: TSource, durationMs: Long) {
        val isMultiPlaylistVlcSummed = source.kind == "vlc_source" &&
            (source.playlist?.entries?.size ?: 0) > 1 &&
            Config.sumVlcPlaylistSourceLengths &&
            (source.file?.duration ?: 0) > 0

        if (isMultiPlaylistVlcSummed) {
            return
        }

        val durationSec = millisToDurationSeconds(durationMs)
        if (durationSec <= 0) {
            return
        }

        val shouldUpdate = source.file == null ||
            source.file!!.duration <= 0 ||
            !isAddressLocalhost(Config.obsHost)

        if (!shouldUpdate) {
            return
        }

        val previousDuration = source.file?.duration ?: 0
        if (previousDuration != durationSec) {
            val file = source.file ?: TVideoFile(name = source.name)
            file.duration = durationSec
            source.file = file
            source.settingsLoaded = true
            source.settingsAreLoading = false
            AppState.onSceneTimeLimitUpdated(scene)
        }
    }

    private fun applyMediaPlaybackToTimer(
        source: TSource,
        info: MediaPlaybackInfo,
        wasActivePlayback: Boolean,
        forceResync: Boolean,
    ) {
        val isMultiPlaylistVlcSummed = source.kind == "vlc_source" &&
            (source.playlist?.entries?.size ?: 0) > 1 &&
            Config.sumVlcPlaylistSourceLengths &&
            (source.file?.duration ?: 0) > 0

        when (info.mediaState) {
            MediaState.PLAYING -> {
                if (isMultiPlaylistVlcSummed) {
                    OBSSceneTimer.resume()
                    return
                }
                OBSSceneTimer.syncToMedia(
                    cursorMillis = info.cursorMillis ?: 0L,
                    isPlaying = true,
                    forceResync = forceResync,
                )
            }

            MediaState.PAUSED, MediaState.BUFFERING, MediaState.OPENING -> {
                val posMs = info.cursorMillis ?: OBSSceneTimer.getElapsedMillis()
                OBSSceneTimer.syncToMedia(
                    cursorMillis = posMs,
                    isPlaying = false,
                    forceResync = true,
                )
            }

            MediaState.ENDED -> {
                if (isMultiPlaylistVlcSummed) {
                    return
                }
                val fallbackDurationMs = (source.file?.duration ?: 0) * 1000L
                val endMs = info.durationMillis ?: fallbackDurationMs
                val posMs = info.cursorMillis?.takeIf { it > 0L } ?: endMs
                if (wasActivePlayback || posMs > 0L) {
                    OBSSceneTimer.syncToMedia(
                        cursorMillis = posMs,
                        isPlaying = false,
                        forceResync = true,
                    )
                }
            }

            MediaState.STOPPED, MediaState.NONE -> {
                if (wasActivePlayback) {
                    OBSSceneTimer.syncToMedia(
                        cursorMillis = info.cursorMillis ?: 0L,
                        isPlaying = false,
                        forceResync = true,
                    )
                }
            }

            MediaState.ERROR, MediaState.UNKNOWN -> Unit
        }
    }

    private fun selectPrimaryMediaSourceLocked(scene: TScene): TSource? {
        val candidates = scene.sources.filter { mediaStatusByInput.containsKey(it.name) }
        if (candidates.isEmpty()) {
            return null
        }

        return candidates.maxWithOrNull(
            compareBy<TSource>(
                { statePriority(mediaStatusByInput[it.name]?.mediaState) },
                { mediaStatusByInput[it.name]?.durationMillis ?: ((it.file?.duration ?: 0) * 1000L) },
                { if (it.name == activeInputName) 1 else 0 },
            )
        )
    }

    private fun statePriority(state: MediaState?): Int = when (state) {
        MediaState.PLAYING -> 4
        MediaState.PAUSED -> 3
        MediaState.BUFFERING, MediaState.OPENING -> 2
        MediaState.ENDED -> 1
        else -> 0
    }

    private fun isActivePlaybackState(state: MediaState): Boolean =
        state == MediaState.PLAYING ||
            state == MediaState.PAUSED ||
            state == MediaState.BUFFERING ||
            state == MediaState.OPENING

    internal fun currentPollGeneration(): Long = synchronized(lock) { pollGeneration }

    private fun snapshotSources(scene: TScene): List<TSource> = try {
        scene.sources.toList()
    } catch (_: ConcurrentModificationException) {
        emptyList()
    }

    internal fun millisToDurationSeconds(durationMs: Long): Int {
        if (durationMs <= 0L) return 0
        if (durationMs < 1000L) return 1
        return (durationMs / 1000L).toInt()
    }
}
