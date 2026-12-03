package nl.sajansen.obsscenetimer.mocks

import io.obswebsocket.community.client.message.response.mediainputs.GetMediaInputStatusResponse
import io.obswebsocket.community.client.model.MediaState

class GetMediaInputStatusResponseMock(
    private val mediaStateValue: MediaState = MediaState.NONE,
    private val mediaDurationValue: Number? = null,
    private val mediaCursorValue: Number? = null,
    private val isSuccessfulValue: Boolean = true,
) : GetMediaInputStatusResponse() {
    override fun isSuccessful(): Boolean = isSuccessfulValue
    override fun getMediaState(): MediaState = mediaStateValue
    override fun getMediaDuration(): Number? = mediaDurationValue
    override fun getMediaCursor(): Number? = mediaCursorValue
}
