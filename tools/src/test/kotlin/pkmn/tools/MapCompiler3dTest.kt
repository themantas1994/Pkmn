package pkmn.tools

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlin.test.*
import java.io.File
import org.junit.jupiter.api.io.TempDir

class MapCompiler3dTest {
    private val root = File(System.getProperty("pkmn.assets")).parentFile
    private val tool = MapCompilerTool(root)
    private val legend = tool.parseLegend(File(root, "world/legend.txt").readLines(), "legend.txt")
    private val prefabs = tool.parsePrefabs(File(root, "world/prefabs.txt"))
    private val fixture = File(root, "tools/src/test/resources/gfx3d")

    @TempDir lateinit var dir: File

    private fun compile(source: String) = tool.compileMap(File(dir, "test.map").apply { writeText(source) }, legend, prefabs, null)

    @Test fun coverageAndBuildingPlacement() {
        val map = tool.compileMap(File(fixture, "kit_test.map"), legend, prefabs, null)
        assertTrue(tool.errors.isEmpty(), tool.errors.toString())
        assertTrue(tool.warnings.isEmpty(), tool.warnings.toString())
        assertEquals(MapCompilerTool.Coverage(true, 360, 360, emptyList(), emptyList(), 0), map.coverage)
        assertEquals(listOf(MapCompilerTool.Placement("house", 5, 3)), map.buildings)
        val output = map.encode(Json { encodeDefaults = false; explicitNulls = false })
        val data = Json.parseToJsonElement(output).jsonObject
        assertEquals("true", data.getValue("render3d").toString())
        assertEquals("""{"prefab":"house","x":5,"y":3}""", data.getValue("buildings").jsonArray.single().toString())
        assertEquals(File(fixture, "maps/kit_test.json").readText(), output, "automation must load the compiled fixture")
    }

    @Test fun noOptInEvenWithIdenticalCoveredGround() {
        val layout = "layout\n..\n..\nend"
        val first = compile("map rival_house\nrender3d\n$layout")
        val second = compile("map ashfall_house\n$layout")
        assertEquals(first.map.ground, second.map.ground)
        assertTrue(first.coverage.render3d)
        assertFalse(second.coverage.render3d)
        assertEquals(4, second.coverage.mapped)
        assertTrue(tool.errors.isEmpty())
    }

    @Test fun missingMappingIsAnErrorOnlyWhenOptedIn() {
        // names no kit entry covers
        val source = "layout\n..\nend\ntile 1 0 mystery\ntileif open 0 0 unknown_tile"
        val partial = compile(source)
        assertEquals(1, partial.coverage.mapped)
        assertEquals(3, partial.coverage.total)
        assertTrue(tool.errors.isEmpty())
        val failed = compile("render3d\n$source")
        assertFalse(failed.coverage.render3d)
        assertContains(tool.errors.single(), "render3d missing kit mapping for mystery, unknown_tile")
    }

    @Test fun orphanedPartFallsBackToFlatWithoutRejectingTheMap() {
        val map = compile("render3d\nlayout\n..\nend\ntile 1 0 tree_top")
        assertTrue(map.coverage.render3d)
        assertEquals(listOf(1), map.flatParts)
        assertContains(tool.warnings.single(), "orphaned part 'tree_top' at 1,0")
        assertTrue(tool.errors.isEmpty())
    }

    @Test fun heightsStepOneLevelUnlessStairsOrALedgeJoinThem() {
        val ok = compile("render3d\nlayout\n...\nend\nheights\n012\nend")
        assertEquals(listOf(0, 1, 2), ok.heights)
        assertTrue(tool.errors.isEmpty(), tool.errors.toString())
        compile("render3d\nlayout\n..\nend\nheights\n02\nend")
        assertContains(tool.errors.single(), "more than one level between 0,0 and 1,0")
        tool.errors.clear()
        compile("render3d\nlayout\n.v\nend\nheights\n02\nend")
        assertTrue(tool.errors.isEmpty(), "a ledge joins the two levels")
    }

    @Test fun cameraZonesTakeTheirAngleFromTheNamedProfile() {
        val map = compile("render3d\ncamera 0 0 2 1 profile=bridge\nlayout\n..\nend")
        assertEquals(listOf(MapCompilerTool.Zone(0, 0, 2, 1, 46f, 22f, 16f)), map.cameras)
        assertTrue(tool.errors.isEmpty(), tool.errors.toString())
        compile("render3d\ncamera 1 0 2 1 profile=bridge\nlayout\n..\nend")
        assertContains(tool.errors.single(), "outside the map")
    }
}
