package pkmn.game.gfx3d

import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.g3d.loader.G3dModelLoader
import com.badlogic.gdx.utils.GdxNativesLoader
import com.badlogic.gdx.utils.JsonReader
import kotlinx.serialization.json.Json
import pkmn.engine.data.ContentJson
import pkmn.engine.data.ContentSource
import pkmn.engine.save.Options
import pkmn.engine.world.Connection
import pkmn.engine.world.MapData
import java.io.File
import kotlin.math.sin
import kotlin.math.tan
import kotlin.test.*

class World3dTest {
    private val kitDir = File(System.getProperty("pkmn.assets"), "gfx/kit3d")
    private val kit = ContentJson.decodeFromString(Kit.serializer(), File(kitDir, "kit.json").readText())
    private val ready = MapGraphics(render3d = true)
    private val flat = MapGraphics()

    @Test fun mapsAllKindsAndPrefabsToRealG3djNodesWithoutGL() {
        assertEquals(Kind.entries.toSet(), kit.tiles.values.map { it.kind }.toSet())
        val data = G3dModelLoader(JsonReader()).loadModelData(FileHandle(File(kitDir, "kit.g3dj.json")))
        val nodes = data.nodes.map { it.id }.toSet()
        assertEquals(nodes.size, data.nodes.size)
        val meshes = data.meshes.flatMap { it.parts.toList() }.associateBy { it.id }
        for (node in data.nodes) {
            assertTrue(node.parts.isNotEmpty())
            for (p in node.parts) assertTrue(meshes.getValue(p.meshPartId).indices.isNotEmpty())
        }
        for (tile in kit.tiles.values) when (tile.kind) {
            Kind.block, Kind.step, Kind.prop, Kind.bridge -> assertTrue(tile.model in nodes)
            Kind.water -> assertEquals(-.25f, tile.height)
            Kind.part -> tile.owner?.let { assertEquals(Kind.prop, kit.tiles.getValue(it).kind) }
            Kind.flat -> assertNull(tile.model)
        }
        val world = kitDir.parentFile.parentFile.parentFile.resolve("world")
        val sources = listOf(world.resolve("prefabs.txt")) + world.resolve("prefabs").listFiles().orEmpty().filter { it.extension == "txt" }
        val prefabs = sources.flatMap { it.readLines() }.filter { it.startsWith("prefab ") }.map { it.substringAfter(' ').trim() }
        assertEquals(prefabs.toSet(), kit.buildings.keys)
        assertTrue(kit.buildings.values.all { it in nodes })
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
