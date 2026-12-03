package nl.sajansen.obsscenetimer.obs

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import io.obswebsocket.community.client.message.Message
import io.obswebsocket.community.client.message.MessageSerialization
import io.obswebsocket.community.client.message.OperationCodeSerialization
import io.obswebsocket.community.client.message.event.Event
import io.obswebsocket.community.client.message.event.EventIntentSerialization
import io.obswebsocket.community.client.message.event.EventSerialization
import io.obswebsocket.community.client.message.request.Request
import io.obswebsocket.community.client.message.request.RequestSerialization
import io.obswebsocket.community.client.message.response.RequestResponse
import io.obswebsocket.community.client.message.response.RequestResponseSerialization
import io.obswebsocket.community.client.model.MediaState
import io.obswebsocket.community.client.translator.MessageTranslator
import java.lang.reflect.Type
import java.util.Locale

class ObsGsonMessageTranslator : MessageTranslator {
    private val gson: Gson = GsonBuilder()
        .registerTypeAdapter(Message.OperationCode::class.java, OperationCodeSerialization())
        .registerTypeAdapter(Message::class.java, MessageSerialization())
        .registerTypeAdapter(Event::class.java, EventSerialization())
        .registerTypeAdapter(Event.Intent::class.java, EventIntentSerialization())
        .registerTypeAdapter(Request::class.java, RequestSerialization())
        .registerTypeAdapter(RequestResponse::class.java, RequestResponseSerialization())
        .registerTypeAdapter(MediaState::class.java, MediaStateDeserializer())
        .create()

    override fun <T : Any?> fromJson(json: String?, clazz: Type?): T {
        return gson.fromJson(json, clazz)
    }

    override fun toJson(obj: Any?): String {
        return gson.toJson(obj)
    }

    internal class MediaStateDeserializer : JsonDeserializer<MediaState> {
        override fun deserialize(
            json: JsonElement?,
            typeOfT: Type?,
            context: JsonDeserializationContext?,
        ): MediaState {
            if (json == null || json.isJsonNull) {
                return MediaState.NONE
            }

            val raw = try {
                json.asString.trim()
            } catch (_: Exception) {
                return MediaState.UNKNOWN
            }
            if (raw.isEmpty()) {
                return MediaState.UNKNOWN
            }

            val normalized = raw
                .uppercase(Locale.ROOT)
                .removePrefix("OBS_MEDIA_STATE_")

            return MediaState.values().find { it.name == normalized } ?: MediaState.UNKNOWN
        }
    }
}
