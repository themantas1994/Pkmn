package pkmn.game.battle

import pkmn.game.anim.AnimationPlayer
import kotlin.test.*

class BattleCameraTest {
    private fun assertRest(c: BattleCamera) { assertEquals(1f, c.zoom); assertEquals(BattleCamera.CX, c.x); assertEquals(BattleCamera.CY, c.y) }

    @Test
    fun `scene points keep their place at rest and the focus is centred when zoomed`() {
        val c = BattleCamera(); val a = AnimationPlayer()
        assertEquals(196f to 50f, c.toScreen(196f, 50f))
        c.play(a, "cam", 1f, 1.3f, 130f, 80f); a.update(0.5f)
        assertEquals(BattleCamera.CX to BattleCamera.CY, c.toScreen(130f, 80f))
    }

    private fun assertInside(c: BattleCamera) {
        val hw = BattleCamera.W / (2 * c.zoom); val hh = BattleCamera.H / (2 * c.zoom)
        assertTrue(c.zoom in 1f..BattleCamera.MAX_ZOOM, "zoom ${c.zoom}")
        assertTrue(c.x - hw >= -0.001f && c.x + hw <= BattleCamera.W + 0.001f, "x ${c.x} at ${c.zoom}")
        assertTrue(c.y - hh >= -0.001f && c.y + hh <= BattleCamera.H + 0.001f, "y ${c.y} at ${c.zoom}")
    }

    @Test
    fun `extreme targets never show an edge and the camera returns to rest`() {
        for ((tx, ty) in listOf(-999f to -999f, 999f to 999f, 196f to 50f, 64f to 112f)) {
            val c = BattleCamera(); val a = AnimationPlayer()
            c.play(a, "cam", 1f, 9f, tx, ty)
            var peak = 1f
            repeat(70) { a.update(1 / 60f); assertInside(c); peak = maxOf(peak, c.zoom) }
            assertEquals(BattleCamera.MAX_ZOOM, peak)
            assertRest(c)
        }
    }

    @Test
    fun `a newer clip takes over without a jump and the older one cannot reset it`() {
        val c = BattleCamera(); val a = AnimationPlayer()
        c.play(a, "attack", 0.5f, 1.2f, 196f, 50f)
        repeat(20) { a.update(1 / 60f) }
        val z = c.zoom; val x = c.x
        c.play(a, "hit", 1f, 1.3f, 64f, 112f)
        assertEquals(z, c.zoom); assertEquals(x, c.x, 0.01f)
        repeat(20) { a.update(1 / 60f) } // the first clip has ended by now
        assertTrue(c.zoom > 1.2f)
        repeat(60) { a.update(1 / 60f) }
        assertRest(c)
    }

    @Test
    fun `no camera motion with animations off, and turning them off or skipping mid-clip gives the wide shot`() {
        val c = BattleCamera(); val a = AnimationPlayer().apply { cosmetic = false }
        c.play(a, "intro", 1f, 1.3f, 0f, 0f, inPart = 0f, outPart = 1f)
        assertRest(c)
        a.cosmetic = true
        c.play(a, "intro", 1f, 1.3f, 0f, 0f, inPart = 0f, outPart = 1f)
        assertEquals(1.3f, c.zoom) // starts zoomed in, before the first update
        a.cosmetic = false; a.update(1 / 60f)
        assertRest(c)
        a.cosmetic = true
        c.play(a, "attack", 1f, 1.3f, 0f, 0f); a.update(0.4f); a.skipAll()
        assertRest(c)
        assertFalse(a.busy)
    }
}
