# DS-era graphics spec (Black 2 / White 2 style reference)

Spec only: no implementation, no asset changes. Style reference only; all art stays original and CC0 (see Licence in docs/gba-graphics-spec.md §8). Approved by Paulo 2026-12-12.


## Context

Paulo wants the game to look like Pokémon Black 2 / White 2 (Nintendo DS, 2012). After the GBA upgrade (PKM-65:
16-colour palettes, battle backdrops and HUD, 16×32 characters, metatile layers, 64×64 sprites) the game looks
GBA-era. Everything is flat and top-down, drawn with a 2D `SpriteBatch` into a 256×224 nearest-filtered framebuffer
(`PkmnGame`, `Renderer`). Nothing in the repo uses 3D yet.

What makes BW2 look the way it does, ranked by how much each changes the feel. This comes from a screenshot
comparison of BW2 and our `docs/screenshots`, plus technical write-ups (sources at the end):
1. **The overworld is real 3D.** Low-poly maps with low-resolution pixel textures, seen through a perspective camera
   tilted about 35-45°: nearly isometric in towns, with strong perspective in a few showcase streets. Characters are
   camera-facing pixel billboards about 26 px tall with a faint ellipse shadow. Trees and interiors are 3D too. It
   renders at the DS's low resolution with nearest filtering and no anti-aliasing.
2. **Battles.** Pokémon animate all the time (stretch and skew; status tints; slower when asleep or low on HP), the
   back sprite is large in the foreground, and the camera zooms in and out on throws and attacks.
3. **Richer colour and light.** Shading baked into textures, soft shadows, time-of-day tint.
4. **Interface.** Dark translucent HUD panels, a rounded dialogue box, and a touch command screen under the battle
   (big action buttons, type-coloured move buttons).
5. **Special camera angles** in showcase places (bridges, city avenues).

**Decisions taken with Paulo (2026-12-12)**
- Overworld: **full 3D maps**. Buildings, cliffs and bridges become low-poly models, and camera swings are possible.
- Art: **extend the Python generators** in `art/` (written by agents), as in the GBA upgrade.
- Battles on upright phones: **a touch command panel below the battle view**. Landscape and desktop keep in-picture menus.
- Pokémon sprites and cries:
  - **Public builds** get generated, original assets.
  - **Dev (debug) builds** always include the official sprites and cries that the existing personal import tools have
    put in `assets-local/`, so Paulo can compare against the official games.
  - The import tools themselves are not changed (see "Not planned").

**Style reference only** (the same rule as `docs/gba-graphics-spec.md` §8 and `docs/ART_STYLE.md`):
- Nothing is ripped, traced, recoloured or converted from Nintendo, Game Freak or Creatures material.
- No reference images are committed (the repo is public).
- All new art is original, CC0 and listed in `assets/ATTRIBUTION.json`.
- BW2's own identity is not copied: its HUD box shapes, hexagon move buttons, C-Gear, VS splash, Join Avenue floor,
  Unova landmarks and characters.
- Generic DS-era techniques are used freely: tilted 3D camera, billboards, blob shadows, battle camera, large back
  sprite, translucent panels, rounded speech boxes.

## Target look (camera numbers confirmed by the Phase 0 spike)

