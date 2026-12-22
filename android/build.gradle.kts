import java.util.zip.ZipFile

plugins {
    id("com.android.application")
    kotlin("android")
}

val gdxVersion: String by project
val natives: Configuration by configurations.creating

// local-assets:begin (plain Gradle only: LocalAssetsGradleTest runs this block in a throwaway project with a fixture assets-local/)
// Local sprites and cries (assets-local/, filled by :tools:importSprites/importCries) go into DEBUG APKs as assets/imported/,
// by default whenever they exist; -Ppkmn.bundleLocalAssets=false leaves them out (CI passes it). Such an APK contains
// non-redistributable files and must never be published (docs/ASSET_IMPORT.md). Release variants never get them: they are
// wired to the debug variant only, a release build that asks for them fails, and every release artifact is scanned.
val personalSpritesRequested = gradle.startParameter.taskNames.any { it.contains("PersonalDebugWithSprites") }
val bundleLocalAssetsFlag = (findProperty("pkmn.bundleLocalAssets") as String?)?.toBoolean()
val localAssetsRequested = personalSpritesRequested || bundleLocalAssetsFlag == true // asked for by name: release refuses it
val localAssetsPresent = rootProject.file("assets-local/sprites/pokemon").walk().any { it.isFile } ||
    rootProject.file("assets-local/audio/cries").walk().any { it.extension == "ogg" || it.extension == "mp3" }
val bundleLocalAssets = localAssetsRequested || (bundleLocalAssetsFlag == null && localAssetsPresent)
val localAssetsDir = layout.buildDirectory.dir("generated/localAssets")

// Only the live sets (styled assets-local/sprites/pokemon and assets-local/audio/cries) are bundled. The raw cache (assets-local/sprites-raw) and the
// scratch directory (assets-local/sprites-styled.tmp) live outside it, and reports/logs in sprites/ are excluded.
val copyLocalAssets by tasks.registering(Sync::class) {
    from(rootProject.file("assets-local/sprites")) { include("pokemon/**"); into("sprites") }
    // Official cries (personal builds only): the live set assets-local/audio/cries/<speciesId>.ogg. The raw cache
    // (assets-local/audio/cries-raw) and the JSON logs are never bundled.
    from(rootProject.file("assets-local/audio/cries")) { include("*.ogg", "*.mp3"); into("audio/cries") }
    into(localAssetsDir.map { it.dir("imported") })
}
if (bundleLocalAssets) tasks.matching { it.name == "mergeDebugAssets" }.configureEach { dependsOn(copyLocalAssets) }
// On every bundled build, also when the copy is up to date.
gradle.taskGraph.whenReady {
    if (bundleLocalAssets && allTasks.any { it.project == project && it.name == "mergeDebugAssets" })
        logger.warn("pkmn: this debug APK contains locally imported, non-redistributable sprites or cries. Do not publish it.")
}
// local-assets:end

// Release signing (docs/BUILD.md "Release signing"). A release artifact is only produced with a real key, or with an
// explicit opt-in (-Ppkmn.release.allowDebugSigning=true) that signs with the debug key and is never publishable (CI uses it
// only to prove the release configuration builds). There is no silent fallback to the debug key.
fun secret(prop: String, env: String): String? = (findProperty(prop) as String?)?.takeIf { it.isNotBlank() } ?: System.getenv(env)?.takeIf { it.isNotBlank() }
val releaseKeystore: File? = (secret("pkmn.release.storeFile", "PKMN_KEYSTORE_FILE")?.let { rootProject.file(it) } ?: rootProject.file("release.keystore")).takeIf { it.isFile }
val allowDebugSignedRelease = (findProperty("pkmn.release.allowDebugSigning") as String?)?.toBoolean() == true

