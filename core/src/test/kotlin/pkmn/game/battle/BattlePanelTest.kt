package pkmn.game.battle

import pkmn.game.DisplayLayout
import pkmn.game.gfx.Renderer
import pkmn.game.input.Button
import pkmn.game.input.InputState
import pkmn.game.input.PanelView
import pkmn.game.input.TouchControls
import kotlin.test.*

class BattlePanelTest {
    private val four = List(4) { BattlePanel.Move("MOVE$it", "Fire", "5/5", true) }

    private fun assertSound(v: PanelView) {
        for (b in v.buttons) {
            assertTrue(b.x >= 0 && b.y >= 0 && b.x + b.w <= PanelView.W && b.y + b.h <= PanelView.H, "${b.label} outside the panel")
            assertTrue(b.w >= 48 && b.h >= 34, "${b.label} too small to tap")
            assertSame(b, v.hit(b.x + b.w / 2f, b.y + b.h / 2f), "${b.label} is covered")
        }
        for (a in v.buttons) for (b in v.buttons) if (a !== b)
            assertTrue(a.x + a.w <= b.x || b.x + b.w <= a.x || a.y + a.h <= b.y || b.y + b.h <= a.y, "${a.label} overlaps ${b.label}")
    }

    @Test
    fun `action buttons are exactly the battle menu's entries and select the same cursor`() {
        for (gimmick in listOf(false, true)) for (link in listOf(false, true)) {
            val labels = BattleMenus.actions(gimmick, link)
            val v = BattlePanel.actions(labels, 0)
            assertSound(v)
            assertEquals(labels.withIndex().map { it.index to it.value }, v.buttons.map { it.select!! to it.label }.sortedBy { it.first })
            assertTrue(v.buttons.all { it.press == Button.A })
            assertEquals("FIGHT", v.buttons.maxBy { it.w * it.h }.label)
        }
    }

    @Test
    fun `move, gimmick, prompt and message panels press the keyboard's buttons`() {
        for (n in 1..4) for (g in listOf(null, "MEGA EVOLVE")) {
            val v = BattlePanel.moves(four.take(n), 0, g)
            assertSound(v)
            assertEquals((0 until n).toList(), v.buttons.mapNotNull { it.select })
            assertEquals(Button.B, v.buttons.single { it.label == "BACK" }.press)
            assertEquals(if (g == null) 0 else 1, v.buttons.count { it.press == Button.SELECT })
        }
        for (n in 1..5) assertSound(BattlePanel.gimmicks(List(n) { "G$it" }, 0))
        val yn = BattlePanel.yesNo(1)
        assertSound(yn)
        assertEquals(listOf("YES" to 0, "NO" to 1), yn.buttons.map { it.label to it.select })
        assertEquals(Button.B, BattlePanel.message(skip = true).buttons.single().press)
        assertEquals(Button.A, BattlePanel.message(skip = false).elsewhere)
        assertNull(BattlePanel.moves(four, 0, null).elsewhere, "a tap beside the moves must not pick one")
    }

    @Test
    fun `the panel fits under the game view on phones and is absent elsewhere`() {
        for ((w, h) in listOf(540 to 1080, 720 to 1280, 720 to 1600, 1080 to 1920, 1080 to 2400, 1440 to 3120)) for (mode in listOf("AUTO", "CRISP", "FILL")) {
            val below = DisplayLayout.compute(w, h, true, mode, true).y
            val s = DisplayLayout.panelScale(w, h, true, below)
            assertTrue(s >= 1 && s * PanelView.W <= w && s * PanelView.H <= below, "${w}x$h $mode scale $s below $below")
        }
        assertEquals(0, DisplayLayout.panelScale(1080, 2400, false, 1400f))
        assertEquals(0, DisplayLayout.panelScale(2400, 1080, true, 0f))
        assertEquals(224, Renderer.H)
    }

    @Test
    fun `a finger that was down when the panel changes presses nothing underneath`() {
        val t = TouchControls().apply { a.set(0f, 0f, 100f, 100f) }
        val input = InputState().apply { touch = t }
        t.setPointer(0, 50f, 50f); input.update(0.016f)
        assertTrue(input.pressed(Button.A))
        t.panelShown = true; input.update(0.016f)
        assertFalse(input.pressed(Button.A))
        t.panelShown = false; input.update(0.016f)
        assertFalse(input.pressed(Button.A))
    }

    @Test
    fun `party panel offers every member and drops back only when a choice is forced`() {
        for (n in 1..6) for (back in listOf(true, false)) {
            val v = BattlePanel.party(List(n) { BattlePanel.Member("MON$it", "L5  9/9", it != 1) }, 0, back)
            assertSound(v)
            assertEquals((0 until n).toList(), v.buttons.mapNotNull { it.select })
            assertEquals(back, v.buttons.any { it.press == Button.B })
        }
    }

    @Test
    fun `bag panel pages through every item and its page buttons only move the cursor`() {
        for (n in listOf(0, 1, 6, 7, 20)) {
            val items = List(n) { "ITEM $it" }
            val seen = HashSet<Int>()
            var cursor = 0
            while (true) {
                val v = BattlePanel.bag("ITEMS", items, cursor)
                assertSound(v)
                seen += v.buttons.filter { it.press == Button.A }.mapNotNull { it.select }
                assertEquals(listOf(Button.LEFT, Button.RIGHT, Button.RIGHT), v.buttons.take(3).map { it.press })
                assertEquals(1, v.buttons.count { it.press == Button.B })
                val next = v.buttons.firstOrNull { it.label == "NEXT" } ?: break
                assertEquals(Button.SELECT, next.press)
                cursor = next.select!!
            }
            assertEquals((0 until n).toSet(), seen, "$n items")
        }
        // the bag's own CANCEL entry keeps the last page on screen
        assertTrue(BattlePanel.bag("ITEMS", List(7) { "I$it" }, 7).buttons.any { it.label == "I6" })
    }

    @Test
    fun `summary and menu panels are tappable and menus keep their disabled entries`() {
        val summary = BattlePanel.summary(1, 4)
        assertSound(summary)
        assertEquals(listOf(Button.LEFT, Button.RIGHT, Button.B), summary.buttons.map { it.press })
        for (n in listOf(2, 10, 13)) {
            val v = BattlePanel.list(List(n) { "OPTION $it" }, n - 1, setOf(n - 1))
            assertSound(v)
            assertEquals(n - 1, v.buttons.last().select)
            assertFalse(v.buttons.last().enabled)
        }
        val moves = BattlePanel.list(listOf("Thunderbolt\tPP 15/15", "CANCEL"), 0, emptySet())
        assertEquals("Thunderbolt" to "PP 15/15", moves.buttons[0].label to moves.buttons[0].detail)
        assertNull(moves.buttons[1].detail)
    }
}
