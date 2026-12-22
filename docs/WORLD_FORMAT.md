# World source format

World content is authored as text under `world/` and compiled by `./gradlew :tools:compileMaps`
into `assets/maps/*.json`, `assets/world/*.json` and `assets/scripts/`. The compiler validates every
cross-reference (maps, warps, trainers, scripts, items, species, tiles) and writes `reports/world-compile.json`.
The build fails on errors.

Coordinates are tile coordinates, `x` to the right, `y` downward, origin at the top-left. Tiles are 16×16 px.

## `world/legend.txt`
Default character → tile-name mapping shared by all maps (`<char> <tile>` per line). Maps may override it.
Tile names come from `assets/gfx/tiles/world.json`. The special tile `water@auto` is autotiled into
`water`, `water_n/s/e/w`, outer corners `water_ne/nw/se/sw` and inner corners `water_ine/inw/ise/isw`.
Autotile families are declared in `world/autotiles.json` (`auto` tile, `members`, `center`, `edge`, `outer`, `inner` tile names).
The compiler computes an 8-neighbour mask (diagonals count only when both adjacent orthogonals are members; 47 distinct masks,
`tools/.../Autotile.kt`) and replaces the family's `auto` tile with the resolved tile; a resolved tile missing from the sheet is a
compile error. Families: `water` (`water@auto`, in the legend as `~`) and `path` (`path@auto`, not yet in the legend).

## `world/prefabs.txt`
Available prefabs: `house`, `house_blue`, `house_big`, `lab`, `center` (Pokémon Center, door at 2,2),
`mart` (door at 1,2), `gym` (door at 2,3), `grove` (a thicket of trees with a `forest_entrance` gap, door at 2,2: the way into a forest).
Part-specific prefabs live in `world/prefabs/*.txt`. A building's door tile must match what is behind it, see "Entrances" below.

Multi-tile stamps (buildings). Rows list tile names; `_` keeps the underlying tile. `door x y` marks the
door offset used by `building ... -> target`.
```
prefab house
roof_l roof_m roof_m roof_r
wall_l wall_window door wall_r
door 2 1
end
```

## Map files `world/maps/<id>.map`
```
map route1                      # id (defaults to file name)
name "Route 1"                  # display name
location "Route 1"              # region-map location (interiors use their town's name)
music route_early
environment grass               # battle background: plain grass cave water sand snow indoor building
weather none                    # none rain snow sand fog
indoor                          # flag: interior (no weather, no fly)
class forest                    # optional destination class used to pick entrance tiles (see "Entrances"); default: inferred
dark                            # flag: needs Flash for full visibility
region 12 20                    # region map cell (8 px cells on the 256×224 region map)
fly 9 12                        # fly landing tile (towns/cities only)
encounters route1               # encounter table id (or none)
onenter route1_enter            # script run on every entry
tags powerspot fullmoon         # free-form tags (powerspot enables Dynamax; pokecenter; gym; boulder_reset restarts Strength boulders on every entry; ...)
connect north hometown 0        # seamless edge connection: direction, map, offset (tiles)

legend                          # optional per-map overrides
X rock
end

layout                          # one character per tile, rows of equal length
TTTTT::TTTT
T...,,::..T
end

building house 2 2 -> home_1f 3 7       # stamp prefab at x,y; door warps to map x y [facing]
building center 10 4 -> center_route1 4 7
tile 5 5 sign                           # single-tile override
warp 4 7 -> hometown 6 9 down           # warp tile (door/stairs/mat/cave entrance)
warp 4 7 -> @back                       # return to where the player entered this map from (shared interiors)
npc girl 6 8 sprite=lass face=down move=wander text="Hi!"   # move: static | look | wander | path:udlr
npc mom 3 4 sprite=mom script=home_mom hideif=some_flag showif=other_flag
trainer route1_joey 4 10 sprite=youngster face=right sight=4   # (sight>0: challenges on sight, range = the screen; 0: never) trainer id = npc id unless trainer=<id>
sign 3 4 text="ROUTE 1"                 # or script=<id>
item potion1 8 9 potion 1               # visible item ball (id is local to the map; the pickup flag is item:<map>_<id>, globally unique)
hidden ether1 12 3 ether                # hidden item (found by interacting; never on water, PC, TV, bookshelf, sign, NPC or obstacle tiles)
trigger 9 0 2 1 script=leave_town unless=got_starter if=other_flag   # step-on trigger area x y w h
obstacle 5 5 cut flag=cut_route1_1      # cut | smash | boulder: object drawn over the ground tile; place it on walkable ground
```
## 3D rendering and compiled placements

