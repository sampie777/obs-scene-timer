package nl.sajansen.obsscenetimer.objects

import com.google.gson.Gson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TSceneTest {

    @Test
    fun testMaxVideoLengthWithoutVideoSources() {
        val scene = TScene()
        val sources: ArrayList<TSource> = ArrayList()
        scene.sources = sources

        sources.add(TSource())
        sources.add(TSource())
        sources.add(TSource())

        assertEquals(0, scene.maxVideoLength())
    }

    @Test
    fun testMaxVideoLengthWithVideoSources() {
        val scene = TScene()
        val sources: ArrayList<TSource> = ArrayList()
        scene.sources = sources

        sources.add(TSource())
        sources.add(TSource())
        sources.add(TSource())

        sources[0].file = TVideoFile(duration = 15)
        sources[1].file = TVideoFile(duration = 91)
        sources[2].file = TVideoFile(duration = 0)

        assertEquals(91, scene.maxVideoLength())
    }

    @Test
    fun testJsonRoundTripPreservesAutoAdvanceToNextScene() {
        val scene = TScene("Intro", timeLimit = 30).apply {
            addToGroup(1)
            autoAdvanceToNextScene = true
        }

        val json = Gson().toJson(scene.toJson())
        val restored = TScene.fromJson(Gson().fromJson(json, Json.TScene::class.java))

        assertEquals("Intro", restored.name)
        assertEquals(30, restored.timeLimit)
        assertEquals(setOf(1), restored.groups)
        assertTrue(restored.autoAdvanceToNextScene)
    }

    @Test
    fun testLegacyJsonWithoutAutoAdvanceDefaultsToFalse() {
        val legacyJson = """{"name":"Intro","timeLimit":30,"groups":[1]}"""
        val restored = TScene.fromJson(Gson().fromJson(legacyJson, Json.TScene::class.java))

        assertEquals("Intro", restored.name)
        assertEquals(30, restored.timeLimit)
        assertEquals(setOf(1), restored.groups)
        assertFalse(restored.autoAdvanceToNextScene)
    }
}