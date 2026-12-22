package pkmn.game.gfx3d

import com.badlogic.gdx.Gdx
import pkmn.game.PkmnGame
import java.util.Locale

/** Desktop automation calls this on the GL thread. Rebuild independently of the live scene.
 * Times cover geometry assembly and ModelCache.end(), excluding the shared kit and map I/O. */
fun sceneBench(game: PkmnGame, ids: List<String>) {
    check(Gdx.gl != null) { "scenebench needs a live GL context" }
    val content = checkNotNull(game.content) { "wait for content before scenebench" }
    val graphics = GraphicsIndex(game.contentSource)
    val maps = ids.ifEmpty { content.index.maps.filter { graphics[it].render3d } }
    if (maps.isEmpty()) println("SCENEBENCH no render3d maps")
    for (id in maps) {
        require(graphics[id].render3d) { "scenebench: $id is not 3D-ready" }
        val map = content.map(id)
        for (edge in map.connections) {
            content.map(edge.map)
            graphics[edge.map]
        }
        val resources = game.assets.world3d
        val start = System.nanoTime()
        val scene = MapScene(resources, map, content, graphics)
        val ms = (System.nanoTime() - start) / 1e6
        scene.dispose()
        println("SCENEBENCH map=$id buildMs=%.3f".format(Locale.ROOT, ms))
    }
}
