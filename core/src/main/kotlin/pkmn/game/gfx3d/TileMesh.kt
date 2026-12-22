package pkmn.game.gfx3d

import kotlin.math.floor
import pkmn.engine.world.MapData

/** A square of the kit atlas in UV units. */
internal class Art(val u: Float, val v: Float, val size: Float)

/** Where the pieces get their textures: a tile's full art, or the object cut out of it (with its solid pixels). */
internal interface ArtSource {
    fun art(tile: String): Art
    fun cutout(tile: String, ground: String?): Pair<Art, BooleanArray>
}

/**
 * Static map geometry as flat vertex arrays, one per square chunk of the map so that chunks can be culled. A vertex is
 * position, normal, shade and UV ([STRIDE] floats); four vertices make a quad. Pure data: no GL.
 */
internal class TileMesh {
    val chunks = LinkedHashMap<Long, MutableList<FloatList>>()
    /** Added to the height of everything drawn next: the height layer of the tile being built. */
    var lift = 0f

    class FloatList {
        var values = FloatArray(1024)
            private set
        var size = 0
            private set
        fun add(vararg f: Float) {
            if (size + f.size > values.size) values = values.copyOf(maxOf(values.size * 2, size + f.size))
            f.copyInto(values, size)
            size += f.size
        }
    }

    private fun chunk(x: Float, z: Float): FloatList {
        val key = floor(x / CHUNK).toLong() * 100_000 + floor(z / CHUNK).toLong()
        val parts = chunks.getOrPut(key) { mutableListOf(FloatList()) }
        // indices are 16 bit
        if (parts.last().size + 4 * STRIDE > MAX_VERTICES * STRIDE) parts.add(FloatList())
        return parts.last()
    }

    /** Corners in order: top-left, bottom-left, bottom-right, top-right of the texture area [u0,v0]-[u1,v1] of [art]. */
    fun quad(art: Art, shade: Float, p: FloatArray, u0: Float = 0f, v0: Float = 0f, u1: Float = 1f, v1: Float = 1f) {
        val out = chunk(p[0], p[2])
        val inset = art.size / 2048f // keeps a sample from landing in the next atlas slot
        fun u(t: Float) = art.u + inset + t * (art.size - 2 * inset)
        fun v(t: Float) = art.v + inset + t * (art.size - 2 * inset)
        val uv = floatArrayOf(u(u0), v(v0), u(u0), v(v1), u(u1), v(v1), u(u1), v(v0))
        for (i in 0 until 4) out.add(p[i * 3], p[i * 3 + 1] + lift, p[i * 3 + 2], 0f, 1f, 0f, shade, uv[i * 2], uv[i * 2 + 1])
    }

    fun ground(art: Art, x: Float, z: Float, y: Float, w: Float = 1f, d: Float = 1f, shade: Float = TOP) =
        quad(art, shade, floatArrayOf(x, y, z, x, y, z + d, x + w, y, z + d, x + w, y, z))

    /** A vertical quad facing south (or north) from (x0,z) to (x1,z). */
    fun wallX(art: Art, shade: Float, x0: Float, x1: Float, z: Float, y0: Float, y1: Float, u0: Float = 0f, v0: Float = 0f, u1: Float = 1f, v1: Float = 1f) =
        quad(art, shade, floatArrayOf(x0, y1, z, x0, y0, z, x1, y0, z, x1, y1, z), u0, v0, u1, v1)

    /** A vertical quad facing east (or west) from (x,z0) to (x,z1). */
    fun wallZ(art: Art, shade: Float, x: Float, z0: Float, z1: Float, y0: Float, y1: Float, u0: Float = 0f, v0: Float = 0f, u1: Float = 1f, v1: Float = 1f) =
        quad(art, shade, floatArrayOf(x, y1, z1, x, y0, z1, x, y0, z0, x, y1, z0), u0, v0, u1, v1)

    /** The sides and top of a box; [hidden] skips the sides (south, north, east, west) that a neighbour covers. */
    fun box(top: Art, side: Art, x: Float, z: Float, w: Float, d: Float, h: Float, hidden: BooleanArray = BooleanArray(4)) {
        ground(top, x, z, h, w, d)
        if (!hidden[0]) wallX(side, SOUTH, x, x + w, z + d, 0f, h)
        if (!hidden[1]) wallX(side, NORTH, x + w, x, z, 0f, h)
        if (!hidden[2]) wallZ(side, SIDE, x + w, z, z + d, 0f, h)
        if (!hidden[3]) wallZ(side, SIDE, x, z, z + d, 0f, h)
    }

