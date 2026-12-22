package pkmn.game.battle

import pkmn.engine.data.SpeciesData
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Constant idle motion of the battlers (DS spec, "Battle"). Pure presentation, deterministic per species. */
object IdleFx {
    enum class Profile { BREATHE, BOB, SWAY }

    private const val CYCLE_SECONDS = 1.8f

    fun profile(sp: SpeciesData?): Profile = when {
        sp == null -> Profile.BREATHE
        "levitate" in sp.abilities.values || "Ghost" in sp.types || sp.types.firstOrNull() == "Flying" -> Profile.BOB
        sp.heightm >= 1.8 -> Profile.SWAY
        else -> Profile.BREATHE
    }

    /** Where in the cycle (0..1) a species starts, so two battlers don't move in step. */
    fun startPhase(speciesId: String): Float = Math.floorMod(speciesId.hashCode(), 97) / 97f

    /** Cycles per second: frozen stops, sleep halves, low HP (under a quarter) slows. */
    fun rate(status: String?, hpFraction: Float): Float = when {
        status == "frz" -> 0f
        status == "slp" -> 0.5f
        hpFraction < 0.25f -> 0.6f
        else -> 1f
    } / CYCLE_SECONDS

    private fun wave(phase: Float) = sin(phase * 2 * PI).toFloat()

    /** Vertical scale, anchored at the feet. */
    fun stretch(p: Profile, phase: Float): Float = if (p == Profile.BREATHE) 1f + 0.02f * wave(phase) else 1f

    /** Vertical offset in whole pixels (negative is up). */
    fun lift(p: Profile, phase: Float): Int = if (p == Profile.BOB) (wave(phase) * 2f).roundToInt() else 0

    /** Sideways shift in whole pixels of a row at [height] (0 = feet, 1 = top of the sprite). */
    fun shift(p: Profile, phase: Float, height: Float): Int = if (p == Profile.SWAY) (wave(phase - height * 0.25f) * height * 1.4f).roundToInt() else 0
}
