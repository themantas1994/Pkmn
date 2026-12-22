package pkmn.game.audio

import kotlin.math.log2
import pkmn.engine.data.SpeciesData

/**
 * The original, synthesised cry of a species: what plays when no imported cry file exists (public builds). A pure function of the
 * species id and its data, so a species always sounds the same: pitch and length come from height and weight, timbre from the
 * types, and the melody from the id. See docs/AUDIO.md.
 */
object SpeciesCry {
    const val SAMPLE_RATE = 22050
    const val MIN_SECONDS = 0.3
    const val MAX_SECONDS = 1.2

    /** [duty] of the lead pulse, [wave] of the second voice ([interval] semitones away), [noise] volume (0..15) and vibrato. */
    private class Timbre(val duty: Int, val wave: Int, val interval: Int, val noise: Int = 0, val metallic: Boolean = false,
                         val vibCents: Double = 0.0, val vibHz: Double = 8.0)

    // wave tables (ChipSynth.DEFAULT_WAVES): 0 triangle, 1 saw, 2 square, 3 sine, 4 organ, 5 thin pulse, 6 rounded square, 7 bright bass
    private val timbres = mapOf(
        "Normal" to Timbre(2, 0, -12), "Fire" to Timbre(1, 1, -12, noise = 7), "Water" to Timbre(2, 3, 7, vibCents = 60.0),
        "Electric" to Timbre(0, 5, 12, noise = 3, metallic = true, vibCents = 45.0, vibHz = 24.0), "Grass" to Timbre(2, 0, 7),
        "Ice" to Timbre(0, 3, 12, vibCents = 20.0, vibHz = 16.0), "Fighting" to Timbre(2, 2, -12, noise = 5),
        "Poison" to Timbre(1, 4, -5, vibCents = 90.0, vibHz = 6.0), "Ground" to Timbre(3, 7, -12, noise = 8),
        "Flying" to Timbre(1, 0, 12), "Psychic" to Timbre(2, 4, 7, vibCents = 70.0, vibHz = 11.0),
        "Bug" to Timbre(0, 5, 0, noise = 4, metallic = true, vibCents = 50.0, vibHz = 30.0), "Rock" to Timbre(3, 6, -12, noise = 10),
        "Ghost" to Timbre(1, 3, -5, vibCents = 140.0, vibHz = 5.0), "Dragon" to Timbre(1, 1, -12, noise = 6, vibCents = 30.0),
        "Dark" to Timbre(0, 1, -7, noise = 3), "Steel" to Timbre(0, 2, -12, noise = 6, metallic = true),
        "Fairy" to Timbre(2, 3, 12, vibCents = 30.0, vibHz = 12.0),
    )

    /** Mono 16-bit PCM at [SAMPLE_RATE]. */
    fun render(speciesId: String, sp: SpeciesData?): ShortArray {
        var seed = speciesId.hashCode() * -0x61c88647
        fun pick(n: Int): Int { seed = seed * 1103515245 + 12345; return (seed ushr 16) % n }

        // about 0 for a 1 m, 1 kg species; rises with size and weight
        val bulk = (log2((sp?.heightm ?: 1.0).coerceIn(0.1, 20.0)) * 1.5 + log2((sp?.weightkg ?: 10.0).coerceIn(0.1, 999.9)) / 2) / 2
        val base = (76.0 - 4.5 * bulk + (pick(700) - 350) / 100.0).coerceIn(40.0, 94.0)
        val seconds = (0.5 + 0.09 * bulk + (pick(200) - 100) / 1000.0).coerceIn(MIN_SECONDS, MAX_SECONDS)
        val first = timbres[sp?.types?.getOrNull(0)] ?: timbres.getValue("Normal")
        val second = sp?.types?.getOrNull(1)?.let { timbres[it] } ?: first

        val synth = ChipSynth(SAMPLE_RATE, stereo = false)
        val total = (seconds * SAMPLE_RATE).toInt()
        val out = FloatArray(total)
        val segments = 2 + pick(3)
        val weights = IntArray(segments) { 2 + pick(4) }
        var done = 0
        var from = base + pick(9) - 4
        synth.pulse1.apply { duty = first.duty; vibDepth = first.vibCents; vibRate = first.vibHz }
        synth.wave.apply { waveTable = ChipSynth.DEFAULT_WAVES[second.wave]; vibDepth = first.vibCents; vibRate = first.vibHz; gain = 0.7f }
        for (s in 0 until segments) {
            val frames = if (s == segments - 1) total - done else total * weights[s] / weights.sum()
            val to = base + pick(15) - 7
            val speed = kotlin.math.abs(to - from) * SAMPLE_RATE / frames.coerceAtLeast(1)
            val start = s == 0
            val env = if (s == segments - 1) -((seconds / segments * 64 / 12).toInt().coerceAtLeast(1)) else 0
            fun ChipSynth.Voice.segment(volume: Int, shift: Int) {
                noteOn(from + shift, volume, 0, retrigger = start)
                envStep = env
                slideTarget = to + shift
                slideSpeed = speed
            }
            synth.pulse1.segment(12, 0)
            synth.wave.segment(11, second.interval)
            val hiss = maxOf(first.noise, second.noise)
            if (hiss > 0 && s % 2 == 0) {
                synth.noise.shortNoise = first.metallic || second.metallic
                synth.noise.noteOn(ChipSynth.noiseHzToPitch(600.0 + (from - 40) * 90), hiss, -1)
            }
            synth.mixInto(out, done, frames)
            done += frames
            // most segments carry on from where the last one ended; some jump, which makes the cry choppier
            from = if (pick(3) == 0) base + pick(15) - 7 else to
        }
        val fade = SAMPLE_RATE / 50 // no click at either end
        for (i in 0 until fade) { val g = i.toFloat() / fade; out[i] *= g; out[total - 1 - i] *= g }
        val pcm = ShortArray(total)
        ChipSynth.floatToPcm(out, 0, pcm, 0, total)
        return pcm
    }
}
