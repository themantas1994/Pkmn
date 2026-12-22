package pkmn.game.gfx

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Measures and wraps with the committed proportional font's advances (no textures needed). */
class PixelFontTest {
    private val meta = Json.parseToJsonElement(listOf("assets/fonts/pixel8.json", "../assets/fonts/pixel8.json").map(::File).first { it.isFile }.readText()).jsonObject
    private val chars = meta["chars"]!!.jsonPrimitive.content
    private val widths = chars.indices.associate { chars[it] to meta["widths"]!!.jsonArray[it].jsonPrimitive.int }
    private val font = PixelFont(chars.associateWith { com.badlogic.gdx.graphics.g2d.TextureRegion() }, 8, 10, widths)


    @Test
    fun figuresAreTabularSoPaddedNumbersLineUp() {
        val digit = font.advance('0')
        for (c in "123456789\u2007") assertEquals(digit, font.advance(c), "'$c'")
        assertEquals(font.width("119/119"), font.width("\u2007" + "99/\u2007" + "99"))
    }

    @Test
    fun noCharacterIsWiderThanTheOldFixedCellSoNoLayoutCanGrow() {
        for (c in chars) assertTrue(font.advance(c) in 1..8, "'$c' advances ${font.advance(c)}")
        assertTrue(font.width("illicit") < font.width("MMMMMMM"))
    }

    @Test
    fun wrapFillsLinesByPixelsAndCutsOverlongWords() {
        val lines = font.wrap("It is a little windy by the water today.\nStay close to the path!", 100)
        assertTrue(lines.size >= 3 && lines.all { font.width(it) <= 100 }, lines.toString())
        assertEquals("It is a little windy by the water today. Stay close to the path!", lines.joinToString(" "))
        val cut = font.wrap("W".repeat(40), 100)
        assertTrue(cut.all { font.width(it) <= 100 }, cut.toString())
        assertEquals("W".repeat(40), cut.joinToString(""))
    }
}
