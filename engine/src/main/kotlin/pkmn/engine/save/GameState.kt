package pkmn.engine.save

import kotlinx.serialization.Serializable
import pkmn.engine.mon.Pokemon

@Serializable
data class Options(
    /** 0 slow, 1 medium, 2 fast, 3 instant. */
    var textSpeed: Int = 2,
    var battleAnimations: Boolean = true,
    /** "shift" asks to switch after a foe faints; "set" does not. */
    var battleStyle: String = "shift",
    var musicVolume: Float = 0.8f,
    var sfxVolume: Float = 0.9f,
    var haptics: Boolean = true,
    /** Touch control scale multiplier. */
    var controlScale: Float = 1.0f,
    /** Swap A/B buttons. */
    var leftHanded: Boolean = false,
    var largeText: Boolean = false,
    /** Hold B to run / auto-run toggle. */
    var autoRun: Boolean = false,
    /**
     * Party-wide Exp. Share. Off by default (Gold/Silver/Crystal pacing): with it on, the optional content leaves the
     * party 8-23 levels above the bosses (see docs/PLAYTIME.md). Options files written before this default changed,
     * which never stored the old default, keep it on through [Options.decodeLegacyAware].
     */
    var expShare: Boolean = false,
    /** Difficulty: 0 casual (AI lvl-1, no set mode), 1 normal, 2 challenge (smarter AI, level caps). */
    var difficulty: Int = 1,
    /** Use the device clock for day/night (true) or keep permanent daytime (false). */
    var realTimeClock: Boolean = true,
    var reduceMotion: Boolean = false,
    /** Battle animation speed: 0 normal, 1 fast, 2 fastest. Nonessential animations are skipped when [battleAnimations] is off. */
    var animSpeed: Int = 0,
    var showTouchControls: Boolean = true,
    /** "AUTO" (FILL on phones where integer scaling would use < 85% of the width), "CRISP" (integer) or "FILL" (sharp bilinear). */
    var displayMode: String = "AUTO",
    /** null follows the platform default even after saving an unrelated option. */
    var overworld3d: Boolean? = null,
) {
    companion object {
        /**
         * Reads an options file. Fields missing from older files take the default they had when the file was written,
         * so changing a default never silently changes an existing player's game.
         */
        fun decodeLegacyAware(json: kotlinx.serialization.json.Json, text: String): Options {
            val o = json.decodeFromString(serializer(), text)
            val keys = (json.parseToJsonElement(text) as? kotlinx.serialization.json.JsonObject)?.keys ?: emptySet()
            if ("expShare" !in keys) o.expShare = true
            return o
        }
    }
}

/** Where a link trade stands in the save: see [PendingTrade]. */
enum class TradeJournalState { PREPARED, COMMITTED }

/** Local presentation survives a restart even after the network journal has been cleared. */
@Serializable
data class PendingTradeEvolution(val uid: Long, val target: String)

/**
 * The journal of a link trade, saved before anything changes hands ("Trade protocol" in the link play plan).
 *
 * PREPARED: both players confirmed and this device saved the journal; the party is still unchanged. COMMITTED: the swap
 * was applied in the same atomic save that set this state. Neither state is resolved by a load or by time: only a link
 * with the same partner ([partnerName], [partnerTrainerId]) or the player's manual choice in the LINK menu resolves it
 * (rules in [TradeJournal] and `TradeTransaction`). While it is open, the given Pokémon stays in the party.
 */
@Serializable
data class PendingTrade(
    val tradeId: String,
    var state: TradeJournalState,
    val partnerName: String,
    /** The Pokémon given away (by uid) and the party slot it was in; the received one takes that slot. */
    val givenUid: Long,
    val givenSlot: Int,
    val givenSpecies: String,
    /** The given Pokémon's name as the player saw it, for messages. */
    val givenName: String = "",
    /** The Pokémon received, exactly as it arrived (already validated). */
    val received: Pokemon,
    /**
     * The partner's trainer id, so "the same partner" is recognised after a restart (with [partnerName]). Null in
     * journals written before it existed (link play Phase 4, never released): those are ended only by the manual way out.
     */
    val partnerTrainerId: Int? = null,
)

/**
 * The player's link play record, shown on the trainer card. Battles count on both devices when their result is known
 * (a void battle counts as void, never as a win or a loss); a trade counts in the save that applies the swap.
 * Added inside save format 4 before it was released: a file without it starts at zero.
 */
@Serializable
data class LinkRecord(var won: Int = 0, var lost: Int = 0, var drawn: Int = 0, var voided: Int = 0, var trades: Int = 0)

@Serializable
data class QuestState(val id: String, var step: Int = 0, var completed: Boolean = false)

/**
 * Everything that is persisted in a save file. Kept as a plain serializable model; game logic lives elsewhere.
 * Schema changes must bump [SaveManager.CURRENT_VERSION] and add a migration.
 */
