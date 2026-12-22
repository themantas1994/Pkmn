package pkmn.game.gfx

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import kotlin.math.sqrt
import pkmn.engine.data.Dex
import pkmn.engine.data.SpeciesData
import pkmn.game.gfx.Silhouettes.Part
import pkmn.game.gfx.Silhouettes.Role

/**
 * Procedural stand-in sprites for species whose official art has not been imported (see docs/ASSET_IMPORT.md).
 * They are deliberately abstract and recognisable as placeholders: shaded shapes of the species' body plan (see [Silhouettes]) in its
 * type colours, with features picked from the species id and the National Dex number in the corner. No official design is imitated.
 * Everything is a pure function of species and kind, so a species always looks the same.
 */
object PlaceholderSprites {
    const val SIZE = 96
    const val ICON_SIZE = 32

    // palette slots: 0 is transparent; each ramp runs dark to light
    private const val OUTLINE = 1
    private const val MAIN = 2
    private const val SECOND = 6
    private const val WHITE = 10

    /** An indexed image: [pixels] are palette slots (0 = transparent), [palette] RGBA8888. */
    class Image(val size: Int, val pixels: ByteArray, val palette: IntArray)

    /** [retained] receives the pixmap, which the caller disposes with the texture (GL context loss safety). */
    fun generate(speciesId: String, kind: String, dex: Dex?, retained: MutableList<Pixmap>): Texture {
        val img = render(speciesId, kind, dex?.speciesOrNull(speciesId))
        val p = Pixmap(img.size, img.size, Pixmap.Format.RGBA8888)
        p.blending = Pixmap.Blending.None
        for (y in 0 until img.size) for (x in 0 until img.size) p.drawPixel(x, y, img.palette[img.pixels[y * img.size + x].toInt()])
        return managedTexture(p, retained).also { it.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest) }
    }

    /** kind: front, back, front-shiny, back-shiny, icon. */
    fun render(speciesId: String, kind: String, sp: SpeciesData?): Image {
        val icon = kind == "icon"
        val back = kind.startsWith("back")
        val size = if (icon) ICON_SIZE else SIZE
        val canvas = Canvas(size)
        var seed = speciesId.hashCode() * -0x61c88647
        fun pick(n: Int): Int { seed = seed * 1103515245 + 12345; return (seed ushr 16) % n }

        val archetype = Silhouettes.classify(sp)
        val headScale = 0.9 + pick(5) * 0.05
        val bodyScale = 0.9 + pick(5) * 0.05
        val limbTone = if (pick(2) == 0) MAIN else SECOND
        val marking = pick(4) // 0 belly, 1 stripes, 2 spots, 3 two-tone head
        val crest = pick(4) // 0 none, 1 horns, 2 round ears, 3 tuft
        val eyeGap = 0.34 + pick(3) * 0.08

        var parts = Silhouettes.parts(archetype).map { q ->
            val f = when (q.role) { Role.HEAD -> headScale; Role.BODY -> bodyScale; Role.LIMB -> 1.0 }
            Part(q.dx, q.cy, q.rx * f, q.ry * f, q.role)
        }
        val head = parts.last { it.role == Role.HEAD }
        val torso = parts.lastOrNull { it.role == Role.BODY } ?: head
        val top = head.cy - head.ry
        val extra = when (crest) {
            1 -> listOf(-1, 1).map { Part(head.dx + it * head.rx * 0.6, top, 1.1, 2.6, Role.LIMB) }
            2 -> listOf(-1, 1).map { Part(head.dx + it * head.rx * 0.75, top + 1.2, 2.2, 2.2, Role.LIMB) }
            3 -> listOf(Part(head.dx, top, 1.8, 2.2, Role.LIMB))
            else -> emptyList()
        }
        parts = extra + parts // behind the body plan, so only the part that sticks out shows

        val k = size / 32.0 * if (icon) 1.0 else Silhouettes.sizeClass(sp?.heightm ?: 1.0) // icons must stay readable
        fun px(dx: Double) = size / 2.0 + (if (back) -dx else dx) * k
        fun py(cy: Double) = size - 32 * k + cy * k - if (icon) 0 else 2
        fun draw(q: Part, tone: Int) = canvas.ellipsoid(px(q.dx), py(q.cy), q.rx * k, q.ry * k, tone)

        for (q in parts) draw(q, when (q.role) { Role.LIMB -> limbTone; else -> MAIN })

        // markings: the second type colour, painted only over what is already there
        val patchY = torso.cy + if (torso === head) torso.ry * 0.45 else torso.ry * 0.15
        if (!back) when (marking) {
            0 -> canvas.repaint(px(torso.dx), py(patchY), torso.rx * 0.6 * k, torso.ry * 0.55 * k, SECOND)
            1 -> for (i in -1..1) canvas.repaint(px(torso.dx), py(patchY + i * torso.ry * 0.42), torso.rx * k, torso.ry * 0.12 * k, SECOND)
            2 -> repeat(5) { canvas.repaint(px(torso.dx + (pick(11) - 5) / 7.0 * torso.rx), py(patchY + (pick(9) - 4) / 7.0 * torso.ry), 1.3 * k, 1.3 * k, SECOND) }
            else -> canvas.repaint(px(head.dx), py(head.cy - head.ry * 0.55), head.rx * k, head.ry * 0.45 * k, SECOND)
        } else {
            // the back: a spine of plates down the torso and a tail, never a face
            val from = head.cy
            val to = torso.cy + torso.ry * 0.3
            for (i in 0..3) canvas.repaint(px(torso.dx), py(from + (to - from) * i / 3.0), 1.7 * k, 1.5 * k, SECOND)
            if (marking == 2) for (side in listOf(-1, 1)) canvas.repaint(px(torso.dx + side * torso.rx * 0.55), py(torso.cy), 1.8 * k, 2.4 * k, SECOND)
            val tailY = torso.cy + torso.ry * 0.55
            canvas.ellipsoid(px(torso.dx), py(tailY), (1.8 + crest * 0.3) * k, 2.4 * k, SECOND)
        }
        canvas.outline()

        if (!back) {
            val rx = (head.rx * 0.2 * k).coerceAtLeast(1.0)
            val ry = rx * 1.25
            val ey = py(head.cy - head.ry * 0.15)
            for (side in listOf(-1, 1)) {
                val ex = px(head.dx + side * head.rx * eyeGap)
                canvas.fill(ex, ey, rx + 1, ry + 1, OUTLINE)
                canvas.fill(ex, ey, rx, ry, WHITE)
                canvas.fill(ex - side * rx * 0.25, ey + ry * 0.2, rx * 0.55, ry * 0.6, OUTLINE)
            }
        }
        if (!icon) canvas.number(sp?.num ?: 0, size - 9)
        return Image(size, canvas.pixels, palette(sp, shiny = kind.endsWith("shiny")))
    }

    private fun palette(sp: SpeciesData?, shiny: Boolean): IntArray {
        val first = sp?.types?.getOrNull(0) ?: "Normal"
        val c1 = swap(Palette.type(first), shiny)
        val c2 = swap(sp?.types?.getOrNull(1)?.let { Palette.type(it) } ?: Palette.type(first).cpy().lerp(Color.WHITE, 0.45f), shiny)
        val dark = Color(0.10f, 0.08f, 0.20f, 1f)
        fun ramp(c: Color) = listOf(c.cpy().lerp(dark, 0.45f), c.cpy().lerp(dark, 0.22f), c.cpy(), c.cpy().lerp(Color(1f, 0.97f, 0.88f, 1f), 0.38f))
        val colors = listOf(c1.cpy().lerp(dark, 0.72f)) + ramp(c1) + ramp(c2) + Color.WHITE
        return intArrayOf(0) + colors.map { Color.rgba8888(it.r, it.g, it.b, 1f) }.toIntArray()
    }

    /** The shiny palette: the same pixels in a rotated, saturated hue. */
    private fun swap(c: Color, shiny: Boolean): Color {
        if (!shiny) return c.cpy()
        val hsv = c.toHsv(FloatArray(3))
        return Color(1f, 1f, 1f, 1f).fromHsv((hsv[0] + 150f) % 360f, hsv[1].coerceAtLeast(0.55f), hsv[2].coerceIn(0.6f, 0.95f)).also { it.a = 1f }
    }

    private class Canvas(val size: Int) {
        val pixels = ByteArray(size * size)

        private inline fun each(cx: Double, cy: Double, rx: Double, ry: Double, f: (i: Int, a: Double, b: Double) -> Unit) {
            for (y in (cy - ry).toInt().coerceAtLeast(0)..(cy + ry).toInt().coerceAtMost(size - 1))
                for (x in (cx - rx).toInt().coerceAtLeast(0)..(cx + rx).toInt().coerceAtMost(size - 1)) {
                    val a = (x + 0.5 - cx) / rx; val b = (y + 0.5 - cy) / ry
                    if (a * a + b * b <= 1.0) f(y * size + x, a, b)
                }
        }

        private fun shade(a: Double, b: Double): Int {
            val light = -0.45 * a - 0.6 * b + 0.66 * sqrt((1 - a * a - b * b).coerceAtLeast(0.0)) // from the upper left
            return when { light < 0.18 -> 0; light < 0.5 -> 1; light < 0.88 -> 2; else -> 3 }
        }

        /** A shaded ball in the ramp starting at [tone]; its rim is darkened so overlapping parts stay readable. */
        fun ellipsoid(cx: Double, cy: Double, rx: Double, ry: Double, tone: Int) = each(cx, cy, rx, ry) { i, a, b ->
            val rim = a * a + b * b > 1.0 - 1.6 / minOf(rx, ry).coerceAtLeast(2.0) && pixels[i] != 0.toByte()
            pixels[i] = (tone + if (rim) 0 else shade(a, b)).toByte()
        }

        /** Moves already painted pixels to the ramp at [tone], keeping their shading. */
        fun repaint(cx: Double, cy: Double, rx: Double, ry: Double, tone: Int) = each(cx, cy, rx, ry) { i, _, _ ->
            val v = pixels[i].toInt()
            if (v >= MAIN && v < WHITE) pixels[i] = (tone + (v - MAIN) % 4).toByte()
        }

        fun fill(cx: Double, cy: Double, rx: Double, ry: Double, slot: Int) = each(cx, cy, rx, ry) { i, _, _ -> pixels[i] = slot.toByte() }

        fun outline() {
            val solid = BooleanArray(size * size) { pixels[it] != 0.toByte() }
            for (y in 0 until size) for (x in 0 until size) {
                if (!solid[y * size + x]) continue
                if (x == 0 || y == 0 || x == size - 1 || y == size - 1 || !solid[y * size + x - 1] || !solid[y * size + x + 1] ||
                    !solid[(y - 1) * size + x] || !solid[(y + 1) * size + x]) pixels[y * size + x] = OUTLINE.toByte()
            }
        }

        private fun set(x: Int, y: Int, slot: Int) { if (x in 0 until size && y in 0 until size) pixels[y * size + x] = slot.toByte() }

        /** Tiny 3×5 digits so placeholders show their dex number without needing the font. */
        fun number(n: Int, y: Int) {
            val s = "#$n"
            // beside the feet, so it reads as this sprite's tag even when the species is small
            val left = (0 until size).firstOrNull { x -> (0 until size).any { pixels[it * size + x] != 0.toByte() } } ?: 0
            val x = (left - s.length * 4).coerceAtLeast(2)
            for (yy in y - 1 until y + 6) for (xx in x - 1 until x + s.length * 4) set(xx, yy, OUTLINE)
            var cx = x
            for (ch in s) {
                if (ch.isDigit()) { val g = DIGITS[ch - '0']; for (i in 0 until 15) if (g[i] == '1') set(cx + i % 3, y + i / 3, WHITE) }
                else for (i in 0..2 step 2) { set(cx + i, y + 1, WHITE); set(cx + i, y + 3, WHITE) }
                cx += 4
            }
        }
    }

    private val DIGITS = arrayOf("111101101101111", "010110010010111", "111001111100111", "111001111001111", "101101111001001",
        "111100111001111", "111100111101111", "111001010010010", "111101111101111", "111101111001111")
}
