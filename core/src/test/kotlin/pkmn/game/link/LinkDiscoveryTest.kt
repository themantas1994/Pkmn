package pkmn.game.link

import pkmn.engine.link.LinkProtocol
import kotlin.test.*

/** The announcement a host broadcasts and what the guest's list accepts from it. */
class LinkDiscoveryTest {
    @Test fun addressSelection() {
        val addresses = LocalAddresses.eligible(listOf("rmnet0" to "100.64.0.1", "eth0" to "10.0.0.1",
            "eth1" to "169.254.1.1", "wlan0" to "192.168.1.31", "lo" to "127.0.0.1"))
        assertEquals(listOf("192.168.1.31", "10.0.0.1", "169.254.1.1"), addresses)
        assertEquals(listOf("127.0.0.1"), LocalAddresses.eligible(emptyList()))
    }

    @Test fun incompatibleHostsExplainTheMismatchUntilTheyExpire() {
        var now = 0L
        val browser = LinkDiscovery.Browser({ now }, listen = false)
        val old = LinkDiscovery.announcement("ARI", "TRADE", 47840)
            .replace("proto=${LinkProtocol.VERSION}", "proto=1")
        browser.receive(old, "8.8.8.8")
        assertFalse(browser.incompatibleNearby)
        browser.receive(old, "192.168.0.2")
        assertTrue(browser.incompatibleNearby)
        assertTrue(browser.hosts.isEmpty())
        now += LinkDiscovery.STALE_MS
        assertFalse(browser.incompatibleNearby)
    }

    @Test fun multipleInterfaces() {
        var now = 0L
        val b = LinkDiscovery.Browser({ now }, listen = false)
        fun record(session: String, address: String) {
            val text = LinkDiscovery.announcement("ARI", "TRADE", 47840, session)
            b.record(assertNotNull(LinkDiscovery.parse(text, address, now)))
        }
        record("a", "10.0.0.1")
        now = 100
        record("a", "192.168.1.31")
        assertEquals(listOf("192.168.1.31"), b.hosts.single().alternatives)
        now = LinkDiscovery.STALE_MS
        assertEquals("192.168.1.31", b.hosts.single().address)
        record("b", "192.168.1.32")
        assertEquals(2, b.hosts.size)
    }

    @Test
    fun `an announcement is read back with the sender's address`() {
        val text = LinkDiscovery.announcement("ARI", "TRADE", 47900)
        val h = assertNotNull(LinkDiscovery.parse(text, "192.168.1.20", 5))
        assertEquals(LinkDiscovery.Host("ARI", "TRADE", "192.168.1.20", 47900, 5), h)
    }

    @Test
    fun `anything else is ignored`() {
        val ok = LinkDiscovery.announcement("ARI", "BATTLE", 47840)
        assertNull(LinkDiscovery.parse(ok, "8.8.8.8", 0), "not on the local network")
        assertNull(LinkDiscovery.parse(ok.replace("proto=${LinkProtocol.VERSION}", "proto=1"), "10.0.0.2", 0), "another link version")
        assertNull(LinkDiscovery.parse(ok.replace("port=47840", "port=0"), "10.0.0.2", 0))
        assertNull(LinkDiscovery.parse(ok.replace("mode=BATTLE", "mode=RACE"), "10.0.0.2", 0))
        assertNull(LinkDiscovery.parse(ok.replace("name=ARI", "name=\u0007"), "10.0.0.2", 0))
        assertNull(LinkDiscovery.parse("PKMN-LINK?", "10.0.0.2", 0), "a query is not a host")
        assertNull(LinkDiscovery.parse("hello", "10.0.0.2", 0))
        assertNull(LinkDiscovery.parse(ok + "\n" + "x".repeat(600), "10.0.0.2", 0), "too long")
    }

    @Test
    fun `a long name is cut to the link limit`() {
        val h = assertNotNull(LinkDiscovery.parse(LinkDiscovery.announcement("A".repeat(40), "BATTLE", 1), "10.0.0.2", 0))
        assertEquals(LinkProtocol.MAX_NAME, h.name.length)
    }

    @Test
    fun `the list keeps one entry per host, merges loopback with the LAN address, drops silent hosts and is capped`() {
        var now = 0L
        val b = LinkDiscovery.Browser({ now }, listen = false)
        b.record(LinkDiscovery.Host("ARI", "BATTLE", "192.168.1.20", 47840, now))
        b.record(LinkDiscovery.Host("ARI", "TRADE", "192.168.1.21", 47840, now))
        assertEquals(listOf("192.168.1.20", "192.168.1.21"), b.hosts.map { it.address }, "two hosts with the same name stay apart")
        b.record(LinkDiscovery.Host("ARI", "BATTLE", "127.0.0.1", 47840, now))
        assertEquals(2, b.hosts.size, "loopback copy of a LAN host merges into it")
        assertTrue(b.hosts.none { it.address.startsWith("127.") })
        now = LinkDiscovery.STALE_MS + 1
        assertTrue(b.hosts.isEmpty(), "silent hosts drop off")
        repeat(40) { i -> b.record(LinkDiscovery.Host("H$i", "BATTLE", "10.0.0.${i + 1}", 47840, now)) }
        assertEquals(LinkDiscovery.MAX_HOSTS, b.hosts.size)
    }
}

