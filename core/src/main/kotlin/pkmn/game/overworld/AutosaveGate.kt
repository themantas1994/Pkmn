package pkmn.game.overworld

import pkmn.engine.battle.BattleOutcome
import pkmn.engine.campaign.Acquisition

/**
 * Decides when an autosave may run. While a script is running (including the stretch after a scripted battle,
 * when badge/TM/flags are still to be applied) a request is only remembered and is granted when the last script ends,
 * so the save file never holds a half-applied script outcome.
 */
class AutosaveGate {
    private var scripts = 0
    private var deferred = false
    private val captures = ArrayDeque<Acquisition>()

    /**
     * Record encounter flags on every CAUGHT result, even if storage rejected the Pokémon.
     * Only a newly stored capture gets a nickname prompt, after its first save.
     */
    fun finishCapture(outcome: BattleOutcome, capture: Acquisition?, onCaptured: () -> Unit, save: () -> Unit): Acquisition? {
        if (outcome != BattleOutcome.CAUGHT) return null
        onCaptured()
        val offer = capture?.takeIf { it.where != null && !it.duplicate }
        if (!request(busy = false)) {
            // The outermost script must apply its flags and rewards before the save.
            if (offer != null) captures.addLast(offer)
            return null
        }
        save()
        return offer
    }

    fun nextCapture(): Acquisition? = if (scripts == 0) captures.removeFirstOrNull() else null

    /** True when an autosave may run now; otherwise the request is kept for [scriptEnded]. */
    fun request(busy: Boolean): Boolean {
        if (busy || scripts > 0) { deferred = true; return false }
        deferred = false
        return true
    }

    fun scriptStarted() { scripts++ }

    /** True when the last script has ended and an autosave was requested meanwhile. */
    fun scriptEnded(): Boolean {
        if (scripts > 0) scripts--
        if (scripts > 0 || !deferred) return false
        deferred = false
        return true
    }
}
