package pkmn.game.gfx3d

import kotlinx.serialization.Serializable
import pkmn.engine.data.ContentJson
import pkmn.engine.data.ContentSource
import pkmn.engine.save.Options
import pkmn.engine.world.Connection
import pkmn.engine.world.MapData

/**
 * flat: the tile's art on the ground. water: sunken, with banks. block: a wall with the art on top and sides. box: furniture.
 * chair: a walkable seat with legs and a back, turned away from its table. table: a top on legs, joined to adjacent tables.
 * card: the object cut out of the art, standing with some thickness. gate: the whole art upright at the back of a walkable tile.
 * step: a low ledge. bridge: a deck with rails. part: belongs to a building or to the tile named [Piece.owner].
 */
@Serializable
internal enum class Kind { flat, water, block, box, chair, table, card, gate, step, bridge, part }

@Serializable
internal data class Piece(
    val kind: Kind, val height: Float = 0f, val depth: Float = 1f, val width: Float = 1f, val ground: String? = null,
    val owner: String? = null, val dx: Int = 0, val dy: Int = 0, val top: String? = null,
)

/** [buildings] maps a prefab id to its footprint, "WxD" in tiles; [colours] names the flat RRGGBB colours of modelled parts. */
@Serializable
internal data class Kit(val tiles: Map<String, Piece>, val buildings: Map<String, String>, val colours: Map<String, String>) {
    fun footprint(prefab: String): Pair<Int, Int> {
        val (w, d) = buildings.getValue(prefab).split('x')
        return w.toInt() to d.toInt()
    }
}

@Serializable
internal data class Building(val prefab: String, val x: Int, val y: Int)

/** A showcase angle that the camera eases to while the player is inside it. */
@Serializable
internal data class CameraZone(val x: Int, val y: Int, val w: Int, val h: Int, val pitch: Float, val fov: Float, val yaw: Float) {
    fun contains(px: Int, py: Int) = px >= x && px < x + w && py >= y && py < y + h
}

/** Only the renderer reads these extra fields from the compiled map. */
@Serializable
internal data class MapGraphics(
    val render3d: Boolean = false, val buildings: List<Building> = emptyList(), val flatParts: Set<Int> = emptySet(),
    /** Row-major levels of [LEVEL] units, or empty for a level map. */
    val heights: List<Int> = emptyList(), val cameras: List<CameraZone> = emptyList(),
) {
    fun lift(map: MapData, x: Int, y: Int): Float = if (heights.isEmpty() || !map.inBounds(x, y)) 0f else heights[y * map.width + x] * LEVEL

    fun enabled(options: Options, mobile: Boolean) = render3d && (options.overworld3d ?: !mobile)
}

internal const val LEVEL = .5f

internal class GraphicsIndex(private val source: ContentSource) {
    private val cache = mutableMapOf<String, MapGraphics>()
    operator fun get(id: String): MapGraphics = cache.getOrPut(id) {
        source.read("maps/$id.json")?.let { ContentJson.decodeFromString(MapGraphics.serializer(), it) } ?: MapGraphics()
    }
}

/** A conservative apron around any possible player tile, including the far corners of the frustum. */
internal data class Neighbour(val ox: Int, val oy: Int, val xs: IntRange, val ys: IntRange, val flat: Boolean) {
    companion object {
        fun strip(map: MapData, edge: Connection, other: MapData, graphics: MapGraphics): Neighbour {
            val (x, y) = when (edge.direction) {
                "north" -> edge.offset to -other.height
                "south" -> edge.offset to map.height
                "west" -> -other.width to edge.offset
                else -> map.width to edge.offset
            }
            val margin = 14
            fun range(origin: Int, size: Int, limit: Int) =
                maxOf(0, -margin - origin) until minOf(size, limit + margin - origin)
            return Neighbour(x, y, range(x, other.width, map.width), range(y, other.height, map.height), !graphics.render3d)
        }
    }
}

internal fun edgeFade(from: MapGraphics, to: MapGraphics, options: Options, mobile: Boolean) =
    from.enabled(options, mobile) != to.enabled(options, mobile)