| Item | Target |
|---|---|
| Logical screen | Stays 256×224. The DS screen is also 256 wide, and a 256×192 re-layout gains little (as the GBA spec's D1 found). On upright phones the 256×192 touch panel sits below it. |
| 3D output | Into the existing 256×224 framebuffer (add a depth buffer). Nearest texture filtering, no mipmaps, no anti-aliasing: DS-style crisp low-resolution 3D. |
| World unit | 1 unit = 1 tile = 16 texels. Ground faces reuse today's 16×16 metatile art (`MetatileTable.compose`). |
| Default camera | Perspective, **pitch 55° and vertical FOV 20°** (approved by Paulo 2026-12-22 from the Phase 0 spike: the player stays visible near tall roofs, and p95 frame time was 3.395 ms vs 4.138 ms at 45°/20° and 1.950 ms for 2D, 600 frames under Xvfb software GL). Distance is set so 1 unit = 16 px at the player's depth: `d = 224 / (2·16·tan(fov/2))`, about 40 units at 20°. The camera eases toward the player and keeps the player's sprite pixel-snapped at the screen centre. |
| Visible area | At least today's 16×14 tiles around the player, so on-sight trainers, items and NPCs stay on screen. |
| Characters | Camera-facing billboards made from today's 16×32 sheets: alpha-tested (art alpha is 0/255), depth-tested, with an ellipse blob shadow. |
| Geometry | Low-poly. Each texture region has at most 15 colours plus transparency (the 16-slot palettes from GBA P1). Light is baked from the upper left, and geometry has no outlines (sprites keep theirs). |
| Heights | Cliffs and walls raised 1-2 units, ledges a 0.5-unit step, water surface 0.25 below its banks, bridge decks raised with rails. |
| Light | Today's time-of-day multipliers (`OverworldScreen.lightTint`) become the 3D ambient colour. Lit windows glow at night (drawn after the tint). Interiors and caves stay untinted. |
| Battle | Foe sprite at 1×. Back sprite at 2× when its canvas is ≤ 64 px, else 1.5×, bottom-left and partly behind the message box. Constant idle animation; camera zoom 1.0-1.3 with parallax. |

## Approach

### Overworld: a 3D scene built from the existing maps (render-only)
- Movement, collision, warps, scripts, encounters and the progression checker stay on the 2D tile grid. 3D is only
  how it is drawn, and the engine module is not touched.
- **Kit**, generated by a new `art/kit3d.py`:
  - A texture atlas, plus one libGDX G3DJ model file (libGDX's own JSON format, loaded by `G3dModelLoader` in gdx core)
    with one node per piece.
  - `kit.json`, which gives every metatile name a render kind:
    - `flat`: a quad carrying the tile's art.
    - `block`: a raised box with top and side textures and a height.
    - `prop`: a model piece (tree, rock, sign, fence, lamp, statue, furniture).
    - `step`: a ledge or stairs.
    - `bridge`.
    - `water`: sunken and animated.
    - `part`: claimed by a neighbouring piece (`tree_top`, roof tiles). An orphaned part is a compile warning and falls back to `flat`.
  - `kit.json` also maps every prefab id to a building model.
  - Today about 95 of the 207 metatiles are flat ground. About 110 need pieces.
- **Compiler** (`:tools:compileMaps`, `MapCompilerTool.kt`):
  - It writes building placements (prefab, x, y) into the compiled map. A map is 3D-ready only when every tile on it
    has a kit mapping **and** the map file has an explicit `render3d` line (per-map opt-in; mapping alone never turns
    a map on, because maps such as `rival_house` and `ashfall_house` share identical layouts). `render3d` on a map with
    incomplete coverage is a compile error.
  - It reports coverage per map in `reports/world-compile.json` and a short `reports/3d-coverage.md`.
- **Migration rule (my call).** The 48 edge-connected maps form one long chain, so waiting for whole regions would
  block the pilot. Instead:
  - Walking across an edge between a 3D map and a 2D map plays a short fade, because the two views cannot blend.
  - Seen from a 3D map, the visible strip of a neighbour that is not yet converted is drawn as flat quads of its 2D art.
  - Both go away once Phase 4 converts every map. Door warps fade already.
- **Runtime**, a new package `core/src/main/kotlin/pkmn/game/gfx3d/`:
  - `MapScene` merges the kit instances for the map and its connected neighbours with `ModelCache`. Animated tiles
    get their own material, with frames switched by `TextureAttribute` UV offset; lit windows are separate quads.
  - `WorldCamera` holds a profile (pitch, fov, distance, yaw) and handles following, easing, pixel snap and the existing `shake`.
  - Billboards use `DecalBatch`: actors, item balls, obstacles, event Pokémon, shadows and the grass-feet overlay.
- **`OverworldScreen.draw`** runs the 3D pass when the map is 3D-ready and the new `Options.overworld3d` is on.
  Otherwise today's 2D code runs unchanged. The 2D overlays are drawn over either: weather, fades, the
  darkness/Flash circle at the player's projected position, banners, text boxes and menus.
- **Upscaling is unchanged.** The 3D pass renders into the same low-resolution framebuffer, so the existing integer
  and sharp upscale paths (`PkmnGame.kt:200-216`) work as they do now.
- **Occlusion (my call).** The maps were designed top-down, so walkable tiles sit behind buildings and trees. A
  character hidden behind geometry is drawn as a dark silhouette through it (a second pass with an inverted depth
  test). Buildings stay modest, at most 2.5 units tall.
- **Default (my call).** `Options.overworld3d` is a tri-state (unset, on, off): unset means the platform default
  (on for desktop, off on Android until the device checklist passes), and only an explicit choice in the options
  screen is stored as on or off. `saveOptions()` writes every field (`encodeDefaults = true`), so a plain Boolean would
  freeze Android's `false` into every saved file and a later default change would never reach existing installs. The
  rollout does include existing installs: unset follows the new default, explicit choices are preserved. Tests cover
  loading old files without the field, and upgrades keeping explicit on and off.
- **Heights** start from tile kinds alone (ground at 0). An optional per-map height layer comes in Phase 4.

### Battle: the 2D scene gets a camera and animation
- **Camera.** A `BattleCamera` (zoom 1.0-1.3 plus pan, eased) applies only to the scene layers: backdrop, platforms,
  sprites and effects. The HUD, message box and panel stay fixed. Camera clips `cam_intro`, `cam_attack`, `cam_hit`
  and `cam_throw` take their timings from `assets/anim/battle.json` (hand-authored, listed in the asset manifest).
  Zoom never goes below 1.0, so today's 256×160 backdrops still fill the screen. At 1× there are no spare pixels, so
  each layer's pan is clamped to its margin at the current zoom (`size·(zoom−1)/2`, scaled by that layer's parallax
  factor), or the layer is drawn oversized; no offset can expose an edge.
- **Parallax.** `art/battle.py` also writes each backdrop as `sky` and `ground` layers, which move at different
  rates. The single image stays as the fallback.
- **Idle animation.** Procedural for every sprite (placeholder or locally imported), seeded per species so it is
  deterministic. There are three profiles:
  - Breathe: vertical scale ±2%, anchored at the feet.
  - Bob: ±1-2 px, for Levitate or floating species.
  - Sway: rows shifted ±1 px, for tall silhouettes.
  Sleep halves the speed, freeze stops it, and it slows below 25% HP. Poison, burn and paralysis throb using the
  existing `StatusFx` tints. REDUCE MOTION and BATTLE ANIM OFF switch it off.
- **HUD and message box.** New original 9-slices in `art/ui.py`: dark translucent panels with light text, in our own
  outline shape. HP bar colours and thresholds follow `UI_SPEC.md` §2.5.

### Touch panel (upright phones, battles only)
- **Layout.** `DisplayLayout` gives the area below the game view to a 256×192 panel, drawn from its own nearest
  framebuffer at the largest whole-number scale that fits. The D-pad and A/B buttons are hidden while it shows.
- **Contents.** One button per entry of `BattleMenus.actions(hasGimmick, link)`: labels, order and tap targets come
  from it, never hard-coded. A normal battle gives FIGHT, PKMN, PACK, RUN; a link battle has no bag and its RUN is
  FORFEIT, which opens a confirmation prompt (the panel shows that prompt too). FIGHT is the largest button. Moves appear as four buttons coloured with the
  canonical type ramps (`art/palettes.py`), each with its type icon and PP, plus Back. There is also a gimmick toggle,
  yes/no prompts and the Shift prompt. Shapes and layout are original, with no hexagon-ended buttons.
- **Input.** It drives the same menu state as `BattleMenus`, and a keyboard or gamepad cursor shows on it. A tap when
  no choice is pending counts as A. The bag and party screens stay in the game view until Phase 7.
- **Overlays without panel support (my call).** While the bag, party or summary screen, or any other overlay the panel
  doesn't implement, is open, the panel is hidden and the D-pad and A/B return, because those are driven by the D-pad
  today. The rule is generic: the panel is active only while `BattleScreen` itself owns input. The known overlay is
  the forget-a-move menu that `MoveLearnFlow.offer` opens when a Pokémon already knows four moves (Up/Down, A, B).
  Phase 1 tests, in portrait, both replacing a non-first move and cancelling.

## Phases

Each phase ships as one or more PRs (PKM issues), each green on the CI gates. Phases 1 and up each start with a
detailed implementation plan (superpowers:writing-plans). Model routing follows the repo CLAUDE.md: Sonnet
implementers for features, UI, tools and maps.

**Phase 0: spec and spike (this session, after approval)**
1. Write `docs/ds-graphics-spec.md` from this plan: decisions, target look, kit and compiler formats, phases with
   acceptance criteria, licence note and research sources, with no images. Add a one-line pointer at the top of
   `docs/ART_STYLE.md` and in `docs/REPO_MAP.md`.
2. Commit on `claude/cool-goodall-emrhr5`, push, open a ready-for-review PR and subscribe to its activity.
3. Build a throwaway spike in a separate local worktree (never pushed or merged):
   - The starting town in 3D on desktop: ground quads from the existing tile art, buildings as boxes textured with
     today's wall and roof tiles plus roof prisms, simple tree canopies, and the player and NPCs as billboards.
   - Pitch and FOV switchable from desktop flags.
   - Screenshots under Xvfb for 4-6 camera combinations, a mock-up of a battle camera push-in, and the `perf` frame time.
4. Send Paulo the screenshots and numbers. His choice of camera numbers and approval of the look gate Phase 2.
   Phase 1 does not depend on it.

**Phase 1: battle presentation (2D, independent of Phase 2)**
- Scope: idle animation, the enlarged back sprite, `BattleCamera` with its clips, parallax backdrops, the HUD and
  message box restyle, and the touch panel.
- Acceptance:
  - The battle visual baselines are regenerated deliberately and reviewed.
  - New scenes: `battle_cam_attack` (fixed step, mid-clip), `portrait_battle_actions` and `portrait_battle_moves`.
  - Tests show that REDUCE MOTION and BATTLE ANIM OFF give the static wide shot, that the idle profile choice is
    deterministic, and that panel hit areas map to the same actions as the keyboard.
  - Camera tests cover extreme pan offsets per layer and the transition back to 1×.
  - Panel tests cover portrait link battles with and without a gimmick, and cancelling and confirming a forfeit.
  - `BattleFlowTest` (engine and core) and `AnimationPlayerTest` pass.

**Phase 1b: Pokémon sprites and cries (independent; can run alongside Phases 1-2)**
- **Dev builds.**
  - Debug variants bundle `assets-local/sprites/pokemon` and `assets-local/audio/cries` automatically whenever they
    exist. They are filled by the unchanged `:tools:importSprites`/`styleSprites`/`importCries`.
  - `-Ppkmn.bundleLocalAssets=false` leaves them out, and CI passes that explicitly.
  - The automatic default gets its own flag. The release refusal (`android/build.gradle.kts:17,131`) stays tied to
    the explicit `=true`, so local `assembleRelease`/`bundleRelease` keep working and never contain official files.
    `verifyReleaseArtifacts` is unchanged.
  - Bundling copies only the sets that exist; today the copy fails if `assets-local/sprites` is missing (line 114).
  - The existing "Do not publish it" warning prints on every bundled build.
  - Desktop runs already use `assets-local/` automatically.
- **Public builds, sprites.**
  - The runtime-generated placeholders (`PlaceholderSprites.kt`, `Silhouettes.kt`) are raised to the DS look: a 96×96
    canvas, up to 15 colours with shading ramps built from the type colours, size classes from species height,
    distinct back views, and shiny as a palette swap.
  - They stay abstract placeholders tagged with the dex number and never imitate official designs.
  - They stay generated at runtime, so the APK does not grow.
- **Public builds, cries.** Every species gets its own cry from `ChipSynth`, deterministic from the species id:
  pitch from size and weight, timbre from type. It replaces the generic blip. `CryResolver`'s order still puts
  imported official cries first, so dev builds play those.
- Acceptance:
  - Tests show that a species always gives the same sprite and cry bytes.
  - Placeholder colour and size checks pass.
  - Cry length stays within 0.3-1.2 s with no clipping, using the existing `ChipSynthTest` patterns.
  - A Gradle check shows that a debug build with a fixture `assets-local/` bundles it, a release build never does,
    and `=false` turns it off.
  - `docs/ASSET_IMPORT.md` and `docs/AUDIO.md` are updated.

**Phase 2: 3D overworld foundation and pilot region**
- Scope:
  - The library-first check (expected: `library-first: USE EXISTING DEPENDENCY - 3D overworld rendering - libGDX core g3d is already declared`).
  - The kit format and generator skeleton, the compiler pass and coverage report, and the `gfx3d` runtime.
  - A framebuffer depth buffer and `Options.overworld3d` (a new field with a default, so existing option files load).
  - Pilot region: the starting town, its interiors and Route 1, with the first real kit art. The few furniture props
    those interiors use move forward from Phase 3 batch (d) as simple pieces (my call), and Phase 3 refines them.
- Acceptance:
  - The pilot region renders in 3D on desktop with the approved camera numbers.
  - Every other map is unchanged: its baselines stay byte-identical. A test pairs `rival_house` (opted in) with
    `ashfall_house` (identical layout, not opted in): the first renders in 3D, the second stays 2D.
  - Tests cover kit mapping, eligibility, the region rule, placements from a fixture map, the camera pixel-snap maths
    and the G3DJ structure (a headless `loadModelData` parse).
  - Frame time on desktop software GL stays within budget (today: p95 3.5 ms).
  - Scene build time per map is measured in desktop automation with a live GL context (a new `scenebench` command
    next to `perf`), because `:tools:benchmark` depends on `:engine` only and cannot build a `MapScene`.
  - The APK and AAB stay within budget (`:tools:apkBudget`).

**Phase 3: kit art, in batches (generators)**
- Batches, as in GBA P5d:
  - (a) Town buildings (7 prefab models plus part prefabs), fences, signs, lamps, trees and flowers.
  - (b) Routes: ledges, cliffs and mountains, water edges, bridges, tall-grass tufts, rocks, boulders and cut trees.
  - (c) Caves, mines and ruins.
  - (d) Interiors and furniture.
  - (e) The 8 gym themes, the league and puzzle tiles.
- A new "DS 3D kit" section in `ART_STYLE.md` holds the texture rules.
- Acceptance per batch:
  - `art/build_all.py` validators pass (colours, sizes, kit references).
  - `art/style_check.py` is extended to kit textures and passes.
  - A desktop kit-gallery scene provides the screenshots.
  - The ART_STYLE review checklist is met, including two items: nothing derived from official art, and no BW2 identity elements.

**Phase 4: every map in 3D, with a height layer**
- Scope:
  - An optional `heights` block in map files (`docs/WORLD_FORMAT.md`).
  - Compiler checks: walkable neighbours differ by at most one level unless stairs or a ledge join them.
  - Conversion region by region until coverage reaches all 225 maps.
- Acceptance per region PR: the coverage report, unchanged `checkProgression` output (heights are render-only), and
  updated region baselines.

**Phase 5: camera zones (showcase angles)**
- `camera x y w h profile=<name>` lines in map files, with the profiles in `world/camera.json`; the compiler
  validates them.
- Eased blending between profiles; REDUCE MOTION keeps the default profile.
- 4-6 showcase places.
- Yaw stays within ±20° so 4-direction sprites stay readable.

**Phase 6: characters and trainers**
- Overworld sheets with 32×32 cells, more shading and more walk frames: players first, then NPC classes by how often they appear.
- Full-body trainer battle sprites with a throw sheet.
- `ContentValidator.validateCharSheets` and `Assets.character` are updated to match.

**Phase 7: UI, menus and font**
- A rounded dialogue box with an optional speech tail.
- A taller proportional DS-era font (`art/font.py`), with the text-wrap checks rerun.
- Party, bag and summary on the touch panel on upright phones.
- A menu restyle per `UI_SPEC.md`.

## Not planned (could come later)
- Seasons; they could be added later as texture variants.
- A 3D battle stage and low-angle shots; 3D cutscenes; animated close-up conversation portraits; double battles.
- Hand-drawn animation frames for each species (1,025 species plus forms): the procedural idle covers them all.
- A 256×192 re-layout.
- Any use of BW2 assets. This includes updating the official sprite and cry import tools (`:tools:importSprites`,
  `styleSprites`, `importCries`) to bring in BW-era sprites or cries (declined 2026-12-12: no tooling that recreates
  a specific game's art or audio). The tools stay as they are. Phase 1b changes only when debug builds bundle what
  they import, and the new battle presentation works with those sprites.

## Critical files
- `core/src/main/kotlin/pkmn/game/PkmnGame.kt`: framebuffer depth buffer, the panel framebuffer and drawing; `DisplayLayout.kt`; `input/Input.kt` (`TouchControls`).
- `core/src/main/kotlin/pkmn/game/overworld/OverworldScreen.kt`: `draw()` (line 832) gets the 3D branch.
- New `core/src/main/kotlin/pkmn/game/gfx3d/`; `gfx/Assets.kt` loads the kit and layered backdrops.
- `core/src/main/kotlin/pkmn/game/battle/BattleScreen.kt`: `draw()` (725), `drawMon()` (818), the HUDs (880/893) and the menus (960-984). Also `BattleBackdrop.kt`, `BattleMenus.kt`, `StatusFx.kt`, and new `BattleCamera.kt` and `BattlePanel.kt`.
- `engine/src/main/kotlin/pkmn/engine/save/GameState.kt` (`Options`) and `screens/FrontEnd.kt` (`OptionsScreen`).
- Phase 1b:
  - `android/build.gradle.kts` (lines 11-17, 105-133) and `.github/workflows/ci.yml` (line 59).
  - `core/src/main/kotlin/pkmn/game/gfx/PlaceholderSprites.kt` and `Silhouettes.kt`.
  - `core/src/main/kotlin/pkmn/game/audio/` (`ChipSynth.kt`, `CryBank.kt`).
  - `docs/ASSET_IMPORT.md` and `docs/AUDIO.md`.
- `tools/src/main/kotlin/pkmn/tools/MapCompilerTool.kt`, `ContentValidator.kt`, `AssetManifestTool.kt` and `PerfBench.kt`.
- `art/kit3d.py` (new), `art/battle.py`, `art/ui.py`, `art/build_all.py`, `art/style_check.py`, `art/palettes.py`; `assets/anim/battle.json`.
- `desktop/automation/scenes/*.txt` (new scenes) and the `docs/screenshots/` baselines.
- Docs: `docs/ds-graphics-spec.md` (new), `ART_STYLE.md`, `WORLD_FORMAT.md`, `UI_SPEC.md`, `SCREENSHOTS.md`, and `STATUS.md` (its numbers only from commands).

## Reuse
- libGDX core 1.13.5, already declared: `PerspectiveCamera`, `ModelBatch`, `ModelCache`, `DecalBatch` +
  `CameraGroupStrategy`, `G3dModelLoader`, `Environment`/`ColorAttribute`. No new dependency.
- `MetatileTable.compose` (`gfx/Metatiles.kt`) builds the ground textures, and `Assets.character` supplies the sprite frames.
- `ctx.lightTint()`/`lightPhase()`; `AnimationPlayer`, `Clip` and `Ease` with `assets/anim/battle.json`;
  `BattleBackdrop.idFor` and the night tint.
- `DisplayLayout.compute` and `TouchControls.layout`; `Options.reduceMotion` and BATTLE ANIM OFF.
- `tools/visual/run_scenes.sh` with `ScreenshotCompare`; the automation `fixedStep`, the `perf` command and `:tools:benchmark`.
- `art/palettes.py` (16-slot palettes, type ramps) and `art/pixlib.py`.

## Verification (every phase, the same as CI)
1. `./gradlew :tools:buildArt`, then `scripts/gates.sh content` (`compileMaps`, `checkProgression`,
   `validateContent`, `buildAssetManifest`), then `git diff --exit-code -- assets/`.
2. `scripts/gates.sh test` (`:engine:test :core:test :tools:test`), with logs in `build/gates/*.log`.
3. `./gradlew :android:assembleDebug` and `./gradlew :tools:apkBudget`.
4. `tools/visual/run_scenes.sh` under Xvfb: new scenes plus deliberate baseline updates, with screenshots attached to
   the PR. Unconverted maps must stay byte-identical. Changed baselines are refreshed in the same PR from the CI
   `visual-screenshots` artifact (as PKM-89 did). The reviewer named in the ART_STYLE checklist (Designer, then CEO
   for pilots) accepts them.
5. Performance: the desktop `perf` automation (frame time) and a `scenebench` automation command (scene build per map, live GL).
6. Android: there is no emulator here (no KVM) and no device. Runtime on Android stays unverified, is recorded in
   STATUS "Known issues", and goes on a device checklist like `docs/LINK-HARDWARE-CHECKLIST.md`. Checklist targets
   (my call) on a minSdk-24-class phone: 60 fps aimed for, 30 fps minimum, and a scene build of at most 100 ms per map.
7. Licence: `buildAssetManifest` reports 0 errors, new files are CC0 in `ATTRIBUTION.json`, and the review checklist is met.
8. For Phase 0 itself: the PR is open with the spec, the spike screenshots and frame time are reported, and
   `~/claude-config/cloud/sync.sh push` runs before the final report (its line is stated). Claude only: Codex has no such script and skips this.

## Risks
- **Scope.** Full 3D across 225 maps plus about 110 tile types of generated 3D kit is several times the GBA upgrade.
  Mitigations: a pilot region, conversion gated on coverage, and the 2D path kept per map and behind the option.
- **Android.** GLES2 performance and driver quirks can't be tested here. The 2D option is the escape hatch, plus a
  device checklist.
- **Pixel stability under perspective** (texture swimming, shimmer in the distance). Kept small by the narrow FOV,
  the pixel-snapped camera and the low-resolution framebuffer, as on the DS.
- **Visual baselines from software GL** may differ between Mesa versions (local versus the CI runner). Watch the
  first CI `visual` run and add a tolerance to `ScreenshotCompare` only if it is needed.
- **The generators' detail ceiling** for 3D textures. Any file can later be swapped for hand-drawn art that meets the same spec.
- **Debug APKs built on Paulo's machine will contain official sprites and cries.** They must never be shared. The
  build warns every time, and release variants stay guarded.
- **Concurrent edits** to the large `BattleScreen.kt` and `OverworldScreen.kt`. One implementer per file set; Phases
  1 and 2 touch different files.

## Calls I made (please check)
- BW2 is a style reference only: original art, and none of BW2's identity elements.
- The screen stays 256×224.
- The battle stays 2D, with a camera.
- Migration fades at 3D/2D edges.
- Silhouettes for hidden characters.
- 3D starts off on Android until the device checklist passes.
- The kit format is G3DJ.
- The pilot is the starting town, its interiors and Route 1.
- Seasons are not planned.
- Public placeholders and cries stay generated at runtime (no APK growth).
- Debug builds bundle official files only when `assets-local/` exists, and CI turns that off explicitly.

## Sources (research, 2026-12-12)
- https://mjakeman.substack.com/p/recreating-the-25d-effect-from-pokemon (45° camera, billboards, pixel textures, nearest filtering)
- https://www.dragonflycave.com/bwchanges.aspx (animated battle sprites, battle camera zoom, camera angles, seasons)
- https://serebii.net/black2white2/pics.shtml (BW2 screenshots: town, city street, battles, move menu)
