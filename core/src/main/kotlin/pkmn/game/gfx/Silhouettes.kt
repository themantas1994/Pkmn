package pkmn.game.gfx

import kotlin.math.PI
import kotlin.math.sin
import pkmn.engine.data.SpeciesData

/** Body plans used by the placeholder sprites; pure data so they can be tested without a GL context. */
enum class Archetype { BLOB, BIPED, QUADRUPED, BIRD, FISH, SERPENT, INSECT, HUMANOID, PLANT }

object Silhouettes {
    fun classify(sp: SpeciesData?): Archetype {
        if (sp == null) return Archetype.BLOB
        val eggs = sp.eggGroups
        val types = sp.types
        val slender = sp.heightm >= 1.5 && sp.weightkg / sp.heightm < 40
        return when {
            "Flying" in eggs || (types.firstOrNull() == "Flying") -> Archetype.BIRD
            "Bug" in eggs -> Archetype.INSECT
            "Dragon" in eggs && slender || slender && "Field" !in eggs && "Human-Like" !in eggs -> Archetype.SERPENT
            eggs.any { it.startsWith("Water") } -> Archetype.FISH
            "Grass" in eggs -> Archetype.PLANT
            "Human-Like" in eggs -> Archetype.HUMANOID
            "Amorphous" in eggs || "Mineral" in eggs || "Ditto" in eggs -> Archetype.BLOB
            "Field" in eggs || "Fairy" in eggs -> Archetype.QUADRUPED
            "Monster" in eggs || "Dragon" in eggs -> Archetype.BIPED
            else -> Archetype.BLOB
        }
    }

    /** Canvas share by species height: five classes, so a 0.3 m species stands visibly smaller than a 3 m one. */
    fun sizeClass(heightm: Double): Double = when {
        heightm < 0.5 -> 0.55
        heightm < 1.0 -> 0.68
        heightm < 1.6 -> 0.8
        heightm < 2.5 -> 0.9
        else -> 1.0
    }

    enum class Role { HEAD, BODY, LIMB }

    /** An ellipse on a 32x32 design grid (feet near the bottom); [dx] is the offset from the centre line. */
    class Part(val dx: Double, val cy: Double, val rx: Double, val ry: Double, val role: Role)

    /** The archetype as ellipses, back to front. */
    fun parts(archetype: Archetype): List<Part> = buildList {
        fun ell(dx: Double, cy: Double, rx: Double, ry: Double, role: Role) { add(Part(dx, cy, rx, ry, role)) }
        fun both(dx: Double, cy: Double, rx: Double, ry: Double, role: Role) { ell(dx, cy, rx, ry, role); if (dx != 0.0) ell(-dx, cy, rx, ry, role) }
        when (archetype) {
            Archetype.BLOB -> { ell(0.0, 21.0, 11.0, 9.0, Role.BODY); ell(0.0, 14.0, 7.0, 6.0, Role.HEAD) }
            Archetype.BIPED -> { both(9.0, 18.0, 2.0, 4.0, Role.LIMB); both(4.0, 28.0, 2.5, 3.0, Role.LIMB); ell(0.0, 27.0, 3.0, 2.0, Role.LIMB); ell(0.0, 20.0, 7.0, 8.0, Role.BODY); ell(0.0, 10.0, 5.5, 5.0, Role.HEAD) }
            Archetype.QUADRUPED -> { both(7.0, 28.0, 2.0, 3.5, Role.LIMB); ell(0.0, 21.0, 11.0, 6.5, Role.BODY); both(4.0, 8.0, 2.0, 3.5, Role.LIMB); ell(0.0, 14.0, 6.0, 5.5, Role.HEAD) }
            Archetype.BIRD -> { both(10.0, 17.0, 3.5, 7.0, Role.LIMB); both(3.0, 29.0, 1.2, 2.5, Role.LIMB); ell(0.0, 20.0, 7.0, 8.0, Role.BODY); ell(0.0, 10.0, 5.0, 4.5, Role.HEAD) }
            Archetype.FISH -> { both(8.0, 19.0, 3.5, 4.0, Role.LIMB); ell(0.0, 29.0, 6.0, 2.5, Role.LIMB); ell(0.0, 6.0, 2.0, 3.0, Role.LIMB); ell(0.0, 18.0, 7.0, 11.0, Role.HEAD) }
            Archetype.SERPENT -> {
                var y = 29.0
                while (y >= 11.0) { ell(sin((y - 8) / 21.0 * 2 * PI) * 7.0, y, 3.4, 2.6, Role.BODY); y -= 1.5 }
                ell(0.0, 8.0, 5.0, 4.5, Role.HEAD)
            }
            Archetype.INSECT -> { both(9.0, 14.0, 4.0, 6.0, Role.LIMB); both(7.0, 27.0, 1.2, 4.0, Role.LIMB); ell(0.0, 23.0, 5.0, 6.0, Role.BODY); ell(0.0, 16.0, 4.0, 4.0, Role.BODY); both(3.0, 4.0, 0.9, 2.5, Role.LIMB); ell(0.0, 9.0, 4.5, 4.0, Role.HEAD) }
            Archetype.HUMANOID -> { both(8.0, 17.0, 2.0, 6.0, Role.LIMB); both(3.0, 26.0, 2.2, 5.0, Role.LIMB); ell(0.0, 17.0, 5.5, 6.5, Role.BODY); ell(0.0, 7.0, 4.5, 4.5, Role.HEAD) }
            Archetype.PLANT -> { both(7.0, 13.0, 5.0, 4.0, Role.LIMB); ell(0.0, 7.0, 3.5, 3.5, Role.LIMB); ell(0.0, 19.0, 3.0, 5.0, Role.BODY); ell(0.0, 25.0, 8.0, 6.0, Role.HEAD) }
        }
    }

    /** Filled-pixel mask (mask[y][x]) of the archetype on a [grid]x[grid] canvas; larger species fill more of it. */
    fun mask(archetype: Archetype, grid: Int, heightm: Double = 1.0): Array<BooleanArray> {
        val m = Array(grid) { BooleanArray(grid) }
        val k = grid / 32.0 * sizeClass(heightm)
        for (part in parts(archetype)) {
            val cx = grid / 2.0 + part.dx * k; val cy = grid - 32 * k + part.cy * k
            for (y in 0 until grid) for (x in 0 until grid) {
                val a = (x + 0.5 - cx) / (part.rx * k); val b = (y + 0.5 - cy) / (part.ry * k)
                if (a * a + b * b <= 1.0) m[y][x] = true
            }
        }
        return m
    }
}
