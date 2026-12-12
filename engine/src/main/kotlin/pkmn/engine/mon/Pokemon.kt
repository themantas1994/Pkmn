package pkmn.engine.mon

import kotlinx.serialization.Serializable
import pkmn.engine.data.*
import pkmn.engine.util.Rng
import pkmn.engine.util.toId

enum class Nature(val plus: Stat?, val minus: Stat?) {
    HARDY(null, null), LONELY(Stat.ATK, Stat.DEF), BRAVE(Stat.ATK, Stat.SPE), ADAMANT(Stat.ATK, Stat.SPA), NAUGHTY(Stat.ATK, Stat.SPD),
    BOLD(Stat.DEF, Stat.ATK), DOCILE(null, null), RELAXED(Stat.DEF, Stat.SPE), IMPISH(Stat.DEF, Stat.SPA), LAX(Stat.DEF, Stat.SPD),
    TIMID(Stat.SPE, Stat.ATK), HASTY(Stat.SPE, Stat.DEF), SERIOUS(null, null), JOLLY(Stat.SPE, Stat.SPA), NAIVE(Stat.SPE, Stat.SPD),
    MODEST(Stat.SPA, Stat.ATK), MILD(Stat.SPA, Stat.DEF), QUIET(Stat.SPA, Stat.SPE), BASHFUL(null, null), RASH(Stat.SPA, Stat.SPD),
    CALM(Stat.SPD, Stat.ATK), GENTLE(Stat.SPD, Stat.DEF), SASSY(Stat.SPD, Stat.SPE), CAREFUL(Stat.SPD, Stat.SPA), QUIRKY(null, null);

    /** Stat multiplier in percent: 110 for the raised stat, 90 for the lowered one, 100 otherwise (HP is never changed). */
    fun percent(stat: Stat): Int = when {
        stat == Stat.HP || plus == null -> 100
        stat == plus -> 110
        stat == minus -> 90
        else -> 100
    }
    fun multiplier(stat: Stat): Double = percent(stat) / 100.0
    val label: String get() = name.lowercase().replaceFirstChar { it.uppercase() }
}

enum class Gender { MALE, FEMALE, NONE }

/** Persistent (non-volatile) status conditions that survive switching and the end of battle. */
enum class MajorStatus(val id: String, val label: String) {
    BURN("brn", "BRN"), PARALYSIS("par", "PAR"), POISON("psn", "PSN"), TOXIC("tox", "PSN"), SLEEP("slp", "SLP"), FREEZE("frz", "FRZ");
    companion object { fun byId(id: String?): MajorStatus? = entries.firstOrNull { it.id == id } }
}

@Serializable
data class StatSpread(var hp: Int = 0, var atk: Int = 0, var def: Int = 0, var spa: Int = 0, var spd: Int = 0, var spe: Int = 0) {
    operator fun get(s: Stat) = when (s) { Stat.HP -> hp; Stat.ATK -> atk; Stat.DEF -> def; Stat.SPA -> spa; Stat.SPD -> spd; Stat.SPE -> spe }
    operator fun set(s: Stat, v: Int) {
        when (s) { Stat.HP -> hp = v; Stat.ATK -> atk = v; Stat.DEF -> def = v; Stat.SPA -> spa = v; Stat.SPD -> spd = v; Stat.SPE -> spe = v }
    }
    val total get() = hp + atk + def + spa + spd + spe
    fun copySpread() = StatSpread(hp, atk, def, spa, spd, spe)
}

@Serializable
data class MoveSlot(val id: String, var pp: Int, var ppUps: Int = 0) {
    fun maxPp(dex: Dex): Int {
        val base = dex.moveOrNull(id)?.pp ?: 5
        return if (dex.moveOrNull(id)?.noPPBoosts == true) base else base + base * ppUps / 5
    }
}

/**
 * A Pokémon owned by a trainer or encountered in the wild. This is the persistent model that is saved;
 * battle-only state lives in [pkmn.engine.battle.BattleMon].
 */
