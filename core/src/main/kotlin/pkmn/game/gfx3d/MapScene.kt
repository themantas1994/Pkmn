package pkmn.game.gfx3d

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.VertexAttribute
import com.badlogic.gdx.graphics.VertexAttributes.Usage
import com.badlogic.gdx.graphics.g3d.*
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.math.collision.BoundingBox
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.Disposable
import pkmn.engine.campaign.WorldContent
import pkmn.engine.data.ContentJson
import pkmn.engine.world.MapData
import pkmn.game.gfx.Assets
import pkmn.game.gfx.TileGfx
import pkmn.game.gfx.managedTexture
import pkmn.game.overworld.Actor

/** The kit's textures in one atlas: every tile's art and, for objects, the art with its background cut away. */
private class KitAtlas(private val assets: Assets, kit: Kit) : ArtSource, Disposable {
    private val side = 512
    private val cell = Cutout.SIZE
    private val pixmap = Pixmap(side, side, Pixmap.Format.RGBA8888).apply { blending = Pixmap.Blending.None }
    private val retained = ArrayList<Pixmap>()
    private val slots = HashMap<String, Pair<Art, BooleanArray?>>()
    private var used = 0
    private val cuts = HashMap<List<Boolean>, HashMap<String, Art>>()
    val texture: Texture

    init {
        // Everything is packed up front, so the texture is uploaded once.
        val names = kit.tiles.keys.filter { assets.hasTile(it) }
        for (name in names) art(name)
        for (name in names) {
            val kind = kit.tiles.getValue(name)
            if (kind.kind == Kind.card || name.endsWith("_sign")) {
                for (ground in if (kind.ground != null) listOf(kind.ground) else kit.tiles.filterValues { it.kind == Kind.flat }.keys)
                    cutout(name, ground)
            }
        }
        for (hex in kit.colours.values) colour(hex)
        texture = managedTexture(pixmap, retained).also { it.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest) }
    }

    private fun put(px: IntArray): Art {
        val i = used++
        check(i < (side / cell) * (side / cell)) { "kit atlas is full" }
        val x = i % (side / cell) * cell
        val y = i / (side / cell) * cell
        for (p in px.indices) pixmap.drawPixel(x + p % cell, y + p / cell, px[p])
        return Art(x.toFloat() / side, y.toFloat() / side, cell.toFloat() / side)
    }

    override fun art(tile: String): Art = slots.getOrPut(tile) { put(assets.tilePixels(tile)) to null }.first

    override fun colour(hex: String): Art =
        slots.getOrPut("#$hex") { put(IntArray(cell * cell) { (hex.toLong(16) shl 8 or 255).toInt() }) to null }.first

    override fun cutout(tile: String, ground: String?): Pair<Art, BooleanArray> {
        val entry = slots.getOrPut("$tile/$ground") {
            val px = assets.tilePixels(tile)
            val solid = Cutout.mask(px, ground?.let { assets.tilePixels(it) })
            // most floors cut an object out the same way: share the slot
            val art = cuts.getOrPut(solid.asList()) { HashMap() }.getOrPut(tile) {
                // a lamp's edge is its flame: darkened, it looks unlit
                put(if (tile.startsWith("lamp")) IntArray(px.size) { if (solid[it]) px[it] else 0 } else Cutout.outline(px, solid))
            }
            art to solid
        }
        return entry.first to entry.second!!
    }

    override fun dispose() {
        texture.dispose()
        retained.forEach { it.dispose() }
        retained.clear()
    }
}