// Dev builds (docs/BUILD.md "Updating a dev build"). Android updates an installed app only with an APK signed by the same key,
// and every machine makes its own debug key. Machines that share one dev keystore build APKs that update each other and keep
// the save. It is kept outside the repository.
val requestedDevKeystore = secret("pkmn.debug.storeFile", "PKMN_DEBUG_KEYSTORE_FILE")?.let { rootProject.file(it) }
if (requestedDevKeystore != null && !requestedDevKeystore.isFile) // falling back would sign with another key, silently
    throw GradleException("pkmn.debug.storeFile / PKMN_DEBUG_KEYSTORE_FILE points to no file: $requestedDevKeystore")
val devKeystore: File? = requestedDevKeystore ?: File(System.getProperty("user.home"), ".android/pkmn-dev.keystore").takeIf { it.isFile }
gradle.taskGraph.whenReady {
    if (devKeystore == null && allTasks.any { it.project == project && it.name == "packageDebug" })
        logger.warn("pkmn: no dev keystore (~/.android/pkmn-dev.keystore), so this APK is signed with this machine's own debug key and cannot update an install built elsewhere.")
}

android {
    namespace = "pkmn.android"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.pkmncrystalline"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    sourceSets["main"].apply {
        manifest.srcFile("AndroidManifest.xml")
        java.srcDirs("src/main/kotlin")
        res.srcDirs("res")
        assets.srcDirs(rootProject.file("assets"))
        jniLibs.srcDirs("libs")
    }

    signingConfigs {
        // the dev keystore is an ordinary Android debug keystore, with the standard debug passwords and alias
        devKeystore?.let { ks ->
            getByName("debug") {
                storeFile = ks
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        // The keystore and passwords come from Gradle properties or the environment and are never committed.
        releaseKeystore?.let { ks ->
            create("release") {
                storeFile = ks
                storePassword = secret("pkmn.release.storePassword", "PKMN_KEYSTORE_PASSWORD") ?: ""
                keyAlias = secret("pkmn.release.keyAlias", "PKMN_KEY_ALIAS") ?: "pkmn"
                keyPassword = secret("pkmn.release.keyPassword", "PKMN_KEY_PASSWORD") ?: ""
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            // No keystore: signingConfig stays unset and the guard below stops assemble/bundle/package with a clear message.
            // Only the explicit opt-in signs with the debug key, for a non-publishable artifact.
            signingConfig = signingConfigs.findByName("release") ?: if (allowDebugSignedRelease) signingConfigs.getByName("debug") else null
        }
    }
    // Local official assets can only reach the debug variant, and only when bundling (a copy left by an earlier build is ignored).
    if (bundleLocalAssets) sourceSets.getByName("debug").assets.srcDir(localAssetsDir)

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // java.time (game clock, saves) needs API 26; desugaring makes it work on minSdk 24-25 devices too.
        isCoreLibraryDesugaringEnabled = true
    }
    packaging { resources.excludes += setOf("META-INF/*.kotlin_module", "META-INF/versions/**") }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":core"))
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation("com.badlogicgames.gdx:gdx-backend-android:$gdxVersion")
    for (abi in listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64"))
        natives("com.badlogicgames.gdx:gdx-platform:$gdxVersion:natives-$abi")
}

// Unpack LibGDX native libraries into libs/<abi>/ before packaging.
val copyAndroidNatives by tasks.registering {
    doFirst {
        natives.files.forEach { jar ->
            val abi = Regex("natives-([^.]+)\\.jar").find(jar.name)?.groupValues?.get(1) ?: return@forEach
            val outDir = file("libs/$abi").apply { mkdirs() }
            copy {
                from(zipTree(jar))
                into(outDir)
                include("*.so")
            }
        }
    }
}
tasks.matching { it.name.contains("merge") && it.name.contains("JniLibFolders") }.configureEach { dependsOn(copyAndroidNatives) }

// ---------------------------------------------------------------------------------------------------------------------
// Release guards (AN-3, AN-4). Tasks named assemble/bundle/package/sign...Release produce a distributable artifact.
// ---------------------------------------------------------------------------------------------------------------------
fun producesReleaseArtifact(name: String) = Regex("(assemble|bundle|package|sign)\\w*Release(Bundle)?").matches(name)