@Serializable
class Pokemon(
    var speciesId: String,
    var level: Int,
    /** The nature the Pokémon was born with. Never rerolled; evolution keeps it (it decides Toxtricity's form). */
    var nature: Nature = Nature.HARDY,
    val ivs: StatSpread = StatSpread(31, 31, 31, 31, 31, 31),
    val evs: StatSpread = StatSpread(),
    /** Ability slot: "0", "1", "H" or "S". */
    var abilitySlot: String = "0",
    val moves: MutableList<MoveSlot> = mutableListOf(),
    var heldItem: String? = null,
    var gender: Gender = Gender.NONE,
    var shiny: Boolean = false,
    var nickname: String? = null,
    var exp: Int = 0,
    var hp: Int = -1,
    var status: MajorStatus? = null,
    /** Remaining sleep turns while asleep (persists out of battle for save fidelity). */
    var sleepTurns: Int = 0,
    var friendship: Int = 70,
    var teraType: String? = null,
    var gmaxFactor: Boolean = false,
    var dynamaxLevel: Int = 10,
    var ball: String = "pokeball",
    var otName: String = "",
    var otId: Int = 0,
    var metLocation: String = "",
    /**
     * Level at which the player got this Pokémon: the met level of a capture, the received level of a gift, trade,
     * fossil or starter (every received Pokémon is created on receipt). Evolution keeps it. Badge obedience compares it.
     */
    var metLevel: Int = 1,
    /** Received from someone else (gift, starter, fossil, in-game trade) rather than caught or hatched by the player. */
    var outsider: Boolean = false,
    /** Unique id for this individual (used for party/box identity and evolution tracking). */
    var uid: Long = 0,
    /** Counters used by special evolution conditions (critical hits landed, specific move uses, ...). */
    val counters: MutableMap<String, Int> = mutableMapOf(),
    var fainted: Boolean = false,
    /** Nature applied to stats by a Mint (Generation VIII+). The original [nature] is kept and still shown. */
    var mintNature: Nature? = null,
    /**
     * The met level the Pokémon had with its original trainer, kept while it is away after a link trade (the receiver
     * sets [metLevel] to the received level). It travels with the Pokémon, so a trade back home restores it. Null while
     * the Pokémon has never left its original trainer.
     */
    var originalMetLevel: Int? = null,
    /** Slot from an earlier evolution, e.g. hidden Caterpie while Metapod has only slot 0. */
    var dormantAbilitySlot: String? = null,
) {
    /** The nature that modifies stats: the Mint's if one was used, otherwise the original nature. */
    val statNature: Nature get() = mintNature ?: nature

    fun species(dex: Dex): SpeciesData = dex.species(speciesId)

    fun displayName(dex: Dex): String = nickname ?: species(dex).name

    fun inheritedSlot(dex: Dex, slot: String): Boolean {
        var sp = species(dex)
        val seen = mutableSetOf<String>()
        while (seen.add(sp.id)) {
            sp = sp.prevo?.let { dex.speciesOrNull(it) } ?: break
            if (slot in sp.abilities) return true
        }
        return false
    }

    /** Preserve inherited slots that temporarily disappear without legitimising arbitrary bad slots. */
    fun reconcileAbility(dex: Dex) {
        val sp = species(dex)
        val wanted = dormantAbilitySlot ?: abilitySlot
        if (wanted in sp.abilities) {
            abilitySlot = wanted
            dormantAbilitySlot = null
        } else if (inheritedSlot(dex, wanted) && "0" in sp.abilities) {
            dormantAbilitySlot = wanted
            abilitySlot = "0"
        }
    }

    fun ability(dex: Dex): String {
        val sp = species(dex)
        return sp.abilities[abilitySlot] ?: sp.abilities["0"] ?: "noability"
    }

    fun stat(dex: Dex, stat: Stat): Int = calcStat(species(dex), stat, level, ivs[stat], evs[stat], statNature)

    fun maxHp(dex: Dex): Int = stat(dex, Stat.HP)

    fun ensureHp(dex: Dex) { if (hp < 0) hp = maxHp(dex) }

    val isFainted get() = hp == 0

    fun healFully(dex: Dex) {
        hp = maxHp(dex); status = null; sleepTurns = 0; fainted = false
        for (m in moves) m.pp = m.maxPp(dex)
    }

    fun expToNextLevel(dex: Dex): Int =
        if (level >= 100) 0 else species(dex).growthRate.expForLevel(level + 1) - exp

    fun copy(): Pokemon = kotlinx.serialization.json.Json.decodeFromString(serializer(),
        kotlinx.serialization.json.Json.encodeToString(serializer(), this))

    companion object {
        /**
         * Generation III+ stat formula (integer arithmetic, each division rounds down):
         * HP = floor((2B + IV + floor(EV/4)) x L / 100) + L + 10; other = floor((floor((2B + IV + floor(EV/4)) x L / 100) + 5) x N),
         * with N = 110/100, 90/100 or 1 from the nature. Shedinja's HP is always 1.
         */
        fun calcStat(sp: SpeciesData, stat: Stat, level: Int, iv: Int, ev: Int, nature: Nature): Int {
            val base = sp.baseStats[stat]
            if (stat == Stat.HP) {
                sp.maxHP?.let { return it }
                return (2 * base + iv + ev / 4) * level / 100 + level + 10
            }
            val raw = (2 * base + iv + ev / 4) * level / 100 + 5
            return raw * nature.percent(stat) / 100
        }
    }
}

