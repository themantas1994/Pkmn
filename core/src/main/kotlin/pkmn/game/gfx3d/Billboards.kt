package pkmn.game.gfx3d

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.graphics.g3d.decals.Decal
import com.badlogic.gdx.graphics.g3d.decals.DecalBatch
import com.badlogic.gdx.graphics.g3d.decals.GroupStrategy
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.utils.Array
import com.badlogic.gdx.utils.Disposable
import pkmn.engine.world.Facing
import pkmn.engine.world.ObstacleDef
import pkmn.engine.world.OverworldRules
import pkmn.engine.world.TileBehavior
import pkmn.game.gfx.Assets
import pkmn.game.overworld.Actor
import kotlin.math.sin

internal val Actor.groundZ get() = fromY + (y - fromY) * progress + .5f
internal val Actor.centreX get() = pixelX() / 16f + .5f
internal val Actor.lift get() = groundZ - .5f - pixelY() / 16f

/** Draw ordered, alpha-tested decals against the terrain depth only. This keeps another sprite or a
 * grass tuft from triggering the hidden-character pass. */
internal class Billboards(private val assets: Assets) : GroupStrategy, Disposable {
    private val shader = ShaderProgram("""
        attribute vec4 a_position;
        attribute vec4 a_color;
        attribute vec2 a_texCoord0;
        uniform mat4 u_camera;
        varying vec4 tint;
        varying vec2 uv;
        void main() {
            gl_Position = u_camera * a_position;
            tint = a_color;
            tint.a *= 255.0 / 254.0;
            uv = a_texCoord0;
        }
    """, """
        #ifdef GL_ES
        precision mediump float;
        #endif
        uniform sampler2D u_texture;
        uniform float u_hidden;
        varying vec4 tint;
        varying vec2 uv;
        void main() {
            vec4 texel = texture2D(u_texture, uv);
            if (texel.a < 0.5) discard;
            gl_FragColor = mix(texel * tint, vec4(0.055, 0.045, 0.105, 0.76), u_hidden);
        }
    """).also { check(it.isCompiled) { it.log } }
    private val batch = DecalBatch(this)
    private val pool = mutableListOf<Decal>()
    private var used = 0
    private val characters = mutableListOf<Decal>()
    private val shadow = requireNotNull(assets.region("gfx/kit3d/shadow.png"))
    private val feet = TextureRegion(assets.tile("tall_grass").frames.first(), 0, 10, 16, 6)
    private val shade = Color(1f, 1f, 1f, .32f)
    private val tint = Color()
    private lateinit var camera: WorldCamera
    private var hidden = false

    override fun decideGroup(decal: Decal) = 0
    override fun getGroupShader(group: Int) = shader
    override fun beforeGroup(group: Int, contents: Array<Decal>) {}
    override fun afterGroup(group: Int) {}
    override fun beforeGroups() {
        shader.bind()
        shader.setUniformMatrix("u_camera", camera.camera.combined)
        shader.setUniformi("u_texture", 0)
        shader.setUniformf("u_hidden", if (hidden) 1f else 0f)
        Gdx.gl.glDepthFunc(if (hidden) GL20.GL_GREATER else GL20.GL_LEQUAL)
    }
    override fun afterGroups() {}

    private fun sprite(region: TextureRegion, x: Float, z: Float, y: Float, width: Float, height: Float,
                       color: Color = tint, offset: Float = 0f): Decal {
        if (used == pool.size) pool.add(Decal.newDecal(region, true))
        val decal = pool[used++]
        decal.setTextureRegion(region)
        decal.setDimensions(width, height)
        decal.setColor(color)
        decal.setRotation(camera.facing, camera.camera.up)
        val up = camera.camera.up
        val h = height / 2 + offset
        decal.setPosition(x + up.x * h, y + up.y * h, z + up.z * h)
        batch.add(decal)
        return decal
    }

    fun draw(scene: MapScene, rules: OverworldRules, actors: List<Actor>, player: Actor, light: Color,
             time: Long, reduced: Boolean, appearing: Map<String, Float>, clearing: Pair<ObstacleDef, FloatArray>?) {
        camera = scene.camera
        used = 0
        characters.clear()
        tint.set(light).lerp(Color.WHITE, .35f)
        val map = scene.map
        fun item(kind: String, x: Int, y: Int, scale: Float = 1f) {
            sprite(assets.character(kind)[0][0], x + .5f, y + .5f, scene.height(x, y), scale, scale)
        }
        for (i in map.items) if (!i.hidden && rules.itemVisible(map, i)) item("itemball", i.x, i.y)
        for (o in map.obstacles) item(o.kind, o.x, o.y)
        clearing?.let { (o, a) -> if ((a[0] * 8).toInt() % 2 == 0) item(o.kind, o.x, o.y, 1 - a[0]) }
        for (actor in actors) {
            val x = actor.centreX
            val z = actor.groundZ
            val y = scene.actorHeight(actor)
            sprite(shadow, x, z, y + .003f, .875f, .375f, shade, -.1875f).setRotationX(-90f)
            if (actor.sprite.startsWith("@mon:")) {
                val icon = assets.icon(actor.sprite.removePrefix("@mon:"), if (reduced) 0 else (time / 400).toInt())
                val size = 1.5f * (appearing[actor.id] ?: 1f)
                val bob = if (reduced) 0f else sin(time / 300.0).toFloat() * .094f
                characters.add(sprite(icon, x, z, y, size, size, offset = .125f - bob))
                continue
            }
            val run = actor === player && actor.moving && actor.tilesPerSecond > 6f &&
                (actor.sprite == "player_m" || actor.sprite == "player_f")
            val frames = assets.character(if (run) actor.sprite + "_run" else actor.sprite)
            val row = when (actor.facing) { Facing.DOWN -> 0; Facing.UP -> 1; Facing.LEFT -> 2; Facing.RIGHT -> 3 }
            val frame = frames[row][actor.frame()]
            characters.add(sprite(frame, x, z, y, frame.regionWidth / 16f, frame.regionHeight / 16f, offset = actor.lift))
            if (!actor.moving && rules.behavior(map, actor.x, actor.y) == TileBehavior.TALL_GRASS)
                sprite(feet, x, z, y, 1f, .375f)
        }

        val gl = Gdx.gl
        gl.glEnable(GL20.GL_DEPTH_TEST)
        gl.glDepthMask(false)
        gl.glEnable(GL20.GL_BLEND)
        hidden = false
        batch.flush()
        hidden = true
        for (character in characters) batch.add(character)
        batch.flush()
    }

    override fun dispose() {
        batch.dispose()
        shader.dispose()
    }
}
