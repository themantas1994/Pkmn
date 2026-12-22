package pkmn.game.battle

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.math.Matrix4
import pkmn.game.gfx.Palette
import pkmn.game.gfx.Renderer
import pkmn.game.input.Button
import pkmn.game.input.PanelButton
import pkmn.game.input.PanelView

/**
 * Button layouts of the touch panel (pure) and its drawing: the battle's menus, and the party, bag and summary screens with their
 * menus. Labels and order always come from [BattleMenus] or the caller.
 */
object BattlePanel {
    private const val M = 8 // margin and gap
    private const val FULL = PanelView.W - 2 * M

    /** Buttons side by side across the panel; [first] is the select index of the first one. */
    private fun row(labels: List<IndexedValue<String>>, y: Int, h: Int): List<PanelButton> {
        val w = (FULL - M * (labels.size - 1)) / labels.size
        return labels.mapIndexed { i, (index, label) -> PanelButton(label, M + i * (w + M), y, w, h, select = index) }
    }

    /** FIGHT is the largest; GIMMICK, when offered, sits under it; the others share the bottom row. */
    fun actions(labels: List<String>, cursor: Int): PanelView {
        val (wide, rest) = labels.withIndex().partition { it.value == "FIGHT" || it.value == "GIMMICK" }
        val fightH = if (wide.size > 1) 68 else 112
        val buttons = row(wide.take(1), M, fightH) + (if (wide.size > 1) row(wide.drop(1), 84, 36) else emptyList()) + row(rest, 128, 56)
        return PanelView(buttons, cursor)
    }

    class Move(val name: String, val type: String, val pp: String, val usable: Boolean)

    /** The moves in two columns, the gimmick toggle (SELECT) when [gimmick] is set, and BACK. */
    fun moves(moves: List<Move>, cursor: Int, gimmick: String?): PanelView {
        val w = (FULL - M) / 2
        val buttons = moves.mapIndexed { i, m ->
            PanelButton(m.name, M + (i % 2) * (w + M), M + (i / 2) * 64, w, 56, select = i, type = m.type, detail = m.pp, enabled = m.usable)
        }
        val toggle = gimmick?.let { PanelButton(it, M, 136, w + 24, 48, Button.SELECT) }
        return PanelView(buttons + listOfNotNull(toggle, back(136, 48)), cursor)
    }

    fun gimmicks(labels: List<String>, cursor: Int): PanelView {
        val w = (FULL - M) / 2
        return PanelView(labels.mapIndexed { i, s -> PanelButton(s, M + (i % 2) * (w + M), M + (i / 2) * 42, w, 34, select = i) } + back(136, 48), cursor)
    }

    fun yesNo(cursor: Int): PanelView = PanelView(row(listOf("YES", "NO").withIndex().toList(), 40, 112), cursor)

    /** Nothing to choose: a tap anywhere is A. [skip] adds the B press that fast-forwards animations. */
    fun message(skip: Boolean): PanelView =
        PanelView(if (skip) listOf(PanelButton("SKIP", 176, 136, 72, 48, Button.B)) else emptyList(), hint = "TAP TO CONTINUE", elsewhere = Button.A)

    class Member(val name: String, val detail: String, val fit: Boolean)

    /** Up to six party members in two columns; BACK unless a choice is forced. */
    fun party(members: List<Member>, cursor: Int, back: Boolean): PanelView {
        val w = (FULL - M) / 2
        val buttons = members.mapIndexed { i, m ->
            PanelButton(m.name, M + (i % 2) * (w + M), M + (i / 2) * 44, w, 36, select = i, detail = m.detail, enabled = m.fit)
        }
        return PanelView(buttons + listOfNotNull(if (back) back(144, 40) else null), cursor)
    }

    private const val BAG_ROWS = 6

    /**
     * Pocket arrows, a page of six items in two columns, and page buttons when there are more. [cursor] == `items.size` is the bag's
     * own CANCEL entry, which BACK stands for. A page button only moves the cursor (it presses SELECT, which the bag ignores).
     */
    fun bag(pocket: String, items: List<String>, cursor: Int): PanelView {
        val w = (FULL - M) / 2
        val first = cursor.coerceIn(0, maxOf(0, items.size - 1)) / BAG_ROWS * BAG_ROWS
        val buttons = mutableListOf(
            PanelButton("◀", M, 6, 48, 34, Button.LEFT), PanelButton(pocket, M + 56, 6, FULL - 112, 34, Button.RIGHT),
            PanelButton("▶", PanelView.W - M - 48, 6, 48, 34, Button.RIGHT))
        for (i in first until minOf(items.size, first + BAG_ROWS)) {
            val at = i - first
            buttons += PanelButton(items[i], M + (at % 2) * (w + M), 44 + (at / 2) * 36, w, 34, select = i)
        }
        if (first > 0) buttons += PanelButton("PREV", M, 154, 72, 34, Button.SELECT, select = first - BAG_ROWS)
        if (first + BAG_ROWS < items.size) buttons += PanelButton("NEXT", M + 80, 154, 72, 34, Button.SELECT, select = first + BAG_ROWS)
        return PanelView(buttons + back(154, 34), cursor)
    }

    /** The summary's page turns and BACK. */
    fun summary(page: Int, pages: Int): PanelView {
        val w = (FULL - M) / 2
        return PanelView(listOf(PanelButton("◀", M, M, w, 56, Button.LEFT), PanelButton("▶", M + w + M, M, w, 56, Button.RIGHT), back(144, 40)),
            hint = "PAGE ${page + 1}/$pages")
    }

