package pkmn.game.gfx3d

import com.badlogic.gdx.utils.GdxNativesLoader
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import pkmn.engine.data.ContentJson
import pkmn.engine.data.ContentSource
import pkmn.engine.save.Options
import pkmn.engine.world.Connection
import pkmn.engine.world.MapData
import pkmn.engine.world.TileRules
import java.io.File
import kotlin.math.sin
import kotlin.math.tan
import kotlin.test.*

class World3dTest {
    private val kitDir = File(System.getProperty("pkmn.assets"), "gfx/kit3d")
    private val kit = ContentJson.decodeFromString(Kit.serializer(), File(kitDir, "kit.json").readText())
    private val ready = MapGraphics(render3d = true)
    private val flat = MapGraphics()

    @Test fun everyMetatileAndPrefabHasAPiece() {
        val assets = kitDir.parentFile.parentFile
        val names = Json.parseToJsonElement(assets.resolve("gfx/tiles/world.json").readText()).jsonObject.getValue("metatiles").jsonObject.keys
        assertEquals(names, kit.tiles.keys)
        val world = assets.parentFile.resolve("world")
        val sources = listOf(world.resolve("prefabs.txt")) + world.resolve("prefabs").listFiles().orEmpty().filter { it.extension == "txt" }
        val prefabs = sources.flatMap { it.readLines() }.filter { it.startsWith("prefab ") }.map { it.substringAfter(' ').trim() }
        assertEquals(prefabs.toSet(), kit.buildings.keys)
        for (name in kit.buildings.keys) kit.footprint(name).let { (w, d) -> assertTrue(w in 1..12 && d in 1..8, "$name ${w}x$d") }
        for (piece in kit.tiles.values) if (piece.kind == Kind.water) assertEquals(-.25f, piece.height)
    }

    /** Only what a walker cannot enter may stand up as a wall, furniture or an object; walkable tiles stay open. */
    @Test fun nothingWalkableIsBuriedInGeometry() {
        for ((name, piece) in kit.tiles) {
            val walkable = !TileRules.isSolid(TileRules.behavior(name)) && piece.kind != Kind.part
            if (walkable) assertTrue(piece.kind !in setOf(Kind.block, Kind.box, Kind.card), "$name is walkable but is a ${piece.kind}")
        }
    }

    private object FakeArt : ArtSource {
        override fun art(tile: String) = Art(0f, 0f, .03125f)
        override fun colour(hex: String) = art(hex)
        override fun cutout(tile: String, ground: String?) = art(tile) to BooleanArray(256) { it % 16 in 4..11 && it / 16 in 2..13 }
    }

    private fun mesh(vararg rows: String, info: MapGraphics = ready): Triple<MapMesher, MapData, FloatArray> {
        val names = mapOf('.' to "grass", '#' to "wall_in", '~' to "water", 'r' to "rock", 'R' to "roof_m", 'W' to "wall_window", 't' to "table", 'h' to "chair")
        val palette = names.values.toList()
        val map = MapData("m", "M", rows[0].length, rows.size, tilePalette = palette,
            ground = rows.flatMap { row -> row.map { palette.indexOf(names.getValue(it)) } })
        val mesher = MapMesher(kit, FakeArt)
        mesher.map(map, info, 0, 0, 0 until map.width, 0 until map.height) { false }
        val all = mesher.mesh.chunks.values.flatten()
        return Triple(mesher, map, all.flatMap { it.values.copyOf(it.size).asList() }.toFloatArray())
    }

    private fun FloatArray.heights() = indices.filter { it % TileMesh.STRIDE == 1 }.map { this[it] }

    @Test fun wallsWaterAndObjectsStandWhereTheirTilesAre() {
        assertEquals(setOf(0f), mesh("..").third.heights().toSet())
        val (_, _, wall) = mesh("##")
        assertEquals(1f, wall.heights().max())
        // two walls side by side: each has a top and three sides, the shared faces are left out
        assertEquals(2 * 4 * 4, wall.size / TileMesh.STRIDE)
        val (_, _, water) = mesh(".~")
        assertEquals(-.25f, water.heights().min())
        assertEquals(3 * 4, water.size / TileMesh.STRIDE, "ground, water and one bank")
        val (_, _, rock) = mesh("r.")
        // the object keeps its share of the tile: 14 of 16 rows reach up from the ground
        assertEquals(kit.tiles.getValue("rock").height * 14 / 16, rock.heights().max(), .001f)
        for (i in rock.indices step TileMesh.STRIDE) assertTrue(rock[i] in 0f..2f && rock[i + 2] in 0f..1f)
    }