    /**
     * The object of a cut-out tile as a solid [width] x [height] slab of [depth], centred on (cx, cz): its art on the front
     * and back and, with [sides], a strip along every edge of its silhouette in the colour of the edge pixel.
     */
    fun extrude(art: Art, solid: BooleanArray, cx: Float, cz: Float, width: Float, height: Float, depth: Float, sides: Boolean = true) {
        val n = Cutout.SIZE
        val x0 = cx - width / 2
        val front = cz + depth / 2
        val back = cz - depth / 2
        // the lowest solid row stands on the ground
        val base = (n - 1 downTo 0).firstOrNull { y -> (0 until n).any { solid[y * n + it] } } ?: return
        fun x(px: Int) = x0 + width * px / n
        fun y(py: Int) = height * (base + 1 - py) / n
        val lift = y(n)
        wallX(art, TOP, x0, x0 + width, front, lift, lift + height)
        if (!sides) return
        wallX(art, NORTH, x0 + width, x0, back, lift, lift + height)
        fun at(px: Int, py: Int) = px in 0 until n && py in 0 until n && solid[py * n + px]
        fun t(i: Int) = (i + .5f) / n
        fun inward(px: Int, py: Int, dx: Int, dy: Int) = if (at(px + dx, py + dy)) (px + dx) to (py + dy) else px to py
        // horizontal edges (the top of the silhouette), merged along the row
        for (py in 0 until n) {
            var start = -1
            for (px in 0..n) {
                val edge = px < n && at(px, py) && !at(px, py - 1)
                if (edge && start < 0) start = px
                if (!edge && start >= 0) {
                    val row = t(inward(start, py, 0, 1).second)
                    quad(art, TOP * .92f, floatArrayOf(x(start), y(py), back, x(start), y(py), front, x(px), y(py), front, x(px), y(py), back),
                        start / n.toFloat(), row, px / n.toFloat(), row)
                    start = -1
                }
            }
        }
        // vertical edges (left and right flanks), merged down the column
        for (dir in intArrayOf(-1, 1)) for (px in 0 until n) {
            var start = -1
            for (py in 0..n) {
                val edge = py < n && at(px, py) && !at(px + dir, py)
                if (edge && start < 0) start = py
                if (!edge && start >= 0) {
                    val column = t(inward(px, start, -dir, 0).first)
                    wallZ(art, SIDE, x(if (dir < 0) px else px + 1), back, front, y(py), y(start), column, start / n.toFloat(), column, py / n.toFloat())
                    start = -1
                }
            }
        }
    }

    companion object {
        const val STRIDE = 9
        const val CHUNK = 12
        const val MAX_VERTICES = 32_000
        // light is baked from the upper left
        const val TOP = 1f
        const val SOUTH = .86f
        const val SIDE = .72f
        const val NORTH = .6f
    }
}

/** Turns map tiles and building placements into geometry. */
internal class MapMesher(private val kit: Kit, private val art: ArtSource, val mesh: TileMesh = TileMesh()) {
    /** Windows that glow at night: x, y of the sill, z of the facade. */
    val windows = mutableListOf<FloatArray>()

    /** A flat tile that animates and is therefore drawn by the caller. */
    class Animated(val tile: String, val x: Int, val z: Int, val y: Float)

    private fun piece(name: String) = kit.tiles[name] ?: kit.tiles[name.substringBefore('@')]

    /** What a part that belongs to nothing stands for. */
    private fun orphan(name: String) = when {
        name.endsWith("_sign") -> Piece(Kind.card, 1f, .15f)
        name == "door" || name.endsWith("_door") -> Piece(Kind.gate, 1.5f)
        name == "tree_top" -> Piece(Kind.flat)
        else -> Piece(Kind.block, 1f)
    }

    /** The floor under an object that does not name one: the commonest flat neighbour, else the map's commonest floor. */
    private fun floorUnder(map: MapData, x: Int, y: Int, fallback: String): String {
        val near = listOf(0 to 1, 1 to 0, -1 to 0, 0 to -1).mapNotNull { (dx, dy) ->
            if (!map.inBounds(x + dx, y + dy)) null else map.tileAt(x + dx, y + dy).takeIf { piece(it)?.kind == Kind.flat && it != "void" }
        }
        return near.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: fallback
    }

    fun commonFloor(map: MapData): String = map.ground.groupingBy { map.tilePalette[it] }.eachCount()
        .filterKeys { piece(it)?.kind == Kind.flat && it != "void" }.maxByOrNull { it.value }?.key ?: "grass"