/** Creates Pokémon with legal randomised attributes. */
class PokemonFactory(private val dex: Dex) {
    private var uidCounter = System.nanoTime()

    fun nextUid(): Long = ++uidCounter

    fun create(
        speciesId: String,
        level: Int,
        rng: Rng,
        shinyOdds: Int = 4096,
        perfectIvs: Int = 0,
        moves: List<String>? = null,
        abilitySlot: String? = null,
        item: String? = null,
        nature: Nature? = null,
        hiddenAbilityChance: Double = 0.0,
    ): Pokemon {
        val sp = dex.species(speciesId)
        val ivs = StatSpread()
        for (s in Stat.entries) ivs[s] = rng.nextInt(32)
        if (perfectIvs > 0) Stat.entries.shuffled(rng.asKotlinRandom()).take(perfectIvs).forEach { ivs[it] = 31 }
        val slot = abilitySlot ?: run {
            if (hiddenAbilityChance > 0 && "H" in sp.abilities && rng.nextDouble() < hiddenAbilityChance) "H"
            else if ("1" in sp.abilities && rng.nextBoolean()) "1" else "0"
        }
        val gender = when {
            sp.genderless -> Gender.NONE
            rng.nextDouble() < sp.maleRatio -> Gender.MALE
            else -> Gender.FEMALE
        }
        val mon = Pokemon(
            speciesId = sp.id, level = level, nature = nature ?: Nature.entries[rng.nextInt(25)], ivs = ivs,
            abilitySlot = slot, heldItem = item, gender = gender, shiny = rng.nextInt(shinyOdds) == 0,
            exp = sp.growthRate.expForLevel(level), friendship = sp.baseFriendship,
            teraType = sp.requiredTeraType ?: sp.types[rng.nextInt(sp.types.size)], uid = nextUid(), metLevel = level,
        )
        val moveIds = moves ?: defaultMoves(sp.id, level)
        for (m in moveIds.take(4)) dex.moveOrNull(m)?.let { mon.moves.add(MoveSlot(it.id, it.pp)) }
        if (mon.moves.isEmpty()) mon.moves.add(MoveSlot("tackle", 35))
        mon.hp = mon.maxHp(dex)
        return mon
    }

    /** The last four level-up moves learnable at or below [level] (standard wild Pokémon moveset rule). */
    fun defaultMoves(speciesId: String, level: Int): List<String> {
        val ls = dex.learnset(speciesId) ?: return listOf("tackle")
        val learned = ls.levelUp.filter { it.level <= level }.map { it.move }.filter { dex.moves[it]?.isNonstandard != "LGPE" || true }
        val distinct = LinkedHashSet<String>()
        for (m in learned.asReversed()) { if (distinct.size >= 4) break; distinct.add(m) }
        return distinct.toList().asReversed().ifEmpty { listOf("tackle") }
    }
}

