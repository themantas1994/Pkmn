package pkmn.tools

import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Runs the real `local-assets` block of android/build.gradle.kts with Gradle, in a throwaway project with a fixture
 * assets-local/ (no Android SDK needed). The merge tasks stand in for AGP's: only debug reads the local source set.
 */
class LocalAssetsGradleTest {
    private val repo = File(System.getProperty("user.dir"))

    private fun project(dir: File) {
        val block = File(repo, "android/build.gradle.kts").readText()
            .substringAfter("// local-assets:begin").substringAfter('\n').substringBefore("// local-assets:end")
        File(dir, "settings.gradle.kts").writeText("rootProject.name = \"fixture\"\n")
        File(dir, "build.gradle.kts").writeText(block + """
            tasks.register<Sync>("mergeDebugAssets") { from("src"); if (bundleLocalAssets) from(localAssetsDir); into(layout.buildDirectory.dir("merged/debug")) }
            tasks.register<Sync>("mergeReleaseAssets") { from("src"); into(layout.buildDirectory.dir("merged/release")) }
            tasks.register("flags") { doLast { println("requested=" + localAssetsRequested) } }
        """.trimIndent())
        File(dir, "src").mkdirs()
        File(dir, "src/own.txt").writeText("own")
    }

    private fun fixture(dir: File) {
        for (p in listOf("sprites/pokemon/front/fixture.png", "audio/cries/fixture.ogg", "sprites/REPORT.json"))
            File(dir, "assets-local/$p").apply { parentFile.mkdirs(); writeText("fixture") }
    }

    private fun gradle(dir: File, vararg args: String): String {
        val wrapper = File(repo, if (System.getProperty("os.name").startsWith("Windows")) "gradlew.bat" else "gradlew")
        val log = File(dir, "gradle.log")
        val p = ProcessBuilder(wrapper.absolutePath, "-p", dir.absolutePath, "--offline", "--console=plain", *args)
            .redirectErrorStream(true).redirectOutput(log).start()
        assertTrue(p.waitFor(5, TimeUnit.MINUTES), "nested Gradle hung: ${args.toList()}")
        val out = log.readText()
        assertEquals(0, p.exitValue(), out)
        return out
    }

    private fun merged(dir: File, variant: String) = File(dir, "build/merged/$variant").let { root ->
        root.walk().filter { it.isFile }.map { it.relativeTo(root).invariantSeparatorsPath }.sorted().toList()
    }

    @Test
    fun debugBundlesByDefaultFalseTurnsItOffAndReleaseNeverGetsIt() {
        val dir = Files.createTempDirectory("local-assets").toFile()
        try {
            project(dir)
            assertFalse("Do not publish" in gradle(dir, "mergeDebugAssets"), "nothing to bundle, nothing to warn about")
            assertEquals(listOf("own.txt"), merged(dir, "debug"))

            fixture(dir)
            val bundledFiles = listOf("imported/audio/cries/fixture.ogg", "imported/sprites/pokemon/front/fixture.png", "own.txt")
            val on = gradle(dir, "mergeDebugAssets", "mergeReleaseAssets", "flags")
            assertEquals(bundledFiles, merged(dir, "debug"))
            assertEquals(listOf("own.txt"), merged(dir, "release"), "release never contains local assets")
            assertTrue("Do not publish" in on, on)
            assertTrue("requested=false" in on, "the automatic default must not make local release builds refuse")
            assertTrue("Do not publish" in gradle(dir, "mergeDebugAssets"), "warns when everything is up to date too")

            val off = gradle(dir, "mergeDebugAssets", "-Ppkmn.bundleLocalAssets=false")
            assertEquals(listOf("own.txt"), merged(dir, "debug"), "=false ignores the copy of an earlier build")
            assertFalse("Do not publish" in off, off)

            assertTrue("requested=true" in gradle(dir, "flags", "-Ppkmn.bundleLocalAssets=true"), "explicit =true is what release refuses")
        } finally { dir.deleteRecursively() }
    }

    /** Script values are initialised top to bottom, and there is no Android SDK here to catch a use before that. */
    @Test
    fun theBlockComesBeforeTheAndroidConfigurationThatUsesIt() {
        val s = File(repo, "android/build.gradle.kts").readText()
        assertTrue(s.indexOf("// local-assets:end") in 0 until s.indexOf("\nandroid {"))
        // what the stand-in mergeDebugAssets above mimics
        assertTrue("""if (bundleLocalAssets) sourceSets.getByName("debug").assets.srcDir(localAssetsDir)""" in s)
    }

    @Test
    fun theReleaseRefusalFollowsTheExplicitRequestOnly() {
        val s = File(repo, "android/build.gradle.kts").readText()
        val guard = s.substringAfter("val checkReleaseConfiguration")
        assertTrue("if (localAssetsRequested)" in guard && "if (bundleLocalAssets)" !in guard.substringBefore("verifyReleaseArtifacts"))
    }
}
