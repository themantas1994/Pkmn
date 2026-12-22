package pkmn.game.battle

import com.badlogic.gdx.math.Matrix4
import pkmn.game.anim.AnimationPlayer
import pkmn.game.anim.Clip
import pkmn.game.anim.Ease
import pkmn.game.gfx.Renderer

/**
 * The battle scene's camera (DS spec, "Battle"): zoom 1.0-1.3 around a focus point, in the scene's own 256x160 space (y down).
 * It moves only the scene; the HUD, message box and menus are drawn outside [draw]. At rest it is exactly the identity.
 */
class BattleCamera {
    var zoom = 1f
        private set
    private var focusX = CX
    private var focusY = CY
    /** The clip that moves the camera now; a newer clip takes over from wherever the camera is. */
    private var owner: Any? = null

    /** Focus after clamping: the view never leaves the backdrop, whatever the clip asks for. */
    val x: Float get() = clamp(focusX, W)
    val y: Float get() = clamp(focusY, H)
    private fun clamp(f: Float, size: Float): Float { val half = size / (2 * zoom); return f.coerceIn(half, size - half) }

    private fun reset() { zoom = 1f; focusX = CX; focusY = CY; owner = null }

    /**
     * Moves to [toZoom] at ([toX], [toY]) over the first [inPart] of the clip, holds, and returns over the last [outPart].
     * Runs beside the timeline, so it never delays the battle. Does nothing when battle animations are off or motion is reduced.
     */
    fun play(anim: AnimationPlayer, name: String, duration: Float, toZoom: Float, toX: Float, toY: Float, inPart: Float = 0.3f, outPart: Float = 0.35f) {
        if (!anim.cosmetic) { reset(); return }
        val me = Any()
        val target = toZoom.coerceIn(1f, MAX_ZOOM)
        var z0 = 1f; var x0 = CX; var y0 = CY
        fun at(t: Float) {
            if (owner !== me) return
            if (t < inPart) set(z0, x0, y0, target, toX, toY, Ease.inOutQuad(t / inPart))
            else set(target, toX, toY, 1f, CX, CY, Ease.inOutQuad(((t - (1f - outPart)) / outPart).coerceIn(0f, 1f)))
        }
        anim.spawn(Clip(name, duration, onStart = { owner = me; z0 = zoom; x0 = x; y0 = y; at(0f) }, onUpdate = ::at, onEnd = { if (owner === me) reset() }))
    }

    private fun set(z0: Float, x0: Float, y0: Float, z1: Float, x1: Float, y1: Float, k: Float) {
        zoom = z0 + (z1 - z0) * k; focusX = x0 + (x1 - x0) * k; focusY = y0 + (y1 - y0) * k
    }

    /** Where a scene point appears on screen. */
    fun toScreen(sx: Float, sy: Float): Pair<Float, Float> = (sx - x) * zoom + CX to (sy - y) * zoom + CY

    /**
     * Screen rectangle (left, top, width, height) for the backdrop above [horizon]. The distance moves and grows less than the
     * ground but keeps its foot on the horizon line, and always reaches the other three screen edges.
     */
    fun distance(horizon: Float): FloatArray {
        val foot = (horizon - y) * zoom + CY
        val z = maxOf(1f + (zoom - 1f) * FAR, foot / horizon)
        val half = W / (2 * z)
        val farX = (CX + (x - CX) * FAR).coerceIn(half, W - half)
        return floatArrayOf(CX - farX * z, foot - horizon * z, W * z, horizon * z)
    }

    private val saved = Matrix4()
    private val view = Matrix4()

    /** Draws [scene] through the camera. The caller covers everything below the scene afterwards. */
    fun draw(r: Renderer, scene: () -> Unit) {
        if (zoom == 1f) { scene(); return }
        saved.set(r.batch.transformMatrix)
        val top = Renderer.H.toFloat()
        view.set(saved).translate(CX, top - CY, 0f).scale(zoom, zoom, 1f).translate(-x, y - top, 0f)
        r.batch.transformMatrix = view
        scene()
        r.batch.transformMatrix = saved
    }

    companion object {
        const val W = 256f
        const val H = 160f
        const val CX = W / 2
        const val CY = H / 2
        const val MAX_ZOOM = 1.3f
        /** How much of the camera's motion reaches the distance (parallax). */
        private const val FAR = 0.4f
    }
}