val checkReleaseConfiguration by tasks.registering {
    group = "verification"
    description = "Fails a release build that has no release signing key (unless -Ppkmn.release.allowDebugSigning=true) or that asks for local assets."
    // Evaluated at execution time against the task graph, never during configuration of unrelated builds.
    doLast {
        if (localAssetsRequested)
            throw GradleException("Release build refused: pkmn.bundleLocalAssets / the personal sprite pipeline bundle non-redistributable official assets and are for debug builds only. Remove -Ppkmn.bundleLocalAssets=true.")
        if (releaseKeystore == null && !allowDebugSignedRelease)
            throw GradleException("Release signing is not configured, so no release artifact is built (it would otherwise be signed with the debug key).\n" +
                "  Provide a keystore: put release.keystore in the repository root or pass -Ppkmn.release.storeFile=<path> (or PKMN_KEYSTORE_FILE),\n" +
                "  plus PKMN_KEYSTORE_PASSWORD, PKMN_KEY_ALIAS and PKMN_KEY_PASSWORD (or -Ppkmn.release.storePassword/keyAlias/keyPassword). See docs/BUILD.md.\n" +
                "  For a NON-publishable debug-signed build (CI, local smoke test): -Ppkmn.release.allowDebugSigning=true.")
        if (releaseKeystore == null) logger.warn("pkmn.release.allowDebugSigning=true: this release artifact is signed with the DEBUG key and must never be published.")
    }
}
tasks.matching { producesReleaseArtifact(it.name) }.configureEach { dependsOn(checkReleaseConfiguration) }

// After the artifact exists: scan the APK/AAB for imported (official) assets. Same code the tools tests exercise with fixtures.
val verifyReleaseArtifacts by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "Fails if a release APK/AAB contains assets/imported/ (locally imported official sprites or cries)."
    val toolsMain = project(":tools").extensions.getByType<SourceSetContainer>()["main"]
    classpath = toolsMain.runtimeClasspath
    mainClass.set("pkmn.tools.ToolsMainKt")
    workingDir = rootProject.projectDir
    dependsOn(":tools:classes")
    val outDir = layout.buildDirectory.dir("outputs")
    doFirst {
        val found = outDir.get().asFile.walkTopDown().filter { f ->
            f.isFile && ((f.extension == "aab" && f.parentFile.name == "release") || (f.extension == "apk" && f.parentFile.name == "release"))
        }.toList()
        args = listOf("release-guard") + found.map { it.absolutePath }
    }
}
tasks.matching { it.name == "assembleRelease" || it.name == "bundleRelease" }.configureEach { finalizedBy(verifyReleaseArtifacts) }

// ---------------------------------------------------------------------------------------------------------------------
// One command: ./gradlew :android:assemblePersonalDebugWithSprites
//   import (raw cache) -> style + validate + coverage (live set) -> debug APK with the live sprites bundled.
// Options: -Ppkmn.sprites.style=gbc|none  -Ppkmn.sprites.only=1-151  -Ppkmn.sprites.from=<dir|zip>  -Ppkmn.sprites.offline=true
// The APK is for the person who built it: it contains non-redistributable artwork and must never be shared or published.
// ---------------------------------------------------------------------------------------------------------------------
val personalApkDir = layout.buildDirectory.dir("outputs/apk/personal")
val personalApkName = "pkmn-crystalline-personal-debug.apk"

