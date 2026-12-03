package nl.sajansen.obsscenetimer.obs

import io.obswebsocket.community.client.message.Message
import io.obswebsocket.community.client.message.event.mediainputs.MediaInputActionTriggeredEvent
import io.obswebsocket.community.client.message.event.mediainputs.MediaInputPlaybackStartedEvent
import io.obswebsocket.community.client.message.request.mediainputs.GetMediaInputStatusRequest
import io.obswebsocket.community.client.message.response.mediainputs.GetMediaInputStatusResponse
import io.obswebsocket.community.client.model.MediaState
import kotlin.test.*

class ObsGsonMessageTranslatorTest {
    private val translator = ObsGsonMessageTranslator()

    @Test
    fun testDeserializesAllObsV5MediaStateValuesInGetMediaInputStatusResponse() {
        val states = mapOf(
            "OBS_MEDIA_STATE_NONE" to MediaState.NONE,
            "OBS_MEDIA_STATE_PLAYING" to MediaState.PLAYING,
            "OBS_MEDIA_STATE_OPENING" to MediaState.OPENING,
            "OBS_MEDIA_STATE_BUFFERING" to MediaState.BUFFERING,
            "OBS_MEDIA_STATE_PAUSED" to MediaState.PAUSED,
            "OBS_MEDIA_STATE_STOPPED" to MediaState.STOPPED,
            "OBS_MEDIA_STATE_ENDED" to MediaState.ENDED,
            "OBS_MEDIA_STATE_ERROR" to MediaState.ERROR,
            "playing" to MediaState.PLAYING,
            "UNEXPECTED_STATE" to MediaState.UNKNOWN,
        )

        states.forEach { (rawState, expectedEnum) ->
            val json = """
                {
                  "op": 7,
                  "d": {
                    "requestType": "GetMediaInputStatus",
                    "requestId": "req-1",
                    "requestStatus": {
                      "result": true,
                      "code": 100
                    },
                    "responseData": {
                      "mediaState": "$rawState",
                      "mediaDuration": 60000,
                      "mediaCursor": 12500
                    }
                  }
                }
            """.trimIndent()

            val message = translator.fromJson<Message>(json, Message::class.java)
            assertTrue(message is GetMediaInputStatusResponse, "Expected GetMediaInputStatusResponse for $rawState")
            assertEquals(expectedEnum, message.mediaState, "Mismatch for raw mediaState=$rawState")
            assertEquals(60000L, message.mediaDuration?.toLong())
            assertEquals(12500L, message.mediaCursor?.toLong())
        }
    }

    @Test
    fun testDeserializesNullMediaStateToNone() {
        val json = """
            {
              "op": 7,
              "d": {
                "requestType": "GetMediaInputStatus",
                "requestId": "req-2",
                "requestStatus": {
                  "result": true,
                  "code": 100
                },
                "responseData": {
                  "mediaState": null,
                  "mediaDuration": null,
                  "mediaCursor": null
                }
              }
            }
        """.trimIndent()

        val message = translator.fromJson<Message>(json, Message::class.java)
        assertTrue(message is GetMediaInputStatusResponse)
        assertNull(message.mediaDuration)
        assertNull(message.mediaCursor)
    }

    @Test
    fun testDeserializesMediaInputEventsAndSerializesRequest() {
        val actionJson = """
            {
              "op": 5,
              "d": {
                "eventType": "MediaInputActionTriggered",
                "eventIntent": 256,
                "eventData": {
                  "inputName": "MyVideo",
                  "mediaAction": "OBS_WEBSOCKET_MEDIA_INPUT_ACTION_PLAY"
                }
              }
            }
        """.trimIndent()

        val actionEvent = translator.fromJson<Message>(actionJson, Message::class.java)
        assertTrue(actionEvent is MediaInputActionTriggeredEvent)
        assertEquals("MyVideo", actionEvent.inputName)
        assertEquals("OBS_WEBSOCKET_MEDIA_INPUT_ACTION_PLAY", actionEvent.mediaAction)

        val startedJson = """
            {
              "op": 5,
              "d": {
                "eventType": "MediaInputPlaybackStarted",
                "eventIntent": 256,
                "eventData": {
                  "inputName": "MyVideo"
                }
              }
            }
        """.trimIndent()

        val startedEvent = translator.fromJson<Message>(startedJson, Message::class.java)
        assertTrue(startedEvent is MediaInputPlaybackStartedEvent)
        assertEquals("MyVideo", startedEvent.inputName)

        val requestJson = translator.toJson(GetMediaInputStatusRequest.builder().inputName("MyVideo").build())
        assertTrue(requestJson.contains("GetMediaInputStatus"))
        assertTrue(requestJson.contains("MyVideo"))
    }
}
