package pkmn.game.link

import pkmn.engine.link.LinkAddress
import pkmn.engine.link.LinkRole
import pkmn.engine.link.LoopbackLink
import pkmn.engine.campaign.GameContext
import pkmn.engine.campaign.WorldContent
import pkmn.engine.data.Dex
import pkmn.engine.data.DirectoryContentSource
import pkmn.game.PkmnGame
import pkmn.game.Platform
import pkmn.game.input.Button
import pkmn.game.screens.KeyboardLayout
import pkmn.game.screens.NameInputScreen
import java.io.File
import kotlin.test.*

class JoinControlsTest {
    private val game = PkmnGame(object : Platform {
        override val name = "test"
        override val isMobile = true
        override val saveDir = File(System.getProperty("java.io.tmpdir"))
        override val importedAssetsDir: File? = null
    })

    private fun type(layout: KeyboardLayout, expected: String) {
        var result: String? = null
        val screen = NameInputScreen(game, "JOIN", "", expected.length, layout = layout) { result = it }
        fun tap(button: Button) {
            game.input.tap(button)
            repeat(2) { game.input.update(0.016f); screen.update(0.016f, game.input) }
        }
        var x = 0
        var y = 0
        tap(Button.A)
        tap(Button.B)
        for (ch in expected) {
            val row = layout.rows.indexOfFirst { ch in it }
            assertTrue(row >= 0, "missing $ch")
            val column = layout.rows[row].indexOf(ch)
            while (y != row) { tap(Button.DOWN); y = (y + 1) % (layout.rows.size + 1) }
            while (x != column) { tap(Button.RIGHT); x = (x + 1) % layout.rows[row].length }
            tap(Button.A)
        }
        tap(Button.START)
        assertEquals(expected, result)
    }

    @Test fun cancelWhileWaitingForOffer() {
        val content = WorldContent(DirectoryContentSource(File(System.getProperty("pkmn.assets"))))
        val dex = Dex.loadDefault()
        fun trainer(name: String, seed: Long): GameContext {
            val ctx = GameContext(dex, content, GameContext.newGame(content, name, "f", "KAI", seed))
            for (id in listOf("pidgey", "pikachu")) ctx.acquire(ctx.factory.create(id, 20, ctx.rng), false)
            return ctx
        }
        val link = LoopbackLink({ 0L })
        val ctx = trainer("ARI", 1)
        val a = LinkTradeScreen(game, ctx, LinkRole.HOST, link.a, "MIO")
        val b = LinkTradeScreen(game, trainer("MIO", 2), LinkRole.GUEST, link.b, "ARI")
        fun tick() {
            game.input.update(0.016f)
            a.update(0.016f, game.input)
            b.linkTick()
        }
        repeat(3) { tick() }
        game.input.tap(Button.A); tick()
        assertTrue("WAIT_OFFER" in a.debugState())
        game.input.tap(Button.B); tick()
        assertTrue("stage=DONE" in a.debugState())
        assertNull(ctx.state.pendingTrade)
        assertEquals(0, ctx.state.linkRecord.trades)
        a.onExit(); b.onExit()
    }

    @Test fun joinLayouts() {
        type(KeyboardLayout.LINK_CODE, LinkAddress.ALPHABET)
        type(KeyboardLayout.LINK_CODE, LinkAddress.encode("192.168.1.31")!!)
        for (ip in listOf("192.168.1.31", "192.168.1.31:47840", "10.0.0.9", "192.168.255.254:65535")) {
            type(KeyboardLayout.ADDRESS, ip)
            assertNotNull(LinkAddress.parse(ip))
        }
        assertNull(LinkAddress.parse("192.168.1.31:65536"))
    }

    @Test fun selectionSurvivesInsertionAndScrolls() {
        val list = HostList()
        fun host(n: Int) = LinkDiscovery.Host("H$n", "TRADE", "10.0.0.$n", 47840, 0)
        list.refresh(listOf(host(2), host(3)))
        list.move(1)
        list.refresh((1..16).map(::host))
        assertEquals(host(3), list.selected)
        repeat(16) {
            list.move(1)
            assertEquals(list.selected, list.visible[list.selectedRow])
        }
        list.refresh(listOf(host(1)))
        assertEquals(host(1), list.visible.single())
        list.refresh(emptyList())
        assertNull(list.selected)
    }
}