val checkPersonalSpritePrereqs by tasks.registering {
    doLast {
        val species = rootProject.file("assets/data/species.json")
        if (!species.isFile) throw GradleException("assets/data/species.json is missing (${species.path}). Generate it first: ./gradlew :tools:importData")
        val style = (findProperty("pkmn.sprites.style") as String?)?.trim().orEmpty().ifEmpty { "gbc" }
        if (style != "gbc" && style != "none") throw GradleException("-Ppkmn.sprites.style must be gbc or none, not '$style'")
        (findProperty("pkmn.sprites.only") as String?)?.trim()?.takeIf { it.isNotEmpty() }?.let {
            if (!Regex("\\d+(-\\d+)?(,\\d+(-\\d+)?)*").matches(it)) throw GradleException("-Ppkmn.sprites.only must look like 1-151 or 1-151,252-386, not '$it'")
        }
        (findProperty("pkmn.sprites.from") as String?)?.trim()?.takeIf { it.isNotEmpty() }?.let {
            val f = rootProject.file(it)
            if (!f.exists()) throw GradleException("-Ppkmn.sprites.from=$it does not exist (relative paths are resolved from the repository root)")
        }
    }
}
gradle.projectsEvaluated {
    // Fail on bad options before any download starts.
    project(":tools").tasks.matching { it.name == "importSpritesRaw" || it.name == "styleSprites" }.configureEach { mustRunAfter(checkPersonalSpritePrereqs) }
}
// Cries are on by default for the personal build; -Ppkmn.cries=false skips them (sprites only).
val personalCries = (findProperty("pkmn.cries") as String?)?.toBoolean() != false
if (personalSpritesRequested) copyLocalAssets.configure { dependsOn(":tools:styleSprites"); if (personalCries) dependsOn(":tools:importCriesForApk") }

tasks.register("assemblePersonalDebugWithSprites") {
    group = "pkmn"
    description = "Personal debug APK with official sprites: import (raw cache) -> style -> validate/coverage -> assembleDebug. Never publish the result."
    dependsOn(checkPersonalSpritePrereqs, ":tools:importSpritesRaw", ":tools:styleSprites", "assembleDebug")
    if (personalCries) dependsOn(":tools:importCriesForApk")
    doLast {
        if (!localAssetsRequested) throw GradleException("Local sprites were not bundled. Run the task by its full name " +
            "(:android:assemblePersonalDebugWithSprites) or add -Ppkmn.bundleLocalAssets=true.")
        val debugDir = layout.buildDirectory.dir("outputs/apk/debug").get().asFile
        val built = debugDir.listFiles { f -> f.extension == "apk" }?.maxByOrNull { it.lastModified() }
            ?: throw GradleException("assembleDebug produced no APK in $debugDir")
        val bundled = ZipFile(built).use { z ->
            z.entries().asSequence().map { it.name }.filter { it.startsWith("assets/imported/sprites/pokemon/") && it.endsWith(".png") }.toList()
        }
        if (bundled.isEmpty()) throw GradleException("The APK ${built.path} contains no assets/imported/sprites/pokemon/*.png: refusing to call it a personal sprite build.")
        val cries = ZipFile(built).use { z -> z.entries().asSequence().count { it.name.startsWith("assets/imported/audio/cries/") && (it.name.endsWith(".ogg") || it.name.endsWith(".mp3")) } }
        if (personalCries && cries == 0) throw GradleException("The APK ${built.path} contains no assets/imported/audio/cries/*.ogg|mp3. Run :tools:importCries, or pass -Ppkmn.cries=false for a build without cries.")
        val out = personalApkDir.get().asFile.also { it.mkdirs() }.resolve(personalApkName)
        built.copyTo(out, overwrite = true)

        println()
        println("Personal APK with ${bundled.size} bundled sprite files and $cries cry files:")
        println("  ${out.absolutePath}")
        val coverage = rootProject.file("assets-local/sprites/COVERAGE.json")
        if (coverage.isFile) {
            @Suppress("UNCHECKED_CAST")
            val data = groovy.json.JsonSlurper().parse(coverage) as Map<String, Any?>
            (data["summaryText"] as? List<*>)?.forEach { println(it) }
            println("  Details: ${coverage.absolutePath}")
        }
        println("Install: adb install -r \"${out.absolutePath}\"")
        println("WARNING: this APK contains official sprites and cries (c) Nintendo/Creatures/GAME FREAK. Personal use only; never share or publish it.")
    }
}
