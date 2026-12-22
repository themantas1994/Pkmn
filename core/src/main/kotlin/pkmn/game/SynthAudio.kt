package pkmn.game

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Sound
import pkmn.game.audio.CryBank
import pkmn.game.audio.CryOutcome
import pkmn.game.audio.CryResolver
import pkmn.game.audio.CryVoice
import java.io.File
import pkmn.game.audio.AudioEngine
import pkmn.game.audio.Sfx
import pkmn.game.audio.SpeciesCry
import pkmn.engine.data.SpeciesData

/** Game sound ids that play a one-shot song (file in `audio/music`) instead of a sound effect. */
object Jingles {
    val files = mapOf(
        "heal" to "jingle_heal", "item_get" to "jingle_item", "level_up" to "jingle_levelup", "save" to "jingle_save",
        "caught" to "jingle_caught", "badge" to "jingle_badge",
    )
}

/** [GameAudio] backed by the runtime chiptune synthesizer. Maps game sound ids onto [Sfx]. */
class SynthAudio : GameAudio {
    private val engine = AudioEngine({ id -> Gdx.files.internal("audio/music/$id.mml").takeIf { it.exists() }?.readString("UTF-8") })
    private val aliases = mapOf(
        "door" to Sfx.DOOR_ENTER, "ledge" to Sfx.LEDGE_JUMP, "cut" to Sfx.HIT_NORMAL, "rock_smash" to Sfx.HIT_NORMAL,
        "cry" to Sfx.STATUS_INFLICTED, "encounter" to Sfx.TRAINER_SPOTTED, "trade" to Sfx.WARP,
        "caught" to Sfx.CATCH_SUCCESS, "badge" to Sfx.ITEM_GET, "buy" to Sfx.ITEM_GET,
    )
    private var cries: CryBank? = null
    private var deferred = ""
    private var sfxVolume = 1f

    private var speciesOf: (String) -> SpeciesData? = { null }

    override fun configureCries(dirs: List<File>, speciesOf: (String) -> SpeciesData?, baseOf: (String) -> String?) {
        this.speciesOf = speciesOf
        cries?.dispose()
        cries = CryBank(CryResolver(dirs, baseOf), { f -> GdxCryVoice(Gdx.audio.newSound(Gdx.files.absolute(f.path))) },
            { Gdx.app.log("PkmnCrystalline", it) })
    }

    /** An imported cry file comes first; without one (or if it will not load) the species' own synthesised cry plays. */
    override fun playCry(speciesId: String) {
        engine.stopCry()
        val bank = cries
        if (bank == null || engine.muted) { synthCry(speciesId); return }
        deferred = speciesId
        // A sound that is still loading (Android SoundPool) is retried from update() instead of being replaced at once.
        when (bank.playOrDefer(speciesId, sfxVolume * CRY_GAIN, nowMs())) {
            CryOutcome.FALLBACK -> { bank.stop(); synthCry(speciesId) }
            else -> {}
        }
    }

    /** Finishes a deferred cry; if its sound never became ready the synthesised one plays instead. */
    override fun update() {
        val bank = cries ?: return
        if (!bank.hasPending) return
        if (bank.poll(nowMs()) == CryOutcome.FALLBACK) { bank.stop(); synthCry(deferred) }
    }

    private fun synthCry(speciesId: String) = engine.playCry(SpeciesCry.render(speciesId, speciesOf(speciesId)))

    private fun nowMs() = System.nanoTime() / 1_000_000L

    override fun prefetchCry(speciesId: String) { cries?.prefetch(speciesId) }

    override var currentMusic: String? = null
        private set

    override fun playMusic(id: String, fadeMs: Int) {
        if (id == currentMusic) return
        currentMusic = id
        engine.playMusic(id, fadeMs)
    }

    override fun stopMusic(fadeMs: Int) { currentMusic = null; engine.stopMusic(fadeMs) }

    override fun playSfx(id: String) {
        Jingles.files[id]?.let { file -> if (Gdx.files.internal("audio/music/$file.mml").exists()) { engine.playJingle(file); return } }
        val sfx = Sfx.fromId(id) ?: aliases[id] ?: return
        engine.playSfx(sfx)
    }

    override fun setVolumes(music: Float, sfx: Float) { sfxVolume = sfx.coerceIn(0f, 1f); engine.setMusicVolume(music); engine.setSfxVolume(sfx) }
    override fun pause() { cries?.stop(); engine.stopCry(); engine.pause() }
    override fun resume() = engine.resume()
    override fun dispose() { cries?.dispose(); cries = null; engine.dispose() }

    private companion object {
        /** Recorded cries are mastered louder than the chiptune effects; this keeps them level with the other SFX. */
        const val CRY_GAIN = 0.6f
    }
}

private class GdxCryVoice(private val sound: Sound) : CryVoice {
    /** LibGDX returns -1 (desktop) or 0 (Android SoundPool, e.g. still loading) when no stream started. */
    override fun play(volume: Float): Boolean = sound.play(volume) > 0L
    override fun stop() { sound.stop() }
    override fun dispose() { sound.dispose() }
}
