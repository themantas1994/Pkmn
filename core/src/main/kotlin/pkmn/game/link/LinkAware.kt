package pkmn.game.link

import pkmn.engine.link.LinkAddress
import java.net.Inet4Address
import java.net.NetworkInterface

/** Implemented by screens that hold a link session, so the app can tell them it is going to the background. */
interface LinkAware {
    fun onAppPaused()
    /** Called every frame while this screen is under another one: pump the session. */
    fun linkTick() {}
}

/** A one-line description of the screen's state, for the desktop automation (`log`, `waitstate`). */
interface LinkDebug { fun debugState(): String }

/** The device's IPv4 addresses on the local network (site-local ones first), from `java.net` alone. */
object LocalAddresses {
    fun ipv4(): List<String> {
        val candidates = try {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { runCatching { it.isUp }.getOrDefault(false) }
                .flatMap { iface -> iface.inetAddresses.toList().filterIsInstance<Inet4Address>()
                    .mapNotNull { address -> address.hostAddress?.let { iface.name to it } } }
        } catch (_: Exception) { emptyList() }
        return eligible(candidates)
    }

    private val wifi = listOf("wlan", "wifi", "ap", "swlan", "wl")
    private val secondary = listOf("docker", "br-", "veth", "virbr", "podman", "tun", "utun", "tap", "wg",
        "tailscale", "rmnet", "ccmni", "pdp_ip", "wwan", "cell")

    /** Prefer Wi-Fi or hotspot, then other LAN interfaces. Keep tunnel, container and cellular IPs as fallbacks. */
    internal fun eligible(candidates: List<Pair<String, String>>): List<String> =
        candidates.filter { (_, ip) -> LinkAddress.isLocal(ip) && !ip.startsWith("127.") }
            .sortedBy { (name, ip) ->
                when {
                    ip.startsWith("169.254.") -> 3
                    wifi.any { name.startsWith(it, ignoreCase = true) } -> 0
                    secondary.any { name.startsWith(it, ignoreCase = true) } -> 2
                    else -> 1
                }
            }.map { it.second }.distinct().ifEmpty { listOf("127.0.0.1") }
}
