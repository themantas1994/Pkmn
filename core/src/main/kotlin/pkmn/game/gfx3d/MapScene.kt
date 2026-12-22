package pkmn.game.gfx3d

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.VertexAttributes.Usage
import com.badlogic.gdx.graphics.g3d.*
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute
import com.badlogic.gdx.graphics.g3d.shaders.DefaultShader
import com.badlogic.gdx.graphics.g3d.utils.DefaultShaderProvider
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder
import com.badlogic.gdx.utils.Disposable
import pkmn.engine.campaign.WorldContent
import pkmn.engine.data.ContentJson
import pkmn.engine.world.MapData
import pkmn.game.gfx.Assets
import pkmn.game.gfx.TileGfx
import pkmn.game.overworld.Actor

/** GL resources shared across map changes. The kit model owns its atlas, Assets owns the 2D textures. */
internal class SceneResources(val assets: Assets) : Disposable {
    val kit = ContentJson.decodeFromString(Kit.serializer(), Gdx.files.internal("gfx/kit3d/kit.json").readString("UTF-8"))
    val model = kit.loadModel()
    // Shading is baked into the kit. Only the time-of-day ambient colour is dynamic.
    val batch = ModelBatch(DefaultShaderProvider(DefaultShader.Config().apply {
        numDirectionalLights = 0
        numPointLights = 0
        numSpotLights = 0
    }))
    val billboards = Billboards(assets)
    private val attributes = (Usage.Position or Usage.Normal or Usage.TextureCoordinates).toLong()
    // Bake static atlas coordinates into the vertices so ModelCache can share one material.
    // Animated layers keep unit UVs and move their TextureAttribute instead.
    private val floors = mutableMapOf<TileGfx, Model>()
    fun floor(tile: TileGfx) = floors.getOrPut(tile) {
        val builder = ModelBuilder()
        builder.begin()
        val quad = builder.part("tile", GL20.GL_TRIANGLES, attributes, Material())
        if (tile.frames.size == 1) quad.setUVRange(tile.frames.first())
        quad.rect(0f, 0f, 1f, 1f, 0f, 1f, 1f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
        builder.end()
    }

    val window = ModelBuilder().createRect(
        0f, 0f, 0f, .5f, 0f, 0f, .5f, .5f, 0f, 0f, .5f, 0f, 0f, 0f, 1f,
        Material(ColorAttribute.createDiffuse(1f, .86f, .45f, 1f)), attributes)
    var scene: MapScene? = null
        private set

    fun clearScene() {
        scene?.dispose()
        scene = null
    }

    fun sceneFor(map: MapData, content: WorldContent, graphics: GraphicsIndex): MapScene {
        scene?.let { if (it.map === map) return it }
        clearScene()
        return MapScene(this, map, content, graphics).also { scene = it }
    }

    override fun dispose() {
        clearScene()
        billboards.dispose()
        batch.dispose()
        window.dispose()
        floors.values.forEach { it.dispose() }
        model.dispose()
    }
}

/** Static geometry, including the visible strips across seams. No meshes are rebuilt to animate a tile. */
internal class MapScene(
    private val resources: SceneResources, val map: MapData, content: WorldContent, graphics: GraphicsIndex,
) : Disposable {
    val camera = WorldCamera()
    private val kit = resources.kit
    private val terrain = ModelCache(ModelCache.Sorter(), ModelCache.TightMeshPool())
    private val windows = ModelCache(ModelCache.Sorter(), ModelCache.TightMeshPool())
    private val ambient = ColorAttribute.createAmbientLight(Color.WHITE)
    private val environment = Environment().apply { set(ambient) }
    private val animations = mutableListOf<Pair<TileGfx, TextureAttribute>>()

    init {
        terrain.begin()
        windows.begin()
        // ModelCache snapshots transforms on add(). Reuse a single instance per tile layer or node.
        val layers = mutableMapOf<TileGfx, ModelInstance>()
        val pieces = mutableMapOf<String, ModelInstance>()
        val light = ModelInstance(resources.window)
        fun place(node: String, x: Int, z: Int, scaleY: Float = 1f) {
            val model = pieces.getOrPut(node) { ModelInstance(resources.model, node, true) }
            model.transform.setToTranslation(x.toFloat(), 0f, z.toFloat()).scale(1f, scaleY, 1f)
            terrain.add(model)
        }
        fun layer(tile: TileGfx, x: Int, z: Int, y: Float) {
            val quad = layers.getOrPut(tile) {
                val first = tile.frames.first()
                val diffuse = if (tile.frames.size == 1) TextureAttribute.createDiffuse(first.texture)
                    else TextureAttribute.createDiffuse(first).also { animations.add(tile to it) }
                ModelInstance(resources.floor(tile)).apply {
                    materials.first().set(diffuse, BlendingAttribute(false, 1f), FloatAttribute.createAlphaTest(.5f))
                }
            }
            quad.transform.setToTranslation(x.toFloat(), y, z.toFloat())
            terrain.add(quad)
        }
        fun flat(name: String, x: Int, z: Int, y: Float = 0f) {
            val tile = resources.assets.metatile(name)
            layer(tile.bottom, x, z, y)
            tile.top?.let { layer(it, x, z, y + .002f) }
        }
        fun append(m: MapData, area: Neighbour) {
            val info = graphics[m.id]
            if (!area.flat) for (b in info.buildings) {
                place(kit.buildings.getValue(b.prefab), area.ox + b.x, area.oy + b.y)
            }
            for (ty in area.ys) for (tx in area.xs) {
                val x = area.ox + tx
                val z = area.oy + ty
                val name = m.tileAt(tx, ty)
                if (area.flat) { flat(name, x, z); continue }
                val tile = kit.tiles.getValue(name)
                when (tile.kind) {
                    Kind.flat -> flat(name, x, z)
                    Kind.water -> flat(name, x, z, tile.height)
                    Kind.block -> place(requireNotNull(tile.model), x, z, tile.height)
                    Kind.prop, Kind.bridge, Kind.step -> {
                        tile.ground?.let { flat(it, x, z) }
                        place(requireNotNull(tile.model), x, z)
                    }
                    Kind.part -> {
                        val orphan = if (tile.owner == null) ty * m.width + tx in info.flatParts
                            else m.tileAt(tx + tile.dx, ty + tile.dy) != tile.owner
                        if (orphan) flat(name, x, z) else tile.ground?.let { flat(it, x, z) }
                        if (!orphan && (name == "wall_window" || name == "gym_window")) {
                            light.transform.setToTranslation(x + .25f, .5f, z + 1.07f)
                            windows.add(light)
                        }
                    }
                }
            }
        }
        append(map, Neighbour(0, 0, 0 until map.width, 0 until map.height, false))
        for (edge in map.connections) {
            val other = content.mapOrNull(edge.map) ?: continue
            append(other, Neighbour.strip(map, edge, other, graphics[other.id]))
        }
        terrain.end()
        windows.end()
    }

    fun height(x: Int, z: Int): Float = kit.tiles[map.tileAt(x, z)]?.height ?: 0f

    fun actorHeight(actor: Actor): Float {
        val start = height(actor.fromX, actor.fromY)
        return start + (height(actor.x, actor.y) - start) * actor.progress
    }

    fun draw(timeMs: Long, tint: Color, night: Boolean) {
        for ((tile, attr) in animations) attr.set(tile.frame(timeMs))
        ambient.color.set(tint)
        resources.batch.apply {
            begin(this@MapScene.camera.camera)
            render(terrain, environment)
            if (night) render(windows)
            end()
        }
    }

    override fun dispose() {
        terrain.dispose()
        windows.dispose()
    }
}