/** Experience, level-up move learning and evolution checks. */
class Progression(private val dex: Dex) {
    private companion object {
        val LOW_KEY = setOf("LONELY", "BOLD", "RELAXED", "TIMID", "SERIOUS", "MODEST", "MILD", "QUIET", "BASHFUL", "CALM", "GENTLE", "CAREFUL")
    }

    data class LevelUpResult(val newLevel: Int, val newMoves: List<String>, val statsBefore: Map<Stat, Int>, val statsAfter: Map<Stat, Int>)

    /** Gen 5+/7+ scaled experience formula. The caller decides who earns it: participants always get this amount;
     * with the party-wide Exp. Share option, benched members get half of it ([Battle.awardExp]). Nothing is split here. */
    fun expYield(defeated: Pokemon, victorLevel: Int, trainerBattle: Boolean, luckyEgg: Boolean = false, traded: Boolean = false): Int {
        val sp = defeated.species(dex)
        val b = sp.baseExp.toDouble()
        val l = defeated.level.toDouble()
        val lp = victorLevel.toDouble()
        val base = b * l / 5.0
        val scale = Math.pow((2 * l + 10) / (l + lp + 10), 2.5)
        var exp = base * scale + 1
        if (trainerBattle) exp *= 1.5
        if (luckyEgg) exp *= 1.5
        if (traded) exp *= 1.5
        return exp.toInt().coerceAtLeast(1)
    }

    /** Adds experience, returning one result per level gained. HP is raised by the max-HP increase. */
    fun addExp(mon: Pokemon, amount: Int): List<LevelUpResult> {
        val results = ArrayList<LevelUpResult>()
        val sp = mon.species(dex)
        mon.exp = (mon.exp + amount).coerceAtMost(sp.growthRate.expForLevel(100))
        while (mon.level < 100 && mon.exp >= sp.growthRate.expForLevel(mon.level + 1)) {
            val before = Stat.entries.associateWith { mon.stat(dex, it) }
            mon.level++
            val after = Stat.entries.associateWith { mon.stat(dex, it) }
            if (!mon.isFainted) mon.hp = (mon.hp + (after.getValue(Stat.HP) - before.getValue(Stat.HP))).coerceAtMost(after.getValue(Stat.HP))
            results.add(LevelUpResult(mon.level, movesLearnedAt(mon.speciesId, mon.level), before, after))
        }
        return results
    }

    fun movesLearnedAt(speciesId: String, level: Int): List<String> =
        dex.learnset(speciesId)?.levelUp?.filter { it.level == level }?.map { it.move }?.distinct() ?: emptyList()

    /** Moves learned upon evolving (level 0 entries) plus moves at the current level. */
    fun movesOnEvolution(speciesId: String, level: Int): List<String> =
        dex.learnset(speciesId)?.levelUp?.filter { it.level == 0 || it.level == level }?.map { it.move }?.distinct() ?: emptyList()

    fun canLearnMachine(mon: Pokemon, moveId: String): Boolean {
        val id = toId(moveId)
        var sp: SpeciesData? = mon.species(dex)
        while (sp != null) {
            val ls = dex.learnset(sp.id)
            if (ls != null && (id in ls.machine || ls.levelUp.any { it.move == id })) return true
            sp = sp.prevo?.let { dex.speciesOrNull(it) }
        }
        return false
    }

    /** Move-relearner list: every level-up move at or below the current level not already known. */
    fun relearnableMoves(mon: Pokemon): List<String> {
        val ls = dex.learnset(mon.speciesId) ?: return emptyList()
        val known = mon.moves.map { it.id }.toSet()
        return ls.levelUp.filter { it.level <= mon.level }.map { it.move }.distinct().filter { it !in known }
    }

    data class EvolutionContext(
        val isNight: Boolean = false,
        val isDusk: Boolean = false,
        val raining: Boolean = false,
        val party: List<Pokemon> = emptyList(),
        val usedItem: String? = null,
        val linkingCord: Boolean = false,
        val locationTags: Set<String> = emptySet(),
        val region: String = "Tessera",
        val coins: Int = 0,
        val deviceUpsideDown: Boolean = false,
        /** Battle environment of the current map (plain, grass, cave, sand, indoor, building...): decides Burmy's cloak. */
        val environment: String = "plain",
        /** The player just spun on the spot in the overworld (Milcery evolves if it holds a Sweet). */
        val spun: Boolean = false,
        /** The Pokémon was just received in a link trade: trade evolutions apply (an Everstone still blocks them). */
        val traded: Boolean = false,
        /** With [traded]: the species it was traded for, which decides `tradewith:` (Karrablast and Shelmet). */
        val tradePartner: String? = null,
    )