@Serializable
class GameState(
    var playerName: String = "GOLD",
    var playerGender: String = "m",
    var rivalName: String = "SILVER",
    var trainerId: Int = 0,
    var money: Int = 3000,
    var coins: Int = 0,
    val party: MutableList<Pokemon> = mutableListOf(),
    /** PC storage boxes (fixed size boxes, nulls are empty slots). */
    val boxes: MutableList<MutableList<Pokemon?>> = MutableList(16) { MutableList(30) { null } },
    val bag: MutableMap<String, Int> = linkedMapOf(),
    val flags: MutableSet<String> = linkedSetOf(),
    val vars: MutableMap<String, Int> = linkedMapOf(),
    val badges: MutableSet<Int> = sortedSetOf(),
    /** Pokédex: base species ids the player has seen (encountered) and caught (obtained). Caught is a subset of seen. */
    val seen: MutableSet<String> = linkedSetOf(),
    val caught: MutableSet<String> = linkedSetOf(),
    /** Pokédex form records: exact species/form ids seen and obtained (e.g. `raichualola`), and base species obtained shiny. */
    val formsSeen: MutableSet<String> = linkedSetOf(),
    val formsCaught: MutableSet<String> = linkedSetOf(),
    val shiniesCaught: MutableSet<String> = linkedSetOf(),
    /**
     * Pokémon (by uid) obtained but not yet offered a nickname. Saved with the Pokémon itself, so an interrupted
     * capture or gift resumes at the nickname prompt instead of losing or duplicating anything.
     */
    val pendingNicknames: MutableList<Long> = mutableListOf(),
    val defeatedTrainers: MutableSet<String> = linkedSetOf(),
    val quests: MutableMap<String, QuestState> = linkedMapOf(),
    var map: String = "",
    var x: Int = 0,
    var y: Int = 0,
    var facing: String = "down",
    var surfing: Boolean = false,
    var biking: Boolean = false,
    var respawnMap: String = "",
    var respawnX: Int = 0,
    var respawnY: Int = 0,
    var playTimeMs: Long = 0,
    var steps: Long = 0,
    var repelSteps: Int = 0,
    var options: Options = Options(),
    /** Towns the player has visited (fly destinations). */
    val visited: MutableSet<String> = linkedSetOf(),
    /** Seed used for the game's deterministic randomness (shiny rolls, encounters). */
    var rngState: Long = System.nanoTime(),
    var startedAt: Long = System.currentTimeMillis(),
    var hallOfFame: MutableList<List<String>> = mutableListOf(),
    /** Last-visited Pokémon Center for the "blackout" return. */
    var lastCenterMap: String = "",
    /** Where `-> @back` warps return to (set when entering a map through a warp). */
    var backMap: String = "",
    var backX: Int = 0,
    var backY: Int = 0,
    /** Key item registered to SELECT (e.g. bicycle). */
    var registeredItem: String? = null,
    /** An unfinished link trade (save format 4); null when there is none. */
    var pendingTrade: PendingTrade? = null,
    /** Link battles won, lost, drawn and void, and link trades done (trainer card). */
    var linkRecord: LinkRecord = LinkRecord(),
    var pendingTradeEvolution: PendingTradeEvolution? = null,
) {
    fun hasFlag(f: String) = f in flags
    fun setFlag(f: String) { flags.add(f) }
    fun clearFlag(f: String) { flags.remove(f) }
    fun itemCount(id: String) = bag[id] ?: 0

    /** How many more of [id] the bag accepts: stacks hold at most [MAX_STACK]; a TM (reusable) is owned once. */
    fun itemRoom(id: String): Int = (if (id.startsWith("tm:")) 1 else MAX_STACK) - itemCount(id)

    /**
     * Adds up to [qty] of [id] and returns the amount actually stored (the rest is NOT added, so callers can keep the
     * remainder pending or refuse the transaction instead of silently losing it). Non-positive quantities add nothing.
     * A TM is reusable, so a second copy of an owned TM is never stored and counts as accepted (nothing is lost).
     */
    fun addItem(id: String, qty: Int = 1): Int {
        if (qty <= 0) return 0
        if (id.startsWith("tm:") && itemCount(id) > 0) return qty
        val accepted = minOf(qty, itemRoom(id).coerceAtLeast(0))
        if (accepted > 0) bag[id] = itemCount(id) + accepted
        return accepted
    }

    /** Adds [amount] yen (negative deducts) and keeps the wallet within 0..[MAX_MONEY]. Returns the real change. */
    fun addMoney(amount: Int): Int {
        val before = money
        money = (before.toLong() + amount).coerceIn(0L, MAX_MONEY.toLong()).toInt()
        return money - before
    }

    fun removeItem(id: String, qty: Int = 1): Boolean {
        val have = bag[id] ?: 0
        if (have < qty) return false
        if (have == qty) bag.remove(id) else bag[id] = have - qty
        return true
    }

    /** Adds a Pokémon to the party, or to the first free PC slot. Returns "party", "box:<n>" or null if storage is full. */
    fun addPokemon(mon: Pokemon): String? {
        if (party.size < 6) { party.add(mon); return "party" }
        for ((bi, box) in boxes.withIndex()) {
            val slot = box.indexOfFirst { it == null }
            if (slot >= 0) { box[slot] = mon; return "box:$bi" }
        }
        return null
    }

    fun badgeCount() = badges.size

    companion object {
        const val MAX_STACK = 999
        const val MAX_MONEY = 9_999_999
    }

    /** Every Pokémon the player owns, party first, then boxes in order. */
    fun ownedPokemon(): List<Pokemon> = party + boxes.flatMap { it.filterNotNull() }

    fun findByUid(uid: Long): Pokemon? = ownedPokemon().firstOrNull { it.uid == uid }

    /** Where a Pokémon is stored: "party", "box:<n>" or null. */
    fun locationOf(uid: Long): String? {
        if (party.any { it.uid == uid }) return "party"
        for ((bi, box) in boxes.withIndex()) if (box.any { it?.uid == uid }) return "box:$bi"
        return null
    }
}