/** GL resources shared across map changes. */
internal class SceneResources(val assets: Assets) : Disposable {
    val kit = ContentJson.decodeFromString(Kit.serializer(), Gdx.files.internal("gfx/kit3d/kit.json").readString("UTF-8"))
    private val atlas = KitAtlas(assets, kit)
    val art: ArtSource get() = atlas
    // Shading is baked into the vertices. Only the time-of-day tint is dynamic.
    val shader = ShaderProgram("""
        attribute vec4 a_position;
        attribute float a_shade;
        attribute vec2 a_texCoord0;
        uniform mat4 u_camera;
        varying float shade;
        varying vec2 uv;
        void main() {
            shade = a_shade;
            uv = a_texCoord0;
            gl_Position = u_camera * a_position;
        }
    """, """
        #ifdef GL_ES
        precision mediump float;
        #endif
        uniform sampler2D u_texture;
        uniform vec3 u_tint;
        varying float shade;
        varying vec2 uv;
        void main() {
            vec4 texel = texture2D(u_texture, uv);
            if (texel.a < 0.5) discard;
            gl_FragColor = vec4(texel.rgb * u_tint * shade, 1.0);
        }
    """).also { check(it.isCompiled) { it.log } }
    val atlasTexture: Texture get() = atlas.texture
    val batch = ModelBatch()
    val billboards = Billboards(assets)
    private val attributes = (Usage.Position or Usage.Normal or Usage.TextureCoordinates).toLong()
    // Animated layers keep unit UVs and move their TextureAttribute.
    private val floors = mutableMapOf<TileGfx, Model>()
    fun floor(tile: TileGfx) = floors.getOrPut(tile) {
        val builder = ModelBuilder()
        builder.begin()
        builder.part("tile", GL20.GL_TRIANGLES, attributes, Material())
            .rect(0f, 0f, 1f, 1f, 0f, 1f, 1f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
        builder.end()
    }

    val window = ModelBuilder().createRect(
        0f, 0f, 0f, .5f, 0f, 0f, .5f, .4f, 0f, 0f, .4f, 0f, 0f, 0f, 1f,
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
        shader.dispose()
        window.dispose()
        floors.values.forEach { it.dispose() }
        atlas.dispose()
    }
}

/** Static geometry, including the visible strips across seams. No meshes are rebuilt to animate a tile. */
internal class MapScene(
    private val resources: SceneResources, val map: MapData, content: WorldContent, graphics: GraphicsIndex,
) : Disposable {
    val camera = WorldCamera()
    private val info = graphics[map.id]
    private val kit = resources.kit
    private class Chunk(val mesh: Mesh, val bounds: BoundingBox)
    private val chunks = mutableListOf<Chunk>()
    private val moving = ModelCache(ModelCache.Sorter(), ModelCache.TightMeshPool())
    private val windows = ModelCache(ModelCache.Sorter(), ModelCache.TightMeshPool())
    private val ambient = ColorAttribute.createAmbientLight(Color.WHITE)
    private val environment = Environment().apply { set(ambient) }
    private val animations = mutableListOf<Pair<TileGfx, TextureAttribute>>()

    init {
        val mesher = MapMesher(kit, resources.art)
        val assets = resources.assets
        fun animated(name: String) = assets.metatile(name).bottom.frames.size > 1
        val tiles = mutableListOf<MapMesher.Animated>()
        tiles += mesher.map(map, graphics[map.id], 0, 0, 0 until map.width, 0 until map.height, ::animated)
        val covered = mutableListOf(IntRange(0, map.width - 1) to IntRange(0, map.height - 1))
        for (edge in map.connections) {
            val other = content.mapOrNull(edge.map) ?: continue
            val strip = Neighbour.strip(map, edge, other, graphics[other.id])
            tiles += mesher.map(other, graphics[other.id], strip.ox, strip.oy, strip.xs, strip.ys, ::animated)
            covered.add((strip.ox + strip.xs.first..strip.ox + strip.xs.last) to (strip.oy + strip.ys.first..strip.oy + strip.ys.last))
        }
        if (!map.indoor && map.environment != "cave") {
            for (z in -APRON_NORTH until map.height + APRON) for (x in -APRON until map.width + APRON) {
                if (covered.none { x in it.first && z in it.second }) mesher.border(x, z)
            }
        }
        val attributes = arrayOf(VertexAttribute.Position(), VertexAttribute.Normal(),
            VertexAttribute(Usage.Generic, 1, "a_shade"), VertexAttribute.TexCoords(0))
        for (parts in mesher.mesh.chunks.values) for (part in parts) {
            val vertices = part.size / TileMesh.STRIDE
            if (vertices == 0) continue
            val mesh = Mesh(true, vertices, vertices / 4 * 6, *attributes)
            mesh.setVertices(part.values, 0, part.size)
            val indices = ShortArray(vertices / 4 * 6)
            for (q in 0 until vertices / 4) {
                val v = q * 4
                intArrayOf(v, v + 1, v + 2, v + 2, v + 3, v).forEachIndexed { i, index -> indices[q * 6 + i] = index.toShort() }
            }
            mesh.setIndices(indices)
            chunks.add(Chunk(mesh, mesh.calculateBoundingBox()))
        }
        moving.begin()
        // ModelCache snapshots transforms on add(). Reuse a single instance per tile.
        val layers = mutableMapOf<TileGfx, ModelInstance>()
        for (t in tiles) {
            val tile = assets.metatile(t.tile).bottom
            val quad = layers.getOrPut(tile) {
                val diffuse = TextureAttribute.createDiffuse(tile.frames.first())
                animations.add(tile to diffuse)
                ModelInstance(resources.floor(tile)).apply {
                    materials.first().set(diffuse, BlendingAttribute(false, 1f), FloatAttribute.createAlphaTest(.5f))
                }
            }
            quad.transform.setToTranslation(t.x.toFloat(), t.y, t.z.toFloat())
            moving.add(quad)
        }
        moving.end()
        windows.begin()
        val light = ModelInstance(resources.window)
        for (w in mesher.windows) {
            light.transform.setToTranslation(w[0], w[1], w[2])
            windows.add(light)
        }
        windows.end()
    }

    private fun piece(x: Int, z: Int) = map.tileAt(x, z).let { kit.tiles[it] ?: kit.tiles[it.substringBefore('@')] }

    /** How high a walker stands on the tile: only ledges, decks and water are off the ground, and what lies on a table. */
    fun height(x: Int, z: Int): Float {
        val p = if (map.inBounds(x, z)) piece(x, z) else null
        val own = if (p != null && p.kind in raised) p.height else 0f
        return own + info.lift(map, x, z)
    }

    /** Eases the camera toward the angle of the zone the player is in; REDUCE MOTION keeps the default angle. */
    fun aim(x: Int, y: Int, reduceMotion: Boolean, dt: Float) {
        val zone = if (reduceMotion) null else info.cameras.firstOrNull { it.contains(x, y) }
        camera.aim(zone?.let { CameraProfile(it.pitch, it.fov, yaw = it.yaw) } ?: camera.profile, dt)
    }

    fun actorHeight(actor: Actor): Float {
        val start = height(actor.fromX, actor.fromY)
        return start + (height(actor.x, actor.y) - start) * actor.progress
    }

    private val visible = Vector3()

    fun draw(timeMs: Long, tint: Color, night: Boolean) {
        for ((tile, attr) in animations) attr.set(tile.frame(timeMs))
        val gl = Gdx.gl
        gl.glEnable(GL20.GL_DEPTH_TEST)
        gl.glDepthMask(true)
        gl.glDepthFunc(GL20.GL_LEQUAL)
        gl.glDisable(GL20.GL_BLEND)
        gl.glDisable(GL20.GL_CULL_FACE)
        val shader = resources.shader
        shader.bind()
        shader.setUniformMatrix("u_camera", camera.camera.combined)
        shader.setUniformi("u_texture", 0)
        shader.setUniformf("u_tint", tint.r, tint.g, tint.b)
        resources.atlasTexture.bind(0)
        for (c in chunks) {
            if (camera.camera.frustum.boundsInFrustum(c.bounds)) c.mesh.render(shader, GL20.GL_TRIANGLES)
        }
        ambient.color.set(tint)
        resources.batch.apply {
            begin(this@MapScene.camera.camera)
            render(moving, environment)
            if (night) render(windows)
            end()
        }
    }

    override fun dispose() {
        chunks.forEach { it.mesh.dispose() }
        moving.dispose()
        windows.dispose()
    }

    private companion object {
        val raised = setOf(Kind.step, Kind.bridge, Kind.water, Kind.table)
        const val APRON = 11
        /** The camera looks north, so it sees further that way. */
        const val APRON_NORTH = 14
    }
}
