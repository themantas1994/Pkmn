package pkmn.game.battle

import pkmn.engine.data.Dex
import pkmn.game.battle.IdleFx.Profile
import kotlin.math.abs
import kotlin.test.*

class IdleFxTest {
    private val dex = Dex.loadDefault()
    private val phases = (0..200).map { it / 100f }

    @Test
    fun `profiles follow the species and never change`() {
        assertEquals(Profile.BOB, IdleFx.profile(dex.species("gastly")))
        assertEquals(Profile.SWAY, IdleFx.profile(dex.species("arbok")))
        assertEquals(Profile.BREATHE, IdleFx.profile(dex.species("pikachu")))
        assertEquals(Profile.BREATHE, IdleFx.profile(null))
        assertEquals(IdleFx.startPhase("pikachu"), IdleFx.startPhase("pikachu"))
        assertNotEquals(IdleFx.startPhase("pikachu"), IdleFx.startPhase("snorlax"))
        dex.species.keys.forEach { assertTrue(IdleFx.startPhase(it) in 0f..1f) }
    }

    @Test
    fun `motion stays small and the feet stay put`() {
        for (t in phases) for (p in Profile.entries) {
            assertTrue(abs(IdleFx.stretch(p, t) - 1f) <= 0.0201f)
            assertTrue(abs(IdleFx.lift(p, t)) <= 2)
            assertEquals(0, IdleFx.shift(p, t, 0f))
            assertTrue(abs(IdleFx.shift(p, t, 1f)) <= 1)
        }
        assertTrue(phases.any { IdleFx.shift(Profile.SWAY, it, 1f) != 0 } && phases.any { IdleFx.lift(Profile.BOB, it) != 0 })
    }

    @Test
    fun `status and low HP slow the idle and freeze stops it`() {
        val normal = IdleFx.rate(null, 1f)
        assertEquals(normal / 2, IdleFx.rate("slp", 1f))
        assertEquals(0f, IdleFx.rate("frz", 0.1f))
        assertTrue(IdleFx.rate(null, 0.2f) < normal)
        assertEquals(normal, IdleFx.rate("psn", 0.25f))
    }
}
