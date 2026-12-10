package com.sovereignedge.silentpath

import com.sovereignedge.silentpath.data.ContentPack
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The Google Play edition's pack (play flavor) must stay in step with the full guide: rebuild it with tools/build_play_pack.py. */
class PlayPackTest {
    private fun read(path: String) = listOf("src/$path", "app/src/$path").map(::File).firstOrNull { it.exists() }

    @Test
    fun playPackMatchesTheFullGuide() {
        val full = read("main/assets/content/pack.json") ?: return
        val play = read("play/assets/content/pack.json")
        assertTrue("missing app/src/play/assets/content/pack.json: run tools/build_play_pack.py", play != null)
        val fullPack = ContentPack.parse(full.readText())
        val playPack = ContentPack.parse(play!!.readText())
        assertEquals("pack version differs: rerun tools/build_play_pack.py", fullPack.version, playPack.version)
        val fullTitles = fullPack.rows.map { it.second.title }.toSet()
        val playTitles = playPack.rows.map { it.second.title }.toSet()
        assertTrue("play pack has pages the full guide lacks: ${playTitles - fullTitles}", fullTitles.containsAll(playTitles))
        // Rebuild the Play pack here the way tools/build_play_pack.py does and compare page by page, in order: a
        // reordered story or a stale body under an unchanged title is out of date too.
        val rules = JSONObject(read("../../tools/play_pack.json")!!.readText())
        val dropped = rules.getJSONArray("drop").let { a -> (0 until a.length()).map(a::getString).toSet() }
        assertEquals("play pack is out of date: rerun tools/build_play_pack.py", fullTitles - dropped, playTitles)
        val replace = rules.getJSONArray("replace").let { a ->
            (0 until a.length()).map { i ->
                val pair = a.getJSONArray(i)
                // Python writes a group reference as \1; here it is $1.
                Regex(pair.getString(0), RegexOption.IGNORE_CASE) to pair.getString(1).replace("$", "\\$").replace(Regex("\\\\(\\d)"), "\\$$1")
            }
        }
        fun rewrite(value: Any?): Any? = when (value) {
            is String -> replace.fold(value) { text, (pattern, with) -> pattern.replace(text, with) }
            is JSONArray -> JSONArray().also { out -> for (i in 0 until value.length()) out.put(rewrite(value.get(i))) }
            is JSONObject -> JSONObject().also { out -> for (key in value.keys()) out.put(key, rewrite(value.get(key))) }
            else -> value
        }
        val source = JSONObject(full.readText())
        val kept = JSONArray()
        source.getJSONArray("entries").let { a -> for (i in 0 until a.length()) a.getJSONObject(i).takeIf { it.optString("title") !in dropped }?.let(kept::put) }
        val expected = ContentPack.parse((rewrite(source.put("entries", kept)) as JSONObject).toString())
        assertEquals("play pack pages are in a different order: rerun tools/build_play_pack.py", expected.rows.map { it.second.title }, playPack.rows.map { it.second.title })
        for ((want, have) in expected.rows.zip(playPack.rows)) {
            assertEquals("play pack page '${want.second.title}' is out of date: rerun tools/build_play_pack.py", want, have)
        }
        val text = play.readText().lowercase()
        for (word in listOf("child", "underage", "pedo")) assertTrue("play pack mentions '$word'", word !in text)
    }
}