    /** Returns the species this Pokémon would evolve into now, or null. Unusable region-specific evolutions are skipped. */
    fun evolutionTarget(mon: Pokemon, ctx: EvolutionContext): String? {
        val sp = mon.species(dex)
        if (mon.heldItem == "everstone" && ctx.usedItem == null && !ctx.linkingCord) return null
        // Level-up style evolutions only happen on a plain check, never as the result of an item, cord or trade.
        val plain = ctx.usedItem == null && !ctx.linkingCord && !ctx.traded
        val ok = ArrayList<EvolutionData>()
        for (evo in sp.evolutions) {
            if (dex.speciesOrNull(evo.target) == null) continue
            if (evo.gender != null && (evo.gender == "M") != (mon.gender == Gender.MALE)) continue
            if (!conditionMet(mon, evo, ctx)) continue
            val met = when (evo.method) {
                EvolutionMethod.LEVEL -> plain && mon.level >= (evo.level ?: 1)
                EvolutionMethod.LEVEL_FRIENDSHIP -> plain && mon.friendship >= 160
                EvolutionMethod.LEVEL_MOVE -> plain && mon.moves.any { it.id == evo.move }
                EvolutionMethod.LEVEL_HOLD -> plain && mon.heldItem == evo.item
                EvolutionMethod.LEVEL_EXTRA -> plain && mon.level >= (evo.level ?: 1)
                EvolutionMethod.USE_ITEM -> ctx.usedItem != null && ctx.usedItem == evo.item
                // A link trade, or in single-player the official Linking Cord item (from Legends: Arceus).
                EvolutionMethod.TRADE -> (ctx.linkingCord || ctx.traded) && (evo.item == null || mon.heldItem == evo.item)
                EvolutionMethod.OTHER -> plain && otherMet(mon, evo, ctx)
            }
            if (met) ok.add(evo)
        }
        if (ok.isEmpty()) return null
        if (ok.size == 1) return ok[0].target
        return pickBranch(mon, ok, ctx)
    }

    /**
     * Chooses between several satisfied evolutions. More specific requirements win (Sylveon's Fairy move over
     * Espeon/Umbreon's friendship); the official games' hidden rules decide personality-based branches.
     */
    private fun pickBranch(mon: Pokemon, ok: List<EvolutionData>, ctx: EvolutionContext): String {
        fun has(id: String) = ok.firstOrNull { it.target == id }?.target
        return when (mon.species(dex).id) {
            // Wurmple: decided by personality value in the official games; we use the individual's uid.
            "wurmple" -> (if (mon.uid % 2 == 0L) has("silcoon") else has("cascoon")) ?: ok[0].target
            // Cosmoem: Solgaleo by day, Lunala at night (stand-in for the Sun/Moon version split).
            "cosmoem" -> (if (ctx.isNight) has("lunala") else has("solgaleo")) ?: ok[0].target
            // Toxel: Low Key form for the natures listed in the official games.
            "toxel" -> (if (mon.nature.name in LOW_KEY) has("toxtricitylowkey") else has("toxtricity")) ?: ok[0].target
            // 1-in-100 rare forms (Dudunsparce Three-Segment, Maushold Family of Four).
            "dunsparce" -> (if (mon.uid % 100 == 0L) has("dudunsparcethreesegment") else has("dudunsparce")) ?: ok[0].target
            "tandemaus" -> (if (mon.uid % 100 == 0L) has("mausholdfour") else has("maushold")) ?: ok[0].target
            // Burmy's cloak follows where it last battled: Sandy in caves and sand, Trash indoors, Plant elsewhere.
            "burmy" -> when (ctx.environment) {
                "cave", "sand" -> has("wormadamsandy")
                "indoor", "building" -> has("wormadamtrash")
                else -> has("wormadam")
            } ?: ok.maxByOrNull { specificity(it) }!!.target
            else -> ok.maxByOrNull { specificity(it) }!!.target
        }
    }

