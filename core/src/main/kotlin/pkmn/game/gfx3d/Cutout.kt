package pkmn.game.gfx3d

/** Cuts the object out of a 16x16 tile whose art has its background painted in. Pixels are RGBA8888. */
internal object Cutout {
    const val SIZE = 16
    private const val EDGE_SHARE = 4

    private fun luminance(c: Int) = (c ushr 24 and 255) * 3 + (c ushr 16 and 255) * 6 + (c ushr 8 and 255)

    private const val DARK = 700

    /**
     * The object's art with a dark edge: every solid pixel on the silhouette that is not dark already is darkened, so that an
     * object stays readable on a floor of its own colour.
     */
    fun outline(px: IntArray, solid: BooleanArray): IntArray = IntArray(px.size) { i ->
        val x = i % SIZE
        val y = i / SIZE
        fun open(dx: Int, dy: Int) = x + dx !in 0 until SIZE || y + dy !in 0 until SIZE || !solid[i + dy * SIZE + dx]
        val c = px[i]
        when {
            !solid[i] -> 0
            luminance(c) >= DARK && (open(-1, 0) || open(1, 0) || open(0, -1) || open(0, 1)) -> darken(c)
            else -> c
        }
    }

    private fun darken(c: Int): Int {
        fun part(shift: Int) = (c ushr shift and 255) * 2 / 5 shl shift
        return part(24) or part(16) or part(8) or (c and 255)
    }

    /**
     * Flood-fills from the border over background colours: those of [ground] (the floor the object stands on) and the colours
     * frequent along the border, except the darkest one, which is the outline. Returns true where the object is. A fill that
     * would leave almost nothing keeps the whole tile instead.
     */
    fun mask(px: IntArray, ground: IntArray?): BooleanArray {
        val border = (0 until SIZE).flatMap { listOf(px[it], px[(SIZE - 1) * SIZE + it], px[it * SIZE], px[it * SIZE + SIZE - 1]) }
        val outline = px.filter { it and 255 != 0 }.minByOrNull(::luminance)
        val background = border.groupingBy { it }.eachCount().filterValues { it >= EDGE_SHARE }.keys.toHashSet()
        ground?.forEach { background.add(it) }
        outline?.let { background.remove(it) }
        val solid = BooleanArray(SIZE * SIZE) { px[it] and 255 != 0 }
        val queue = ArrayDeque<Int>()
        fun reach(i: Int) {
            if (solid[i] && px[i] in background) { solid[i] = false; queue.add(i) }
        }
        for (i in 0 until SIZE) { reach(i); reach((SIZE - 1) * SIZE + i); reach(i * SIZE); reach(i * SIZE + SIZE - 1) }
        while (queue.isNotEmpty()) {
            val i = queue.removeLast()
            if (i % SIZE > 0) reach(i - 1)
            if (i % SIZE < SIZE - 1) reach(i + 1)
            if (i >= SIZE) reach(i - SIZE)
            if (i < SIZE * (SIZE - 1)) reach(i + SIZE)
        }
        return if (solid.count { it } < SIZE) BooleanArray(SIZE * SIZE) { px[it] and 255 != 0 } else solid
    }
}
