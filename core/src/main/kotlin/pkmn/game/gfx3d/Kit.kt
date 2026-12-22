package pkmn.game.gfx3d

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g3d.Model
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute
import com.badlogic.gdx.graphics.g3d.loader.G3dModelLoader
import com.badlogic.gdx.utils.JsonReader
import kotlinx.serialization.Serializable
import pkmn.engine.data.ContentJson
import pkmn.engine.data.ContentSource
import pkmn.engine.save.Options
import pkmn.engine.world.Connection
import pkmn.engine.world.MapData

@Serializable
internal enum class Kind { flat, block, prop, step, bridge, water, part }

@Serializable
internal data class Piece(
    val kind: Kind, val model: String? = null, val height: Float = 0f, val ground: String? = null,
    val owner: String? = null, val dx: Int = 0, val dy: Int = 0,
)

@Serializable
internal data class Kit(val tiles: Map<String, Piece>, val buildings: Map<String, String>) {
    fun loadModel(): Model {
        val model = G3dModelLoader(JsonReader()).loadModel(Gdx.files.internal("gfx/kit3d/kit.g3dj.json"))
        for (material in model.materials) {
            val diffuse = material.get(TextureAttribute.Diffuse) as TextureAttribute
            diffuse.textureDescription.texture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest)
        }
        return model
    }
}

@Serializable
internal data class Building(val prefab: String, val x: Int, val y: Int)

/** Only the renderer reads these extra fields from the compiled map. */
@Serializable
internal data class MapGraphics(
    val render3d: Boolean = false, val buildings: List<Building> = emptyList(), val flatParts: Set<Int> = emptySet(),
) {
    fun enabled(options: Options, mobile: Boolean) = render3d && (options.overworld3d ?: !mobile)
}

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