    private const val LIST_ROWS = 10

    /** A menu's entries in two columns, ten at a time (the menus that reach the panel have at most ten). "label\tvalue" shows as two lines. */
    fun list(labels: List<String>, cursor: Int, disabled: Set<Int>): PanelView {
        val w = (FULL - M) / 2
        val first = cursor / LIST_ROWS * LIST_ROWS
        val buttons = (first until minOf(labels.size, first + LIST_ROWS)).map { i ->
            val at = i - first
            PanelButton(labels[i].substringBefore('\t'), M + (at % 2) * (w + M), M + (at / 2) * 36, w, 34, select = i,
                detail = labels[i].substringAfter('\t', "").ifEmpty { null }, enabled = i !in disabled)
        }
        return PanelView(buttons, cursor)
    }

    private fun back(y: Int, h: Int) = PanelButton("BACK", 176, y, 72, h, Button.B)

    // ------------------------------------------------------------------ drawing

    private val BACKGROUND = Color.valueOf("202838")
    private val RIM = Color.valueOf("101018")
    private val PLAIN = Color.valueOf("405070")
    private val ACTION = mapOf("FIGHT" to "b03830", "PKMN" to "2f7850", "PACK" to "98601c", "RUN" to "3860a0", "FORFEIT" to "3860a0", "GIMMICK" to "704898")
        .mapValues { Color.valueOf(it.value) }

    /** The panel's top-left corner is the renderer's origin. */
    fun draw(r: Renderer, view: PanelView) {
        r.rect(0, 0, PanelView.W, PanelView.H, BACKGROUND)
        view.hint?.let { r.text(it, (PanelView.W - r.textWidth(it)) / 2, 76, Palette.SHADE) }
        for (b in view.buttons) drawButton(r, b, b.select != null && b.select == view.cursor)
    }

    private fun drawButton(r: Renderer, b: PanelButton, selected: Boolean) {
        val ramp = b.type?.let { TypeRamp.of(Palette.type(it)) }
        val fill = (ramp?.light ?: ACTION[b.label] ?: PLAIN).let { if (b.enabled) it else it.cpy().lerp(BACKGROUND, 0.6f) }
        val ink = if (ramp != null) Palette.TEXT else Palette.LIGHT
        cut(r, b.x, b.y, b.w, b.h, if (selected) Palette.WHITE else RIM)
        val rim = if (selected) 3 else 1
        cut(r, b.x + rim, b.y + rim, b.w - 2 * rim, b.h - 2 * rim, fill)
        val small = r.textWidth(b.label) > b.w - 12
        val big = b.h > 60 && ramp == null && r.textWidth(b.label) * 2 <= b.w - 12
        val tw = r.textWidth(b.label, small) * if (big) 2 else 1
        val tx = b.x + (b.w - tw) / 2
        if (ramp == null && b.detail != null) {
            r.text(b.label, tx, b.y + b.h / 2 - 11, ink, small)
            r.text(b.detail, b.x + (b.w - r.textWidth(b.detail, true)) / 2, b.y + b.h / 2 + 4, ink, true)
            return
        }
        if (ramp == null) { text(r, b.label, tx, b.y + b.h / 2 - if (big) 8 else 4, ink, small, if (big) 2f else 1f); return }
        r.text(b.label, tx, b.y + 13, ink, small)
        typeIcon(r, b.type)?.let { r.draw(it, b.x + 10, b.y + 32) }
        b.detail?.let { r.text(it, b.x + b.w - 10 - r.textWidth(it), b.y + 34, ink) }
    }

    /** type_icons.png: 4 columns of 32x12, in the order of type_icons.json. */
    private val ICONS = listOf("Normal", "Fire", "Water", "Electric", "Grass", "Ice", "Fighting", "Poison", "Ground", "Flying", "Psychic", "Bug", "Rock", "Ghost", "Dragon", "Dark", "Steel", "Fairy", "Stellar")

    private fun typeIcon(r: Renderer, type: String): TextureRegion? {
        val i = ICONS.indexOf(type)
        return if (i < 0) null else r.assets.ui("type_icons")?.let { TextureRegion(it, i % 4 * 32, i / 4 * 12, 32, 12) }
    }

    /** A box with the battle panels' cut top-left and bottom-right corners. */
    private fun cut(r: Renderer, x: Int, y: Int, w: Int, h: Int, c: Color) {
        for (i in 0 until 4) {
            r.rect(x + 4 - i, y + i, w - 4 + i, 1, c)
            r.rect(x, y + h - 4 + i, w - 1 - i, 1, c)
        }
        r.rect(x, y + 4, w, h - 8, c)
    }

    private val saved = Matrix4()
    private val zoomed = Matrix4()

    private fun text(r: Renderer, s: String, x: Int, y: Int, c: Color, small: Boolean, scale: Float) {
        if (scale == 1f) { r.text(s, x, y, c, small); return }
        saved.set(r.batch.transformMatrix)
        zoomed.set(saved).translate(x.toFloat(), Renderer.H - y.toFloat(), 0f).scale(scale, scale, 1f).translate(0f, -Renderer.H.toFloat(), 0f)
        r.batch.transformMatrix = zoomed
        r.text(s, 0, 0, c, small)
        r.batch.transformMatrix = saved
    }
}
