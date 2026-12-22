package pkmn.game.audio

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import pkmn.engine.data.Dex

class SpeciesCryTest {
    private val dex: Dex by lazy { Dex.loadDefault() }
    private fun cry(id: String) = SpeciesCry.render(id, dex.speciesOrNull(id))

    @Test
    fun aSpeciesAlwaysGivesTheSameBytes() {
        for (id in listOf("pikachu", "onix", "gastly", "charizard", "missing-species")) assertContentEquals(cry(id), cry(id), id)
    }

    @Test
    fun everySpeciesHasItsOwnAudibleCryOfTheRightLengthWithoutClipping() {
        val seen = HashMap<Int, String>()
        for (sp in dex.species.values) {
            val pcm = cry(sp.id)
            val seconds = pcm.size.toDouble() / SpeciesCry.SAMPLE_RATE
            assertTrue(seconds in 0.299..1.2, "${sp.id}: $seconds s")
            val peak = pcm.maxOf { abs(it.toInt()) }
            assertTrue(peak in 3000..29000, "${sp.id}: peak $peak") // above 0.9 full scale the soft knee would start to distort
            assertEquals(0, pcm.first().toInt(), sp.id)
            assertEquals(0, pcm.last().toInt(), sp.id)
            val other = seen.put(pcm.contentHashCode(), sp.id)
            assertEquals(null, other, "${sp.id} sounds exactly like $other")
        }
    }

    /** Zero crossings per second, a rough stand-in for pitch. */
    private fun crossings(pcm: ShortArray) = (1 until pcm.size).count { (pcm[it] >= 0) != (pcm[it - 1] >= 0) } * SpeciesCry.SAMPLE_RATE / pcm.size

    @Test
    fun bigSpeciesSoundLowerAndLongerThanSmallOnes() {
        val normals = dex.species.values.filter { it.types == listOf("Normal") }
        val small = normals.filter { it.heightm <= 0.4 && it.weightkg <= 6 }
        val big = normals.filter { it.heightm >= 2.0 && it.weightkg >= 100 }
        assertTrue(small.size >= 3 && big.size >= 3, "${small.size} small, ${big.size} big")
        assertTrue(small.map { crossings(cry(it.id)) }.average() > 1.5 * big.map { crossings(cry(it.id)) }.average())
        assertTrue(big.map { cry(it.id).size }.average() > 1.2 * small.map { cry(it.id).size }.average())
    }

    @Test
    fun theEnginePlaysACryOnceAtTheSfxVolume() {
        val engine = AudioEngine({ null }, output = object : PcmOutput { override fun write(samples: ShortArray, offset: Int, count: Int) {} }, startThread = false)
        val pcm = cry("pikachu")
        val block = ShortArray(engine.blockFrames * 2)
        fun play(volume: Float): Int {
            engine.setSfxVolume(volume)
            engine.playCry(pcm)
            var peak = 0
            var blocks = 0
            do { engine.renderBlock(block); peak = maxOf(peak, block.maxOf { abs(it.toInt()) }); blocks++ } while (engine.isCryActive && blocks < 1000)
            assertFalse(engine.isCryActive)
            return peak
        }
        assertTrue(play(1f) > 3000)
        assertEquals(0, play(0f))
        engine.playCry(pcm); engine.renderBlock(block); engine.stopCry(); engine.renderBlock(block)
        assertFalse(engine.isCryActive)
    }
}
