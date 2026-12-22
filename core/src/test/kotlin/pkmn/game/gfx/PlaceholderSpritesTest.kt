package pkmn.game.gfx

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import pkmn.engine.data.Dex

class PlaceholderSpritesTest {
    private val dex: Dex by lazy { Dex.loadDefault() }
    private val kinds = listOf("front", "back", "front-shiny", "back-shiny", "icon")

    private fun render(id: String, kind: String) = PlaceholderSprites.render(id, kind, dex.speciesOrNull(id))

    @Test
    fun aSpeciesAlwaysGivesTheSameBytes() {
        for (id in listOf("bulbasaur", "rattata", "onix", "pidgey", "wailord", "missing-species")) for (kind in kinds) {
            val a = render(id, kind); val b = render(id, kind)
            assertContentEquals(a.pixels, b.pixels, "$id $kind")
            assertContentEquals(a.palette, b.palette, "$id $kind")
        }
    }

    @Test
    fun everySpeciesFitsTheCanvasWithAtMostFifteenShadedColours() {
        for (sp in dex.species.values) for (kind in listOf("front", "back")) {
            val img = render(sp.id, kind)
            assertEquals(96, img.size)
            val used = img.pixels.map { img.palette[it.toInt()] }.filter { it and 0xFF != 0 }.toSet()
            assertTrue(used.size in 5..15, "${sp.id} $kind uses ${used.size} colours")
            assertTrue(img.pixels[0] == 0.toByte() && img.pixels[95] == 0.toByte(), "${sp.id} $kind touches the corners")
        }
        assertEquals(32, render("pikachu", "icon").size)
    }

    /** Opaque rows of the canvas (the dex number sits level with the feet, so it does not add height). */
    private fun height(id: String): Int {
        val img = render(id, "front")
        val rows = (0 until img.size).filter { y -> (0 until img.size).any { x -> img.pixels[y * img.size + x] != 0.toByte() } }
        return rows.last() - rows.first() + 1
    }

    @Test
    fun tallerSpeciesStandTallerOnTheCanvas() {
        val small = dex.species.values.first { it.heightm < 0.4 && Silhouettes.classify(it) == Archetype.BIRD }
        val big = dex.species.values.first { it.heightm > 2.5 && Silhouettes.classify(it) == Archetype.BIRD }
        assertTrue(height(big.id) > height(small.id) * 3 / 2, "${big.id} ${height(big.id)} vs ${small.id} ${height(small.id)}")
    }

    @Test
    fun backViewsDifferAndShinyOnlySwapsThePalette() {
        for (id in listOf("bulbasaur", "charmander", "squirtle", "eevee", "gyarados")) {
            val front = render(id, "front"); val back = render(id, "back")
            assertFalse(front.pixels.contentEquals(back.pixels), "$id back equals front")
            // not merely the front mirrored without a face
            val mirrored = ByteArray(front.pixels.size) { front.pixels[it - it % 96 + 95 - it % 96] }
            assertTrue(back.pixels.indices.count { back.pixels[it] != mirrored[it] } > 100, "$id back is only a mirror")
            for (kind in listOf("front", "back")) {
                val plain = render(id, kind); val shiny = render(id, "$kind-shiny")
                assertContentEquals(plain.pixels, shiny.pixels, "$id $kind: shiny must be a palette swap")
                assertFalse(plain.palette.contentEquals(shiny.palette), "$id $kind: shiny palette equals the plain one")
            }
        }
    }

    @Test
    fun speciesOfOneBodyPlanDoNotLookAlike() {
        val sheet = dex.species.values.filter { it.id == it.baseSpecies && it.num in 1..151 }
        val distinct = sheet.map { render(it.id, "front").let { i -> i.pixels.toList() to i.palette.toList() } }.toSet()
        assertEquals(sheet.size, distinct.size)
    }
}