    @Test fun chairsAndTablesStandUpAndChairsFaceTheirTable() {
        val table = kit.tiles.getValue("table").height
        assertEquals(table, mesh("t.").third.heights().max(), .001f)
        // two tables side by side are one long one: no legs or faces where they meet
        assertTrue(mesh("tt").third.size < 2 * mesh("t.").third.size)
        val seat = kit.tiles.getValue("chair").height
        /** Where the chair's back is: the tile-local z of its highest points. */
        fun backZ(vararg rows: String, row: Int): Float {
            val data = mesh(*rows).third
            val chair = (data.indices step TileMesh.STRIDE).filter { data[it + 1] > seat + .2f && data[it + 2] in row.toFloat()..row + 1f }
            return chair.map { data[it + 2] - row }.average().toFloat()
        }
        // only a chair back reaches this high here (a table is lower)
        assertTrue(backZ("t", "h", row = 1) > .5f, "table to the north: the back is on the south side")
        assertTrue(backZ("h", "t", row = 0) < .5f, "table to the south: the back is on the north side")
    }

    @Test fun cutOutObjectsGetADarkEdge() {
        val body = 0xd0a040ff.toInt()
        val px = IntArray(256) { body }
        val solid = BooleanArray(256) { it % 16 in 4..11 && it / 16 in 4..11 }
        val art = Cutout.outline(px, solid)
        assertEquals(0, art[0], "outside the object stays transparent")
        assertEquals(body, art[8 * 16 + 8], "the inside is untouched")
        assertEquals(0x534019ff, art[4 * 16 + 8], "the edge is darkened")
    }

    @Test fun buildingsGetAPitchedRoofAndGlowingWindows() {
        val prefab = kit.buildings.keys.first { kit.footprint(it) == 4 to 3 }
        val (mesher, _, data) = mesh("RRRR", "WWWW", "WWWW", info = MapGraphics(true, listOf(Building(prefab, 0, 0))))
        assertEquals(8, mesher.windows.size)
        assertEquals(2.2f + .7f, data.heights().max(), .001f)
    }

    @Test fun cutoutKeepsTheOutlinedObjectAndDropsItsFloor() {
        val floor = 0x60c060ff
        val ink = 0x101010ff
        val body = 0xd0a040ff.toInt()
        val px = IntArray(256) { i ->
            val x = i % 16; val y = i / 16
            when {
                x in 5..10 && y in 5..10 -> if (x == 5 || x == 10 || y == 5 || y == 10) ink else body
                else -> floor
            }
        }
        val solid = Cutout.mask(px, null)
        assertEquals(36, solid.count { it })
        assertTrue(solid[7 * 16 + 7] && !solid[0])
        // a tile that is all background is kept whole instead of vanishing
        assertEquals(256, Cutout.mask(IntArray(256) { floor }, null).count { it })
    }

    @Test fun readRenderOnlyFieldsWithoutChangingGrid() {
        val text = """{"id":"test","name":"Garden","width":1,"height":1,"tilePalette":["grass"],"ground":[0],
            "render3d":true,"buildings":[{"prefab":"house","x":0,"y":0}],"flatParts":[0]}"""
        val index = GraphicsIndex(ContentSource { if (it == "maps/test.json") text else null })
        assertEquals(MapGraphics(true, listOf(Building("house", 0, 0)), setOf(0)), index["test"])
        assertEquals("grass", ContentJson.decodeFromString(MapData.serializer(), text).tileAt(0, 0))
        assertEquals(flat, index["absent"])
    }

    @Test fun edgeFadeUsesEffectiveRendererInBothDirections() {
        val defaults = Options()
        assertTrue(edgeFade(ready, flat, defaults, false))
        assertTrue(edgeFade(flat, ready, defaults, false))
        assertFalse(edgeFade(flat, flat, defaults, false))
        assertFalse(edgeFade(ready, ready, defaults, false))
        assertFalse(edgeFade(ready, flat, defaults, true))
        assertTrue(edgeFade(ready, flat, Options(overworld3d = true), true))
        assertFalse(edgeFade(ready, flat, Options(overworld3d = false), false))
    }

    @Test fun neighbourStripsClipAtTheCorrectEdgeAndRetainTheOffset() {
        fun map(size: Int) = MapData("m", "Map", size, size, tilePalette = listOf("grass"), ground = List(size * size) { 0 })
        fun strip(direction: String, graphics: MapGraphics = flat) =
            Neighbour.strip(map(20), Connection(direction, "other", -2), map(60), graphics)
        assertEquals(Neighbour(-2, -60, 0..35, 46..59, true), strip("north"))
        assertEquals(Neighbour(-2, 20, 0..35, 0..13, true), strip("south"))
        assertEquals(Neighbour(-60, -2, 46..59, 0..35, true), strip("west"))
        assertEquals(Neighbour(20, -2, 0..13, 0..35, false), strip("east", ready))
    }