Every map carries a standalone `render3d` line, which opts it into the perspective renderer; a map without it draws in 2D.
Moving, scripts, collision and warps always use the tile grid. The 3D OVERWORLD option can override the platform default (AUTO:
3D on desktop and in Android debug builds, 2D in Android release builds).

`./gradlew :tools:buildArt` writes `assets/gfx/kit3d/kit.json`: `tiles` gives every metatile one piece, and `buildings` gives every
prefab id its footprint (`"WxD"`). The geometry is built at runtime from each tile's own art, so there are no model files.
`art/kit3d.py` classifies the tiles by name and fails on a name no rule covers.

| Kind | Rendering |
|---|---|
| `flat` | the tile on the ground, animated if the tile is |
| `water` | sunk by `height`, with banks against the land |
| `block` | a wall of `height`: `top` art (or its own) on top, its own art on the sides |
| `box` | furniture: a `width` x 1 box of `height` with a dark line along its edges; `top` may name one of the kit's `colours` |
| `chair` | a walkable seat on legs with a back on the side away from its table, in the kit's `colours` |
| `table` | a top on legs in the kit's `colours`, joined to the tables next to it; items on it rest on the top |
| `card` | the object cut out of the art (flood fill from the border over its `ground`) with its silhouette darkened, `height` tall and `depth` thick |
| `gate` | the whole art upright at the back of a walkable entrance tile |
| `step`, `bridge` | a low ledge; a deck with rails |
| `part` | belongs to a prefab (drawn as part of its house) or to the `owner` tile at (`dx`, `dy`) |

Furniture and objects (not trees) darken the floor beneath them, so they stand out from a floor of their own colour.
Gym maze walls are only half a tile high: a whole one would hide the path behind it.

A prefab stamp becomes a house: its leading roof rows make a pitched roof, its other rows the front wall, so doors, windows and
signs stay where the art has them. Windows glow at night.

### Heights

An optional block raises tiles for the 3D view only, one digit per tile in levels of half a tile (`.` is 0):

```
heights
000111
end
```

Walkable neighbours may differ by at most one level unless one of them is stairs or a ledge.

### Camera zones

`camera x y w h profile=<name>` eases the camera to the angle named in `world/camera.json` (`pitch` 40-65, `fov` 15-30,
`yaw` -20 to 20) while the player is inside the rectangle. REDUCE MOTION keeps the default angle. A tile stays 16 px at the
player's depth in every profile.

`./gradlew :tools:compileMaps` writes `render3d`, `buildings`, `heights` and `cameras` into each compiled map, the coverage per
map into `reports/world-compile.json` and `reports/3d-coverage.md`, and fails an opted-in map that uses a tile or prefab the kit
does not know.

### Desktop scene and build timing

Run the test scene under Xvfb from the repository root with a JDK. The test entry point reads
`scenebench [map ...]` as its first command once the GL thread reaches the overworld, then hands
the rest of the script to desktop `Automation`. It times a fresh `MapScene` per selected map with
the kit and map data already loaded. With no arguments it visits all opted-in maps in the campaign
index. This command is specific to the test entry point. The normal desktop launcher and the
Android build have no fixture on their classpaths.

```sh
./gradlew :desktop:installDist
(
  cd assets
  f=../tools/src/test/resources/gfx3d
  xvfb-run -a -s "-screen 0 1024x768x24" java -cp "../desktop/build/install/desktop/lib/*:$f" \
    "$f/SceneAutomation.java" "$f/scene.txt" ../build/kit-scene
)
```

The first `perf` sample uses the desktop default. The script selects OFF in the options menu for the
second sample at the same spot, then selects ON and checks the night view and a mixed edge.
`MapCompiler3dTest` verifies that the fixture JSON matches compilation of `kit_test.map`.

## Entrances

A warp tile must look like the place it leads to: a house door must not open into a forest, a cave mouth must not open
into a shop. The engine classifies tiles and maps in `engine/.../world/Entrances.kt` and the compiler rejects a warp whose
tile does not match its destination (and a warp on a tile that is not a warp tile; a warp on a wall that a `tileif` turns
into a warp tile is a valid *gated* warp).