    private fun specificity(e: EvolutionData): Int = when (e.method) {
        EvolutionMethod.LEVEL_MOVE, EvolutionMethod.LEVEL_HOLD, EvolutionMethod.USE_ITEM, EvolutionMethod.TRADE -> 4
        EvolutionMethod.LEVEL_EXTRA, EvolutionMethod.OTHER -> 3
        EvolutionMethod.LEVEL_FRIENDSHIP -> 2
        EvolutionMethod.LEVEL -> 1
    } * 10 + (e.conditionCode?.split('&')?.size ?: 0)

    private fun conditionMet(mon: Pokemon, evo: EvolutionData, ctx: EvolutionContext): Boolean {
        val code = evo.conditionCode ?: return true
        return code.split('&').all { c ->
            when {
                c == "night" -> ctx.isNight
                c == "day" -> !ctx.isNight
                c == "dusk" -> ctx.isDusk
                c == "rain" -> ctx.raining
                c == "atk>def" -> mon.stat(dex, Stat.ATK) > mon.stat(dex, Stat.DEF)
                c == "atk<def" -> mon.stat(dex, Stat.ATK) < mon.stat(dex, Stat.DEF)
                c == "atk=def" -> mon.stat(dex, Stat.ATK) == mon.stat(dex, Stat.DEF)
                c.startsWith("party:") -> ctx.party.any { it !== mon && it.speciesId == c.removePrefix("party:") }
                c.startsWith("partytype:") -> ctx.party.any { it !== mon && c.removePrefix("partytype:") in it.species(dex).types }
                // A link trade needs the right partner; the Linking Cord replaces the partner requirement.
                c.startsWith("tradewith:") -> if (ctx.traded) ctx.tradePartner?.let { dex.speciesOrNull(it)?.baseSpecies ?: it } == c.removePrefix("tradewith:") else true
                c.startsWith("location:") -> c.removePrefix("location:") in ctx.locationTags
                c == "movetype:Fairy+friendship" -> mon.friendship >= 160 && mon.moves.any { dex.moveOrNull(it.id)?.type == "Fairy" }
                // Inkay: hold the device upside-down; on desktop/tests the context flag substitutes.
                c == "upsidedown" -> ctx.deviceUpsideDown
                c.startsWith("region:") -> c.removePrefix("region:") == ctx.region
                else -> true // remaining codes are evaluated by otherMet
            }
        }
    }

    private fun otherMet(mon: Pokemon, evo: EvolutionData, ctx: EvolutionContext): Boolean {
        val code = evo.conditionCode ?: return false
        return when {
            code.startsWith("moveuses:") -> {
                val (_, move, n) = code.split(':'); (mon.counters["use:$move"] ?: 0) >= n.toInt() && mon.level >= (evo.level ?: 1)
            }
            code.startsWith("crits:") -> (mon.counters["crits"] ?: 0) >= code.removePrefix("crits:").toInt()
            code.startsWith("recoil:") -> (mon.counters["recoil"] ?: 0) >= code.removePrefix("recoil:").toInt()
            code.startsWith("hplost:") -> (mon.counters["hplost"] ?: 0) >= code.removePrefix("hplost:").toInt() && "dustybowl" in ctx.locationTags
            code.startsWith("steps:") -> (mon.counters["steps"] ?: 0) >= code.removePrefix("steps:").toInt()
            code.startsWith("coins:") -> ctx.coins >= code.removePrefix("coins:").toInt()
            code.startsWith("defeat:") -> (mon.counters["defeat:${code.split(':')[1]}"] ?: 0) >= code.split(':')[2].toInt()
            code == "fullmoon" -> ctx.usedItem == null && ctx.isNight && "fullmoon" in ctx.locationTags
            code == "spin" -> ctx.spun && mon.heldItem?.endsWith("sweet") == true
            code.startsWith("tower:") -> false
            else -> false
        }
    }
}
