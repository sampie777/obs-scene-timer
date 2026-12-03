package nl.sajansen.obsscenetimer.mocks

import io.obswebsocket.community.client.message.response.sceneitems.GetSceneItemListResponse
import io.obswebsocket.community.client.model.SceneItem

class GetSceneItemListResponseMock(
    private val items: List<SceneItem> = emptyList(),
    private val isSuccessfulValue: Boolean = true,
) : GetSceneItemListResponse() {
    override fun isSuccessful(): Boolean = isSuccessfulValue
    override fun getSceneItems(): List<SceneItem> = items
}

fun sceneItemMock(
    name: String,
    kind: String = "ffmpeg_source",
    type: String = "OBS_SOURCE_TYPE_INPUT",
    id: Int = 1,
): SceneItem = SceneItem().apply {
    sourceName = name
    inputKind = kind
    sourceType = type
    sceneItemId = id
}
