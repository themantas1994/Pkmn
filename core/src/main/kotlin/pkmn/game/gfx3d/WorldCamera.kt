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
        far = profile.distance + 48f
        direction.set(0f, 0f, -1f).rotate(Vector3.X, -profile.pitch).rotate(Vector3.Y, profile.yaw)
        normalizeUp()
    }
    val facing = camera.direction.cpy().scl(-1f)
    private val focus = Vector3()
    private val target = Vector3()
    private val projected = Vector3()
    private var initialized = false

    fun follow(x: Float, y: Float, z: Float, dt: Float, shake: Int) {
        target.set(x, y, z)
        if (!initialized || focus.dst2(target) > 9f) focus.set(target)
        else focus.lerp(target, 1f - exp(-10f * dt))
        initialized = true
        // Ease the eye in the view plane. Preserve exactly 16 pixels per unit at the player's depth.
        val lag = projected.set(target).sub(focus).dot(facing)
        camera.position.set(focus).mulAdd(facing, profile.distance + lag)
        camera.update(false)
        // Shift the frustum by the remaining fractional error, keeping the anchor on the centre pixel.
        projected.set(target).prj(camera.combined)
        val p = camera.projection.`val`
        p[Matrix4.M02] += projected.x + 2f * shake / width
        p[Matrix4.M12] += projected.y
        camera.combined.set(camera.projection).mul(camera.view)
    }

    /** Reused until the next projection. */
    fun project(x: Float, y: Float, z: Float): Vector3 {
        projected.set(x, y, z).prj(camera.combined)
        return projected.set((1 + projected.x) * width / 2, (1 - projected.y) * height / 2, projected.z)
    }
}
