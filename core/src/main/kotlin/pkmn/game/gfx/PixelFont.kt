package pkmn.game.gfx

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.TextureRegion
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Bitmap font from a glyph grid (white glyphs, tinted at draw time). Characters in [widths] advance by that many pixels, others by
 * [cellW]; glyphs are drawn [offsetY] px from the y asked for.
 */
class PixelFont(private val glyphs: Map<Char, TextureRegion>, val cellW: Int, val cellH: Int,
                private val widths: Map<Char, Int> = emptyMap(), private val offsetY: Int = 0) {
    val lineHeight get() = cellH

    fun glyph(c: Char): TextureRegion? = glyphs[c]

    /** The character the sheet draws for [c]. */
    private fun drawn(c: Char): Char = if (c in glyphs) c else mapFallback(c).takeIf { it in glyphs } ?: '?'

    fun advance(c: Char): Int = widths[drawn(c)] ?: cellW

    fun width(s: String): Int = s.sumOf { if (it == '\n') 0 else advance(it) }

    fun draw(r: Renderer, s: String, x: Int, y: Int, color: Color): Int {
        var cx = x
        var cy = y
        r.tint(color) {
            for (ch in s) {
                if (ch == '\n') { cx = x; cy += cellH; continue }
                val g = glyphs[drawn(ch)]
                if (g != null && ch != ' ') r.draw(g, cx, cy + offsetY)
                cx += advance(ch)
            }
        }
        return cx - x
    }

    private fun mapFallback(c: Char): Char = when (c) {
        'é', 'è', 'ê' -> 'é'; 'É' -> 'É'; '’', '‘' -> '\''; '“', '”' -> '"'; '–', '—' -> '-'
        else -> c
    }

    /** Splits text into lines no wider than [maxWidth] pixels, respecting explicit newlines; a word wider than a line is cut. */
    fun wrap(text: String, maxWidth: Int): List<String> {
        val out = ArrayList<String>()
        for (para in text.split('\n')) {
            var line = StringBuilder()
            for (word in para.split(' ')) {
                if (line.isEmpty()) line.append(word)
                else if (width("$line $word") <= maxWidth) line.append(' ').append(word)
                else { out.add(line.toString()); line = StringBuilder(word) }
                while (line.length > 1 && width(line.toString()) > maxWidth) {
                    var n = line.length - 1
                    while (n > 1 && width(line.substring(0, n)) > maxWidth) n--
                    out.add(line.substring(0, n)); line = StringBuilder(line.substring(n))
                }
            }
            out.add(line.toString())
        }
        return out
    }

    companion object {
        /** Loads `<base>.json` + the white variant texture (falls back to the base png). */
        fun load(base: String): PixelFont? {
            val meta = Gdx.files.internal("$base.json")
            if (!meta.exists()) return null
            val o = Json.parseToJsonElement(meta.readString()).jsonObject
            val white = Gdx.files.internal("${base}_white.png").takeIf { it.exists() } ?: Gdx.files.internal("$base.png")
            if (!white.exists()) return null
            val tex = Texture(white).also { it.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest) }
            val cw = o["cellW"]!!.jsonPrimitive.int
            val ch = o["cellH"]!!.jsonPrimitive.int
            val cols = o["columns"]!!.jsonPrimitive.int
            val chars = o["chars"]!!.jsonPrimitive.content
            val map = HashMap<Char, TextureRegion>()
            chars.forEachIndexed { i, c -> map[c] = TextureRegion(tex, (i % cols) * cw, (i / cols) * ch, cw, ch) }
            val widths = o["widths"]?.jsonArray?.let { w -> chars.indices.associate { chars[it] to w[it].jsonPrimitive.int } }.orEmpty()
            return PixelFont(map, cw, ch, widths, o["offsetY"]?.jsonPrimitive?.int ?: 0)
        }

        /** Minimal generated font used only if the font asset is missing (draws boxes for glyphs). */
        fun fallback(assets: Assets): PixelFont {
            val map = HashMap<Char, TextureRegion>()
            for (c in ' '..'~') map[c] = TextureRegion(assets.whitePixel.texture, 0, 0, 1, 1)
            return PixelFont(map, 8, 8)
        }
    }
}