    /** Adds the tiles [xs] x [ys] of [map], shifted by (ox, oz). [animated] says which tiles change over time. */
    fun map(map: MapData, info: MapGraphics, ox: Int, oz: Int, xs: IntRange, ys: IntRange, animated: (String) -> Boolean): List<Animated> {
        val moving = mutableListOf<Animated>()
        val floor = commonFloor(map)
        val claimed = HashSet<Int>()
        for (b in info.buildings) {
            val (w, d) = kit.footprint(b.prefab)
            if (b.x > xs.last || b.x + w <= xs.first || b.y > ys.last || b.y + d <= ys.first) continue
            for (y in 0 until d) for (x in 0 until w) claimed.add((b.y + y) * map.width + b.x + x)
            mesh.lift = info.lift(map, b.x, b.y + d - 1)
            building(map, b, w, d, ox, oz, floor)
        }
        for (ty in ys) for (tx in xs) {
            mesh.lift = info.lift(map, tx, ty)
            // a raised tile needs a face down to each lower neighbour
            if (mesh.lift > 0f) for ((dx, dy) in listOf(0 to 1, 0 to -1, 1 to 0, -1 to 0)) {
                val drop = mesh.lift - info.lift(map, tx + dx, ty + dy)
                if (drop <= 0f) continue
                val cliff = art.art("mountain_wall")
                val x = (ox + tx).toFloat()
                val z = (oz + ty).toFloat()
                if (dy != 0) mesh.wallX(cliff, TileMesh.SOUTH, x, x + 1, z + maxOf(dy, 0), -drop, 0f)
                else mesh.wallZ(cliff, TileMesh.SIDE, x + maxOf(dx, 0), z, z + 1, -drop, 0f)
            }
            if (ty * map.width + tx in claimed) continue
            val name = map.tileAt(tx, ty)
            var p = piece(name) ?: Piece(Kind.flat)
            if (p.kind == Kind.part) {
                val owned = p.owner != null && map.inBounds(tx + p.dx, ty + p.dy) && map.tileAt(tx + p.dx, ty + p.dy) == p.owner
                p = if (owned) Piece(Kind.flat) else orphan(name)
            }
            val x = (ox + tx).toFloat()
            val z = (oz + ty).toFloat()
            fun floorArt() = art.art(floorUnder(map, tx, ty, p.ground ?: floor))
            fun flat(tile: String, y: Float) {
                if (animated(tile)) moving.add(Animated(tile, ox + tx, oz + ty, y + mesh.lift)) else mesh.ground(art.art(tile), x, z, y)
            }
            fun neighbour(dx: Int, dy: Int): Piece? = if (map.inBounds(tx + dx, ty + dy)) piece(map.tileAt(tx + dx, ty + dy)) else null
            val around = arrayOf(0 to 1, 0 to -1, 1 to 0, -1 to 0) // south, north, east, west
            when (p.kind) {
                Kind.flat, Kind.part -> flat(name, 0f)
                Kind.water -> {
                    flat(name, p.height)
                    val bank = art.art(name)
                    for ((i, side) in around.withIndex()) {
                        val other = neighbour(side.first, side.second) ?: continue
                        if (other.kind == Kind.water || other.kind == Kind.bridge) continue
                        when (i) {
                            0 -> mesh.wallX(bank, .45f, x, x + 1, z + 1, p.height, 0f)
                            1 -> mesh.wallX(bank, .45f, x + 1, x, z, p.height, 0f)
                            2 -> mesh.wallZ(bank, .45f, x + 1, z, z + 1, p.height, 0f)
                            else -> mesh.wallZ(bank, .45f, x, z, z + 1, p.height, 0f)
                        }
                    }
                }
                Kind.block -> {
                    val wall = art.art(name)
                    val hidden = BooleanArray(4) { i -> neighbour(around[i].first, around[i].second).let { it?.kind == Kind.block && it.height >= p.height } }
                    mesh.box(p.top?.let { art.art(it) } ?: wall, wall, x, z, 1f, 1f, p.height, hidden)
                }
                Kind.box -> {
                    mesh.ground(floorArt(), x, z, 0f)
                    val face = art.art(name)
                    mesh.box(face, face, x + (1 - p.width) / 2, z, p.width, 1f, p.height)
                }
                Kind.card -> {
                    mesh.ground(floorArt(), x, z, 0f)
                    val (cut, solid) = art.cutout(name, p.ground ?: floorUnder(map, tx, ty, floor))
                    mesh.extrude(cut, solid, x + .5f, z + .55f - p.depth / 4, p.width, p.height, p.depth)
                }
                Kind.gate -> {
                    mesh.ground(floorArt(), x, z, 0f)
                    mesh.wallX(art.art(name), TileMesh.TOP, x, x + 1, z + .08f, 0f, p.height)
                }
                Kind.step -> {
                    mesh.ground(floorArt(), x, z, 0f)
                    val face = art.art(name)
                    when (name) {
                        "ledge_e" -> mesh.box(face, face, x + .5f, z, .5f, 1f, p.height)
                        "ledge_w" -> mesh.box(face, face, x, z, .5f, 1f, p.height)
                        else -> mesh.box(face, face, x, z + .5f, 1f, .5f, p.height)
                    }
                }
                Kind.bridge -> {
                    val deck = art.art(name)
                    mesh.ground(deck, x, z, p.height)
                    mesh.wallX(deck, TileMesh.SOUTH, x, x + 1, z + 1, -.25f, p.height)
                    for (i in 0..1) {
                        val at = i * .9f
                        if (name == "bridge_v") mesh.box(deck, deck, x + at, z, .1f, 1f, p.height + .3f)
                        else mesh.box(deck, deck, x, z + at, 1f, .1f, p.height + .3f)
                    }
                }
            }
        }
        mesh.lift = 0f
        return moving
    }

