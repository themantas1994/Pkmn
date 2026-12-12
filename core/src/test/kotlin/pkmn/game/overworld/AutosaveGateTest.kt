package pkmn.game.overworld

import kotlin.test.*
import org.junit.jupiter.api.io.TempDir
import pkmn.engine.battle.BattleOutcome
import pkmn.engine.battle.Choice
import pkmn.engine.campaign.GameContext
import pkmn.engine.campaign.WorldContent
import pkmn.engine.data.Dex
import pkmn.engine.data.DirectoryContentSource
import pkmn.engine.save.LoadResult
import pkmn.engine.save.SaveManager
import pkmn.engine.world.ScriptRequest
import pkmn.engine.world.ScriptVM
import java.io.File

class AutosaveGateTest {
    @Test
    fun `scripted catch and flag survive restart together before and after naming`(@TempDir dir: File) {
        val dex = Dex.loadDefault()
        val content = WorldContent(DirectoryContentSource(File(System.getProperty("pkmn.assets"))))
        val ctx = GameContext(dex, content, GameContext.newGame(content, "ARI", "f", "KAI", 99))
        val gate = AutosaveGate()
        val saves = SaveManager(dir, dex)
        fun restart() = GameContext(dex, content, assertIs<LoadResult.Ok>(saves.load()).state)
        ctx.state.map = "coral_route17"
        ctx.state.x = 20
        ctx.state.y = 4
        ctx.acquire(ctx.factory.create("pikachu", 40, ctx.rng), false)
        ctx.state.addItem("masterball")
        saves.save(ctx.state)

        gate.scriptStarted()
        val vm = ScriptVM(ctx, content.scripts.getValue("p3c_articuno"), { content.scripts[it] }, "articuno")
        while (true) {
            val req = vm.next() ?: break
            if (req is ScriptRequest.WildBattle) {
                val battle = ctx.createWildBattle(req.mon, null, canRun = false)
                battle.start()
                assertNull(battle.choose(battle.player, Choice.UseItem("masterball")))
                battle.advance()
                assertEquals(BattleOutcome.CAUGHT, battle.outcome)
                ctx.applyBattleResult(battle, null)
                assertTrue(gate.deferCapture(assertNotNull(ctx.lastCapture)))
                assertNull(gate.nextCapture())
                assertEquals(1, restart().state.party.size)
                vm.resume(1)
            } else if (req.blocking) vm.resume()
        }
        assertTrue(gate.scriptEnded())
        saves.save(ctx.state)
        assertNotNull(gate.nextCapture())
        assertNull(gate.nextCapture())
        val loaded = restart()
        assertTrue(loaded.state.hasFlag("p3c_caught_articuno"))
        val caught = assertNotNull(loaded.nextPendingNickname())
        assertEquals("articuno", caught.speciesId)
        assertNull(loaded.resolveNickname(caught.uid, "ICE"))
        saves.save(loaded.state)
        val named = restart()
        assertNull(named.nextPendingNickname())
        assertTrue(named.state.hasFlag("p3c_caught_articuno"))
        assertEquals("ICE", named.state.party.single { it.uid == caught.uid }.nickname)
    }

    @Test
    fun `autosave requested after a scripted battle waits until the script has applied its rewards`() {
        val g = AutosaveGate()
        g.scriptStarted()
        assertFalse(g.request(busy = false), "battle ended mid-script: scriptBusy is already false but the script still runs")
        assertFalse(g.request(busy = false), "a pause/background save is deferred too")
        assertTrue(g.scriptEnded(), "script completion releases the deferred save")
        assertFalse(g.scriptEnded(), "only once")
    }

    @Test
    fun `an interrupted or lost script still releases the deferred save when it ends`() {
        val g = AutosaveGate()
        g.scriptStarted()
        assertFalse(g.request(busy = true))
        assertTrue(g.scriptEnded()) // ScriptHost.finish also runs when the VM aborts after a loss or a script error
    }

    @Test
    fun `nested scripts release the save only when the outermost one ends`() {
        val g = AutosaveGate()
        g.scriptStarted(); g.scriptStarted()
        assertFalse(g.request(busy = false))
        assertFalse(g.scriptEnded())
        assertTrue(g.scriptEnded())
    }

    @Test
    fun `outside scripts autosave runs immediately unless busy`() {
        val g = AutosaveGate()
        assertTrue(g.request(busy = false))
        assertFalse(g.request(busy = true))
    }
}
