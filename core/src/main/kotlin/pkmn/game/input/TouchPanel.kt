package pkmn.game.input

/**
 * One button of the touch panel under the game view on upright phones (DS spec, "Touch panel"), in panel pixels (y down).
 * A tap moves the screen's own cursor to [select] (if set) and presses [press], exactly like the keyboard would.
 */
class PanelButton(
    val label: String, val x: Int, val y: Int, val w: Int, val h: Int,
    val press: Button = Button.A, val select: Int? = null,
    /** Type of the move on this button: gives its colour and icon. */
    val type: String? = null,
    val detail: String? = null,
    val enabled: Boolean = true,
) {
    fun contains(px: Float, py: Float) = px >= x && px < x + w && py >= y && py < y + h
}

/** What the panel shows now. [cursor] is the selected [PanelButton.select]; [elsewhere] is pressed by a tap outside every button. */
class PanelView(val buttons: List<PanelButton>, val cursor: Int? = null, val hint: String? = null, val elsewhere: Button? = null) {
    fun hit(px: Float, py: Float): PanelButton? = buttons.firstOrNull { it.contains(px, py) }

    companion object {
        const val W = 256
        const val H = 192
    }
}

/** A screen that can be driven from the touch panel while it is on top. Every other screen keeps the D-pad and buttons. */
interface PanelHost {
    /** The panel's current content, or null to show the D-pad and buttons instead. */
    fun touchPanel(): PanelView?
    /** Moves the screen's cursor to a tapped button's [PanelButton.select]. */
    fun panelSelect(index: Int)
}
