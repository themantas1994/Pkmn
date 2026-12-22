# DS-era graphics: work split between Claude and Codex

Plan for carrying out `docs/ds-graphics-spec.md` with two agents. Approved by Paulo 2026-12-12. The spec stays the
source of truth for scope and acceptance; this file only says **who** does each step, **in what order**, at **what
effort**, and which files each agent may touch. Codex: also follow `AGENTS.md`.

## Who does what, and why

The split follows file sets, because two agents editing `BattleScreen.kt` or `OverworldScreen.kt` at once is the
spec's main concurrency risk. It also plays to each model's measured strengths:

- **Codex (GPT-6.3 Astra): the 3D overworld track** (Phases 0, 2, 3, 4, 5). This is long, render-only, repetitive
  work: a new runtime package, a compiler pass, a generator, then 225 maps converted region by region. Astra 6.3's
  published strengths fit it: long autonomous runs (persistent mode), code migration (Vals Code Migration 89.6%,
  OpenAI's figure) and long terminal build/test loops (Terminal-Bench 4.1 67.3%).
- **Claude: the battle, asset and UI track** (the shared prep, Phases 1, 1b, 6, 7), and review of every Codex PR.
  These steps touch the release guard in `android/build.gradle.kts`, input routing and the large battle screen,
  where judgement about regressions matters more than volume.

Benchmarks above are OpenAI's own numbers and not independently verified (sources at the end).

## File ownership

| Codex owns | Claude owns |
|---|---|
| `core/.../game/gfx3d/` (new), `overworld/OverworldScreen.kt` | `core/.../game/PkmnGame.kt`, `DisplayLayout.kt`, `input/` |
| `tools/.../MapCompilerTool.kt`, `ContentValidator.kt` (kit and heights checks), `PerfBench.kt` | `core/.../game/battle/` (all), `audio/`, `gfx/PlaceholderSprites.kt`, `gfx/Silhouettes.kt` |
| `world/` (maps, `camera.json`), `art/kit3d.py` (new) | `art/battle.py`, `art/ui.py`, `art/font.py`, character art |
| `docs/WORLD_FORMAT.md`, `reports/3d-coverage.md` | `android/build.gradle.kts`, `.github/workflows/ci.yml`, `docs/UI_SPEC.md`, `docs/AUDIO.md`, `docs/ASSET_IMPORT.md` |

**Shared, by rule**
- `engine/.../save/GameState.kt` (`Options`): each agent adds only its own fields, always with a default, so old
  option files load. Codex adds `overworld3d` (tri-state, see the spec); Claude adds none in Phase 1.
- `screens/FrontEnd.kt` (`OptionsScreen`): Codex adds the one `overworld3d` row in Phase 2; Claude restyles the menu
  in Phase 7, after Phase 2 has merged.
- `gfx/Assets.kt`: Codex adds kit loading, Claude adds layered backdrops; separate functions, rebase before push.
- `art/build_all.py`, `art/style_check.py`, `art/palettes.py`: append-only registration of new generators/checks.
- `assets/`, `reports/`, `docs/screenshots/`: generated. Never merged by hand; rebase, regenerate, commit.
- `ART_STYLE.md`: Codex writes the "DS 3D kit" section (Phase 3), Claude the rest.
- `STATUS.md`: whoever lands a phase updates its rows, numbers only from commands.

## Order and timeline

```
Claude: prep PR ─┬─ Phase 1 (battle) ── Phase 1b (sprites/cries) ── Phase 6 (characters) ── Phase 7 (UI)
Codex:           └─ Phase 0 spike ─[Paulo picks camera]─ Phase 2 ── Phase 3 (a-e) ── Phase 4 (regions) ── Phase 5
```

- Claude starts now (2026-12-12) with the prep PR, then Phase 1. Codex starts at **00:23** with Phase 0.
- Phase 0 needs nothing from Claude. Phase 2 needs the prep PR merged (the depth buffer) and Paulo's camera choice.
- Phase 7 restyles `OptionsScreen` only after Phase 2 has merged. Phase 6 character sheets change
  `Assets.character`, which Codex's billboards read: Claude keeps its interface, or announces the change in the PR.
- Each agent reviews the other's PRs; neither merges.

## Effort settings for Codex (GPT-6.3 Astra)

Model: `gpt-6.3-astra` (`codex -m gpt-6.3-astra`). Set the effort per step with `/model` or `model_reasoning_effort`
in `config.toml`. Codex's config reference lists `low`, `medium`, `high`, `xhigh`, `max` and `ultra`, and says the
available levels depend on the model: check `/model` before the first step. **Persistent mode** is a separate
switch in Codex settings, not an effort level: OpenAI says it gives Astra more time than even `max` and can work
for hours. The Codex context window defaults to 272K tokens (`model_context_window` raises it to 872K).

OpenAI reports that 6.3 at `medium` has the best scores and lowest cost per task on its key benchmarks, so
`medium` is the baseline. Raise the effort only where a mistake is expensive to find later, and never use
`max`/`ultra` without Paulo's say-so (cost).

| Step | Effort | Persistent mode | Why |
|---|---|---|---|
| C0 Phase 0 spike | `medium` | off | Throwaway code, judged by eye; it ends at Paulo's camera choice |
| C1 Phase 2 runtime, compiler pass, `Options.overworld3d` | `xhigh` | off | New architecture: pixel-snap maths, silhouette depth pass, tri-state option migration, byte-identical 2D baselines. Mistakes here spread to all 225 maps |
| C1 Phase 2 pilot art and `scenebench` | `high` | off | First real kit art sets the patterns Phase 3 copies |
| C2 Phase 3 batch (a) | `high` | off | First batch fixes the generator structure and texture rules |
| C2 Phase 3 batches (b)-(e) | `medium` | on | Repeats batch (a)'s pattern; `build_all.py` and `style_check.py` validators catch errors |
| C3 Phase 4 `heights` format and compiler check | `high` | off | Format change and a new validation rule |
| C3 Phase 4 region conversions | `medium` | on | Long, mechanical migration with a coverage report and `checkProgression` as the check. Astra's strongest fit |
| C4 Phase 5 camera zones | `high` | off | Easing, yaw limit and REDUCE MOTION interactions |
| Reviewing Claude's PRs | `high` | off | Bugs only, against the spec and `CLAUDE.md` |

Persistent mode still ends each step in one PR: stop at the PR, never chain to the next step on your own.
If a step at `medium` fails the same gate twice, raise it one level and note that in the PR.

## Codex steps

Each step is one branch `codex/<phase>-<topic>` and one PR. Acceptance criteria are the spec's, restated briefly;
the spec section is authoritative.

**C0. Phase 0 spike** (spec "Phase 0", items 3-4)
- Throwaway: a local worktree, never pushed. The starting town in 3D on desktop: ground quads from
  `MetatileTable.compose`, buildings as textured boxes with roof prisms, simple tree canopies, the player and NPCs
  as `DecalBatch` billboards. Pitch (35/45/55) and FOV (15/20/30) from desktop flags.
- Deliver to Paulo: Xvfb screenshots for 4-6 camera combinations, a battle camera push-in mock-up, and the `perf`
  frame time (today p95 3.5 ms). Then stop: Paulo's choice gates C1.

**C1. Phase 2: 3D foundation and pilot region** (spec "Phase 2", "Overworld" approach)
- Library-first line in the PR: `library-first: USE EXISTING DEPENDENCY - 3D overworld rendering - libGDX core g3d is already declared`.
- `kit.json` format and the `art/kit3d.py` skeleton; the compiler pass with `render3d` opt-in, building
  placements and the coverage report; the `gfx3d` runtime (`MapScene`, `WorldCamera`, billboards, silhouette pass);
  the `OverworldScreen.draw` branch; `Options.overworld3d` tri-state with its option row; the `scenebench` command.
- Pilot: starting town, its interiors and Route 1, with the few interior props they need.
- Acceptance: the spec's Phase 2 list, including `rival_house` (3D) vs `ashfall_house` (2D), byte-identical
  baselines for every other map, frame time within budget, `:tools:apkBudget` green.
- Split into 2-3 PRs if it grows (runtime + compiler, then pilot art, then options/bench).

**C2. Phase 3: kit art, batches (a) to (e)**, one PR per batch, in order. Acceptance per batch: `art/build_all.py`
validators, extended `art/style_check.py`, a kit-gallery scene, and the ART_STYLE checklist (nothing from official
art, no BW2 identity elements).

**C3. Phase 4: every map in 3D**, one PR per region. The `heights` block and its compiler check first, then regions
until `reports/3d-coverage.md` shows 225/225. Acceptance per PR: coverage report, unchanged `checkProgression`
output, updated region baselines only.

**C4. Phase 5: camera zones.** `camera` lines, `world/camera.json`, eased blending, REDUCE MOTION keeps the default,
yaw within ±20°, 4-6 showcase places.

## Claude steps
- **P. Prep PR**: the game framebuffer gets a depth buffer, cleared every frame (`PkmnGame.kt`), so Codex never
  edits that file. No visible change.
- **Phase 1** battle presentation, in three PRs (all done 2026-12-22): (1) camera, idle motion and the larger back sprite; (2) parallax
  backdrops, HUD and message box; (3) touch panel. The parallax layers are cut from the existing backdrops in code, not
  written as extra files: `assets/gfx` has about 0.3 MB of its 5 MB budget left, and the 3D kit needs it.
- **1b** sprites and cries, **6** characters, **7** UI: as in the spec.

## Sources (checked 2026-12-12)
- GPT-6.3 Astra announcement (pricing, persistent mode, "at medium effort" claim, benchmark table):
  https://openai.com/index/introducing-gpt-6-3-astra/
- GPT-6 Astra launch: https://openai.com/index/gpt-6-astra/
- Codex models (model id, 272K/872K context): https://learn.chatgpt.com/docs/models
- Codex config reference (`model_reasoning_effort` levels): https://learn.chatgpt.com/docs/config-file/config-reference
- Codex AGENTS.md discovery (root-down chain, 32 KiB `project_doc_max_bytes`):
  https://learn.chatgpt.com/docs/agent-configuration/agents-md
- Not used as fact: pre-launch leak reports (TestingCatalog, 2026-12-10) about effort-level lists and codenames.