    @Test fun approvedPitchScaleAndSnapWhileFollowing() {
        GdxNativesLoader.load()
        val camera = WorldCamera()
        assertEquals(55f, camera.profile.pitch)
        assertEquals(20f, camera.profile.fov)
        assertEquals(0f, camera.profile.yaw)
        assertEquals((224 / (32 * tan(Math.toRadians(10.0)))).toFloat(), camera.profile.distance, .0001f)
        assertEquals(-sin(Math.toRadians(55.0)).toFloat(), camera.camera.direction.y, .0005f)
        camera.follow(10f, 0f, 12f, 0f, 0)
        camera.follow(10.75f, .25f, 12.35f, 1f / 60, 0)
        assertTrue(camera.camera.position.x in 10.001f..10.749f)
        for (shake in listOf(0, 2, -2)) {
            camera.follow(10.75f, .25f, 12.35f, 1f / 60, shake)
            val foot = camera.project(10.75f, .25f, 12.35f)
            assertEquals(128f - shake, foot.x, .001f)
            assertEquals(112f, foot.y, .001f)
            assertEquals(144f - shake, camera.project(11.75f, .25f, 12.35f).x, .001f)
        }
    }

    @Test fun aZoneEasesTheCameraAndKeepsThePlayerCentredAtTheSameScale() {
        GdxNativesLoader.load()
        val camera = WorldCamera()
        camera.follow(10f, 0f, 12f, 0f, 0)
        val zone = CameraProfile(pitch = 45f, fov = 24f, yaw = 16f)
        camera.aim(zone, 1f / 60)
        assertTrue(camera.camera.direction.y in -sin(Math.toRadians(55.0)).toFloat()..-sin(Math.toRadians(45.0)).toFloat())
        repeat(600) { camera.aim(zone, 1f / 60); camera.follow(10f, 0f, 12f, 1f / 60, 0) }
        assertEquals(24f, camera.camera.fieldOfView)
        assertEquals(-sin(Math.toRadians(45.0)).toFloat(), camera.camera.direction.y, .001f)
        val foot = camera.project(10f, 0f, 12f).cpy()
        assertEquals(128f, foot.x, .01f)
        assertEquals(112f, foot.y, .01f)
        // one tile along the screen's own right axis is still 16 px
        val right = camera.camera.direction.cpy().crs(camera.camera.up).nor()
        assertEquals(144f, camera.project(10f + right.x, right.y, 12f + right.z).x, .05f)
    }

    @Test fun charactersInFrontOfAWallAreNotHiddenByIt() {
        GdxNativesLoader.load()
        val camera = WorldCamera()
        camera.follow(6.5f, 0f, 6.5f, 0f, 0)
        val up = camera.camera.up
        // The head of a 32 px character at the foot of a wall whose face is half a tile behind (z = 6).
        val head = floatArrayOf(6.5f + up.x * 2, up.y * 2, 6.5f + up.z * 2, 0f, 0f, 0f)
        val eye = camera.camera.position
        fun wall(z: Float): Float {
            val t = (z - eye.z) / (head[2] - eye.z)
            return camera.project(eye.x + (head[0] - eye.x) * t, eye.y + (head[1] - eye.y) * t, z).z
        }
        val behind = wall(6f); val inFront = wall(7f)
        val leaning = camera.project(head[0], head[1], head[2]).cpy()
        assertTrue(leaning.z > behind, "the leaning card is inside the wall")
        standUpright(head, eye, camera.facing, 6.5f, 6.5f)
        val upright = camera.project(head[0], head[1], head[2])
        assertEquals(leaning.x, upright.x, .01f)
        assertEquals(leaning.y, upright.y, .01f)
        assertEquals(6.5f, head[2], .001f)
        assertTrue(upright.z < behind && upright.z > inFront)
    }

    @Test fun oldOptionsFollowPlatformAcrossSavesAndExplicitChoicesSurviveUpgrades() {
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        fun upgrade(o: Options) = Options.decodeLegacyAware(json, json.encodeToString(Options.serializer(), o))
        val legacy = Options.decodeLegacyAware(json, """{"textSpeed":1}""")
        assertNull(legacy.overworld3d)
        assertTrue(legacy.expShare)
        legacy.musicVolume = .4f
        val saved = upgrade(legacy)
        assertNull(saved.overworld3d)
        assertTrue(ready.enabled(saved, mobile = false))
        assertFalse(ready.enabled(saved, mobile = true))
        for (choice in listOf(true, false)) {
            val upgraded = upgrade(upgrade(saved.copy(overworld3d = choice)))
            assertEquals(choice, upgraded.overworld3d)
            assertEquals(choice, ready.enabled(upgraded, mobile = true))
            assertEquals(choice, ready.enabled(upgraded, mobile = false))
            assertFalse(flat.enabled(upgraded, mobile = false))
        }
    }
}