Entrance tiles (all walkable warp tiles): `door` (house), `building_door` (hall, league), `center_door`, `mart_door`, `gym_door`,
`cave_entrance`, `forest_entrance` (a path gap between trees), `ruins_entrance`, `mine_entrance` (timber frame), `tower_door`,
`gate_door` (gatehouse passage), `stairs_*`, `cave_ladder`, `rug_mat` (inside: the way out). Legend characters: `N` forest_entrance,
`A` ruins_entrance, `J` mine_entrance, `O` tower_door, `C` gate_door, `Q` building_door (a map's own `legend` may reuse them).

A map's class is the explicit `class <name>` line (`house building center mart gym lab cave forest ruins mine tower gate other`,
serialized as `MapData.zoneClass`) or, without it, inferred from environment, tags, music and name (cave maps: cave, or mine / ruins /
tower by name; indoor maps: center, mart, gym, lab, tower, gate or house; building environment: building; `forest` music or a
wood/glade/grove name: forest; any other outdoor map is open air). Use `class` where the inference is wrong (a league hall that
carries the `pokecenter` tag, a tower roof that is outdoors).
Docs: `docs/WORLD_VALIDATION.md`. Audit: `./gradlew :tools:auditEntrances` writes `reports/entrances.{json,md}`.

Edge connections must be reciprocal (north of A = south of B with the negated offset).
Movement rules come from tile names (see `TileRules` in `engine/.../world/WorldModel.kt`): trees, walls,
roofs, counters etc. are solid; `tall_grass` triggers encounters; `water*` needs Surf; `ledge_s/e/w`
can be jumped in that direction; `door`, `*_door`, `*_entrance`, `stairs*`, `rug*`, `cave_ladder` are warp tiles.
`./gradlew :tools:auditItems` checks that every item can be picked up (see `docs/WORLD_VALIDATION.md`).

## Trainers `world/trainers/<file>.txt`
```
class youngster "Youngster" payout=16 music=battle_trainer portrait=youngster gender=m

trainer route1_joey
  class youngster
  name "Joey"
  ai 1                          # 0 random, 1 basic, 2 smart (switching), 3 boss
  intro "Hey! Let's battle!"
  defeat "Aw, man!"
  after "I'll train harder!"
  gimmicks mega                 # mega zmove dynamax tera ultraburst (dynamax only works on powerspot maps)
  items fullrestore=2 hyperpotion=1
  music battle_gym_leader
  prize 2000                    # optional override (default: class payout × highest level)
  mon rattata 4 moves=tackle,tailwhip item=oranberry ability=H nature=adamant ivs=31 evs=0,252,0,0,4,252 tera=Normal gmax shiny nick=Ratty
  mon pidgey 3
end
```
Omitted moves default to the last four level-up moves. Omitted IVs scale with level.

## Encounters `world/encounters/<file>.txt`
```
encounters route1
  rate grass 25                 # chance per step out of 256 (defaults: grass 25, cave 12, surf 10, rods 255)
  grass morning pidgey 2-4 30   # <method> <time> <species> <min-max> <weight>
  grass day sentret 2-3 30      # time: any | morning (4-10h) | day (10-18h) | night (18-4h)
  grass night hoothoot 2-4 30
  surf any tentacool 15-20 60
  oldrod any magikarp 5-10 100  # methods: grass cave surf oldrod goodrod superrod rocksmash headbutt
end
```

## Shops `world/shops.txt`
`shop <id> pokeball potion antidote superpotion=750 ...` (optional `=price` overrides; `tm:<move>` sells TMs).

## Move tutors `world/tutors.txt`
`tutor <id> icepunch icywind ...` defines the list a script opens with `movetutor <id>`. A Pokémon can learn a listed move if its learnset (or a pre-evolution's) allows it as a TM/tutor or level-up move. Unknown moves and unknown tutor ids are compile errors.

## Quests `world/quests.txt`
```
quest main_story "The Crystal Bell" main
  desc "Discover what Team Eclipse wants with the old bell."
  step "Visit the Professor's lab."
  step "Earn the first badge."
end
```

## `world/campaign.json`
Title, region, start position, badge list (number, name, leader, city, type, levelCap) and settings.

## Scripts
See `docs/SCRIPTING.md`.