    /** A tree of the apron around an outdoor map; only its front, as nobody walks behind it. */
    fun border(x: Int, z: Int) {
        mesh.ground(art.art("grass"), x.toFloat(), z.toFloat(), 0f)
        val p = piece("tree") ?: return
        val (cut, solid) = art.cutout("tree", p.ground)
        mesh.extrude(cut, solid, x + .5f, z + .55f - p.depth / 4, p.width, p.height, p.depth, sides = false)
    }

    /**
     * A house built from its own tiles: the leading roof rows become a pitched roof, the other rows the front wall (so doors,
     * windows and signs stay where the art has them), and the outer columns the side walls.
     */
    private fun building(map: MapData, b: Building, w: Int, d: Int, ox: Int, oz: Int, floor: String) {
        fun tile(x: Int, y: Int) = if (map.inBounds(b.x + x, b.y + y)) map.tileAt(b.x + x, b.y + y) else floor
        val roofRows = (0 until d).takeWhile { y -> "roof" in tile(0, y) }.size.coerceIn(0, d - 1)
        val wallRows = d - roofRows
        val height = minOf(1.1f * wallRows, 2.5f)
        val rise = .7f
        val row = height / wallRows
        val x0 = (ox + b.x).toFloat()
        val x1 = x0 + w
        val front = oz + b.y + d - .55f
        val back = front - maxOf(1.3f, (d - .55f) * .55f)
        val ridge = (back + front) / 2
        for (y in 0 until d) for (x in 0 until w) mesh.ground(art.art(floor), x0 + x, (oz + b.y + y).toFloat(), 0f)
        for (r in 0 until wallRows) {
            val y1 = height - r * row
            for (x in 0 until w) {
                val name = tile(x, roofRows + r)
                mesh.wallX(art.art(name), TileMesh.TOP, x0 + x, x0 + x + 1, front, y1 - row, y1)
                if ("window" in name) windows.add(floatArrayOf(x0 + x + .25f, y1 - row * .75f, front + .02f))
                mesh.wallX(art.art(tile(minOf(1, w - 1), roofRows)), TileMesh.NORTH, x0 + x + 1, x0 + x, back, y1 - row, y1)
            }
            val side = art.art(tile(0, roofRows))
            mesh.wallZ(side, TileMesh.SIDE, x0, back, front, y1 - row, y1)
            mesh.wallZ(side, TileMesh.SIDE, x1, back, front, y1 - row, y1)
        }
        val eave = .1f
        for (x in 0 until w) {
            val name = if (roofRows > 0) tile(x, roofRows - 1) else tile(x, 0)
            val roof = art.art(name)
            val left = x0 + x - if (x == 0) eave else 0f
            val right = x0 + x + 1 + if (x == w - 1) eave else 0f
            val top = height + rise
            mesh.quad(roof, TileMesh.TOP, floatArrayOf(left, top, ridge, left, height, front + eave, right, height, front + eave, right, top, ridge))
            mesh.quad(roof, TileMesh.NORTH, floatArrayOf(left, height, back - eave, left, top, ridge, right, top, ridge, right, height, back - eave))
        }
        // gable ends
        val side = art.art(tile(0, roofRows))
        for (x in floatArrayOf(x0, x1)) mesh.quad(side, TileMesh.SIDE, floatArrayOf(x, height + rise, ridge, x, height, front, x, height, back, x, height + rise, ridge))
    }
}
