package pkmn.game.gfx3d

import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.math.Vector3
import pkmn.game.gfx.Renderer
import kotlin.math.*

internal data class CameraProfile(
    val pitch: Float = 55f, val fov: Float = 20f,
    val distance: Float = Renderer.H / (32f * tan(Math.toRadians(fov / 2.0)).toFloat()),
    val yaw: Float = 0f,
)

/** One world unit per map tile. Screen coordinates returned to the HUD have their origin at the top left. */
internal class WorldCamera(val profile: CameraProfile = CameraProfile()) {
    private val width = Renderer.W.toFloat()
    private val height = Renderer.H.toFloat()
    val camera = PerspectiveCamera(profile.fov, width, height).apply {
        near = 1f
    }
    val facing = Vector3()
    private var pitch = profile.pitch
    private var yaw = profile.yaw
    private var distance = profile.distance
    private val focus = Vector3()
    private val target = Vector3()
    private val projected = Vector3()
    private var initialized = false

    init { orient() }

    private fun orient() {
        camera.direction.set(0f, 0f, -1f).rotate(Vector3.X, -pitch).rotate(Vector3.Y, yaw)
        camera.up.set(Vector3.Y)
        camera.normalizeUp()
        camera.far = distance + 48f
        facing.set(camera.direction).scl(-1f)
    }

    /** Moves the angle a step toward [to]; the distance keeps a tile at 16 pixels whatever the field of view. */
    fun aim(to: CameraProfile, dt: Float) {
        if (pitch == to.pitch && yaw == to.yaw && camera.fieldOfView == to.fov) return
        val k = if (initialized) 1f - exp(-3f * dt) else 1f
        fun ease(from: Float, target: Float) = if (abs(target - from) < .05f) target else from + (target - from) * k
        pitch = ease(pitch, to.pitch)
        yaw = ease(yaw, to.yaw)
        camera.fieldOfView = ease(camera.fieldOfView, to.fov)
        distance = height / (32f * tan(Math.toRadians(camera.fieldOfView / 2.0)).toFloat())
        orient()
    }

    fun follow(x: Float, y: Float, z: Float, dt: Float, shake: Int) {
        target.set(x, y, z)
        if (!initialized || focus.dst2(target) > 9f) focus.set(target)
        else focus.lerp(target, 1f - exp(-10f * dt))
        initialized = true
        // Ease the eye in the view plane. Preserve exactly 16 pixels per unit at the player's depth.
        val lag = projected.set(target).sub(focus).dot(facing)
        camera.position.set(focus).mulAdd(facing, distance + lag)
        camera.update(false)
        // Shift the frustum by the remaining fractional error, keeping the anchor on the centre pixel.
        projected.set(target).prj(camera.combined)
        val p = camera.projection.`val`
        p[Matrix4.M02] += projected.x + 2f * shake / width
        p[Matrix4.M12] += projected.y
        camera.combined.set(camera.projection).mul(camera.view)
        camera.invProjectionView.set(camera.combined).inv()
        camera.frustum.update(camera.invProjectionView) // the chunks of the map are culled against it
    }

    /** Reused until the next projection. */
    fun project(x: Float, y: Float, z: Float): Vector3 {
        projected.set(x, y, z).prj(camera.combined)
        return projected.set((1 + projected.x) * width / 2, (1 - projected.y) * height / 2, projected.z)
    }
}
