"""Named GBC-style palettes for Pokemon Crystalline (region: Tessera).

Rules (see docs/ART_STYLE.md):
  * Every palette has exactly 4 colours, ordered lightest (index 0) -> darkest (3).
  * Every channel is a multiple of 8 (the GBC has 5 bits per channel).
  * A single 16x16 tile or sprite frame may only use the 4 colours of ONE
    palette (sprites additionally use full transparency).
  * Sprite palettes are always [white, skin/light, role colour, outline].
"""


def _c(hexstr):
    hexstr = hexstr.lstrip("#")
    r, g, b = (int(hexstr[i:i + 2], 16) for i in (0, 2, 4))
    for v in (r, g, b):
        assert v % 8 == 0, f"{hexstr}: channels must be multiples of 8"
    return (r, g, b)


def pal(*hexes):
    assert len(hexes) == 4
    return tuple(_c(h) for h in hexes)


# --------------------------------------------------------------------------
# Background / tile palettes
# --------------------------------------------------------------------------
TILE = {
    # day outdoor greens: cream, light green, green, deep green
    "outdoor": pal("F8F0C0", "98D068", "409048", "183020"),
    # flowers: white petals, grass, red petals, green
    "flowers": pal("F8F8F8", "98D068", "E04848", "409048"),
    # dirt paths: cream, tan, grass, green (path edges blend into grass)
    "path": pal("F8F0C0", "E0C890", "98D068", "409048"),
    # beach sand
    "sand": pal("F8F0C0", "F0D898", "C8A060", "583820"),
    # rocks sitting on grass: cream highlight, grass, grey, dark
    "rocky": pal("F0F0E0", "98D068", "A0A090", "303028"),
    # wooden fences / signs on grass
    "fence": pal("F8F0C0", "98D068", "B88050", "402818"),
    # lakes / sea: land, foam, water, deep edge
    "water": pal("98D068", "B8E0F8", "4890E8", "182860"),
    "waterfall": pal("F8F8F8", "B8E0F8", "4890E8", "182860"),
    "bridge": pal("F8E0B0", "D0A060", "986030", "402010"),
    # town palette: lighter path for paved squares
    "town": pal("F8F8E0", "D8D8C0", "98D068", "409048"),
    "mountain": pal("F8E8B8", "D8B070", "986838", "302018"),
    "snow": pal("F8F8F8", "D8E8F8", "98B8E8", "283868"),
    "ice": pal("F8F8F8", "B8E8F8", "70B0E0", "205078"),
    # buildings
    "roof_red": pal("F8F8F8", "F89880", "D03830", "401010"),
    "roof_blue": pal("F8F8F8", "88B8F8", "3058C8", "101848"),
    "roof_center": pal("F8F8F8", "F8A8A8", "E04050", "481018"),
    "roof_gym": pal("F8F8F8", "C8C8D8", "787898", "202030"),
    "wall": pal("F8F8F8", "E8E0C8", "A89880", "302820"),
    "wall_window": pal("F8F8F8", "E8E0C8", "68A0E8", "302820"),
    "door": pal("F8F0C0", "D8A868", "885830", "302010"),
    "glass_door": pal("E8E0C8", "B8E0F8", "5888C8", "302820"),
    "gym_wall": pal("F8F8F8", "D0D0E0", "9090A8", "202030"),
    "sign_center": pal("F8F8F8", "F8A8A8", "E04050", "202020"),
    "sign_mart": pal("F8F8F8", "88B8F8", "3058C8", "101848"),
    "sign_gym": pal("F8F8F8", "F8D850", "787898", "202030"),
    # interiors
    "floor_wood": pal("F8E0B0", "D8B078", "A07040", "402818"),
    "floor_tile": pal("F8F8F8", "D8E0E8", "A0B0C0", "404858"),
    "carpet": pal("F8D8C8", "E89880", "B05848", "401818"),
    "wall_in": pal("F8F8F0", "E8E0C8", "B0A890", "383028"),
    "window_in": pal("F8F8F8", "B8E0F8", "88A8C8", "383028"),
    "furniture": pal("F8E0B0", "D8B078", "A07040", "402818"),  # = floor_wood tones
    "tv": pal("F8F8F8", "D8B078", "5878A0", "202838"),
    "bed": pal("F8F8F8", "88B8F8", "906038", "302010"),
    "tech": pal("F8F8F8", "B8C8D8", "5878A0", "202838"),
    "plant": pal("D8B078", "88C860", "388040", "203018"),
    "heal": pal("F8F8F8", "F8A8A8", "D84050", "302830"),
    "mart_shelf": pal("F8F8F8", "88B8F8", "C88848", "302010"),
    "rug": pal("F8D8C8", "E88070", "A03838", "401818"),
    # caves
    "cave": pal("E0C090", "B08858", "785030", "281810"),
    "cave_water": pal("B08858", "88B8E8", "3870C0", "101840"),
    # gyms / special areas
    "gym": pal("F8F8F8", "C8D0E0", "8090B0", "283040"),
    "puzzle": pal("F8F8F8", "F8D850", "8090B0", "283040"),
    "ruins": pal("E8E0B0", "C0B078", "807048", "302818"),
    "league": pal("E8D8F8", "B090D8", "6848A0", "201040"),
    "dark": pal("606078", "404058", "282838", "101018"),
    # themed gym tile sets (art/gym_tiles.py); every set carries its badge colours
    # 1 Sprout: lawn, hedge, blossom, stepping stones, planter, leaf statue
    "gym_sprout": pal("C8F8A0", "88D058", "489838", "183820"),
    "gym_sprout_stones": pal("E8E0C0", "88D058", "B0A888", "305028"),
    "gym_sprout_hedge": pal("98D858", "48A030", "287828", "102810"),
    "gym_sprout_bloom": pal("F8F8F8", "F890B8", "48A030", "183820"),
    "gym_sprout_pot": pal("88D058", "489838", "C08048", "183820"),
    "gym_sprout_statue": pal("E8F8D0", "A8D890", "58B038", "205020"),
    # 2 Tide: wet stone, wave wall, dock planks, raft on water, drop fountain
    "gym_tide": pal("D8F0F8", "A8D8F0", "6098D0", "103878"),
    "gym_tide_wall": pal("A8E0F8", "3078D8", "103878", "081840"),
    "gym_tide_dock": pal("E8C890", "C09058", "885830", "402010"),
    "gym_tide_float": pal("E8C890", "B88048", "3078D8", "103878"),
    "gym_tide_statue": pal("D8F0F8", "A8E0F8", "3078D8", "103878"),
    # 3 Spark: steel plates, live circuit traces, hazard-yellow machinery
    "gym_spark": pal("B0B8D0", "707890", "384058", "101020"),
    "gym_spark_live": pal("F8F098", "F0C020", "505870", "181828"),
    "gym_spark_hazard": pal("F8F098", "F0C020", "384058", "101020"),
    # 4 Stone: flagstones, mine wall, ore vein, lantern
    "gym_stone": pal("E0D8C8", "B8A888", "786850", "282018"),
    "gym_stone_wall": pal("B8A888", "786850", "504838", "201810"),
    "gym_stone_ore": pal("E8F0F8", "988868", "4890D8", "282018"),
    "gym_stone_lamp": pal("F8E8A0", "D89830", "786850", "282018"),
    # 5 Mist: pale lavender slabs, fog, glow flowers, crystal statue
    "gym_mist": pal("F0E8F8", "D0C0F0", "9880D0", "483878"),
    "gym_mist_wall": pal("D0C0F0", "9880D0", "584890", "281848"),
    "gym_mist_glow": pal("F8F8C0", "D0C0F0", "58A070", "483878"),
    "gym_mist_statue": pal("F0E8F8", "D0B8F0", "8868C8", "281848"),
    # 6 Ember: basalt, glowing cracks, lava, crust, brazier
    "gym_ember": pal("786860", "504040", "302828", "181010"),
    "gym_ember_hot": pal("F8D880", "F07020", "504040", "181010"),
    "gym_ember_lava": pal("F8D880", "F89830", "E04018", "801008"),
    "gym_ember_crust": pal("F89830", "E04018", "504040", "181010"),
    # 7 Frost: polished ice tile, ice brick, crystal statue
    "gym_frost": pal("F8F8F8", "D0E8F8", "90D0F0", "3868B0"),
    "gym_frost_wall": pal("D0E8F8", "90D0F0", "3868B0", "102048"),
    "gym_frost_statue": pal("F8F8F8", "B8E0F8", "68A8E0", "102048"),
    # 8 Dusk: ancient violet slabs, gold runes, dragon scales, dragon statue
    "gym_dusk": pal("6858A8", "403078", "281858", "080818"),
    "gym_dusk_rune": pal("F8E8A0", "5040A0", "281858", "080818"),
    "gym_dusk_wall": pal("8068C0", "5040A0", "281858", "080818"),
    "gym_dusk_statue": pal("F8E8A0", "B09850", "403078", "080818"),
    # entrance tiles (warp doors that must look like where they lead)
    # forest path gap: tan path, light green, green, deep green
    "forest_gap": pal("E0C890", "98D068", "409048", "183020"),
    # tower door: pale stone, stone, door wood, outline
    "tower": pal("D8D8E8", "A0A0B8", "885830", "202030"),
    # gate house passage: cream, path tan, wall shade, dark
    "gate": pal("F8F0C0", "E0C890", "A89880", "302820"),
    # grand building double door: white, stone, brass/wood, outline
    "building": pal("F8F8F8", "D0D0E0", "B88050", "202030"),
}

# --------------------------------------------------------------------------
# Sprite palettes: [white, skin, role colour, outline]
# --------------------------------------------------------------------------
WHITE = "F8F8F8"
SKIN = "F8C098"
SKIN_TAN = "E0A070"
OUTLINE = "181010"


def spr(role_hex, skin=SKIN, white=WHITE, outline=OUTLINE):
    return pal(white, skin, role_hex, outline)


ROLE = {
    "red": "E03828",
    "crimson": "B82038",
    "orange": "F07820",
    "gold": "D8A020",
    "yellow": "E8C828",
    "lime": "68B830",
    "green": "389848",
    "teal": "20A098",
    "cyan": "38A8E0",
    "blue": "3868D8",
    "navy": "283890",
    "indigo": "5040B0",
    "purple": "8840B8",
    "magenta": "C83898",
    "pink": "F070A8",
    "brown": "985828",
    "tan": "C09060",
    "grey": "787880",
    "slate": "485868",
    "black": "383038",
}

# --------------------------------------------------------------------------
# UI palettes
# --------------------------------------------------------------------------
UI = {
    "frame": pal("F8F8F8", "B8C8E0", "4868A8", "181820"),
    "frame_alt": pal("A0B0C8", "405070", "202838", "101018"),
    "hp": {"green": _c("38C048"), "yellow": _c("F0C020"), "red": _c("E83820"),
           "exp": _c("3890F0"), "frame": _c("181818"), "empty": _c("F8F8F8")},
}

# Type colours (used for type_icons.png)
TYPE_COLOURS = {
    "normal": "A8A878", "fire": "F08030", "water": "6890F0", "electric": "E8C028",
    "grass": "78C850", "ice": "88D0D0", "fighting": "C03028", "poison": "A040A0",
    "ground": "D8B860", "flying": "A890F0", "psychic": "F85888", "bug": "A8B820",
    "rock": "B8A038", "ghost": "705898", "dragon": "7038F8", "dark": "705848",
    "steel": "B8B8D0", "fairy": "E898B0", "stellar": "40A8C8",
}

# --------------------------------------------------------------------------
# 16-slot palette model (docs/gba-graphics-spec.md section 2, phase P1)
# --------------------------------------------------------------------------
# Slot 0 is transparent, slots 1-15 hold up to 15 colours. Slot convention: 1 outline (darkest), 2-3 shadow,
# 4-8 base ramp, 9-12 highlight ramp, 13-15 accent. The 4-colour palettes above are a subset of this model
# (see to16), so no tile or sprite pixel changes.
SLOTS = 16

# Time-of-day multipliers: must match OverworldScreen.lightTint (core). Order is (r, g, b).
PHASES = ("morning", "day", "evening", "night")
TINT = {
    "morning": (1.0, 0.96, 0.88),
    "day": (1.0, 1.0, 1.0),
    "evening": (1.0, 0.84, 0.72),
    "night": (0.58, 0.62, 0.86),
}

# Tint groups. Only "world" (outdoor tiles) is tinted; "lit" glows at night; interiors, caves, special areas
# (gyms, ruins, league, dark) and UI are never tinted.
UNTINTED_GROUPS = ("interior", "cave", "special", "ui", "lit")
_INTERIOR = {"floor_wood", "floor_tile", "carpet", "wall_in", "window_in", "furniture", "tv", "bed", "tech",
             "plant", "heal", "mart_shelf", "rug"}
_CAVE = {"cave", "cave_water"}
_SPECIAL = {"gym", "puzzle", "ruins", "league", "dark"}
_LIT = set()  # window / lamp palettes once split out of the wall palettes (P5)


def tint_group(name):
    """Tint group of a named tile palette (a redrawn 16-colour palette 'x16' belongs to the group of 'x')."""
    if name.endswith("16"):
        name = name[:-2]
    if name in _LIT:
        return "lit"
    if name in _INTERIOR:
        return "interior"
    if name in _CAVE:
        return "cave"
    if name in _SPECIAL or name.startswith("gym_"):
        return "special"
    return "world"


def tint_rgb(c, phase):
    """Multiply one colour by the phase tint and snap to 15-bit (channels multiples of 8)."""
    return tuple(min(248, int(round(v * m / 8.0)) * 8) for v, m in zip(c, TINT[phase]))


class Palette16:
    """16 slots: slot 0 transparent (None), slots 1-15 opaque colours or None (unused)."""

    def __init__(self, slots, group="world", name=""):
        slots = tuple(slots)
        assert len(slots) == SLOTS, f"{name}: palette needs {SLOTS} slots, got {len(slots)}"
        assert slots[0] is None, f"{name}: slot 0 must be transparent"
        for c in slots[1:]:
            assert c is None or all(0 <= v <= 255 and v % 8 == 0 for v in c), f"{name}: bad colour {c}"
        self.slots, self.group, self.name = slots, group, name

    def colours(self):
        return [c for c in self.slots[1:] if c is not None]

    def tinted(self, phase):
        """Palette for a time of day. Untinted groups return themselves.

        The outline slot (1) never ends up lighter than slot 2 at night.
        """
        assert phase in TINT, phase
        if self.group in UNTINTED_GROUPS or phase == "day":
            return self
        out = [None if c is None else tint_rgb(c, phase) for c in self.slots]
        if phase == "night" and out[1] is not None and out[2] is not None and sum(out[1]) > sum(out[2]):
            out[1] = out[2]
        return Palette16(out, self.group, self.name)


def to16(p4, group="world", name=""):
    """Embed a 4-colour palette (lightest -> darkest) into the 16-slot model: darkest -> 1 (outline),
    then 2 (shadow), 4 (base), 9 (highlight)."""
    slots = [None] * SLOTS
    slots[1], slots[2], slots[4], slots[9] = p4[3], p4[2], p4[1], p4[0]
    return Palette16(slots, group, name)


PALETTES16 = {n: to16(p, tint_group(n), n) for n, p in TILE.items()}


def pal16(name, hexes):
    """Palette16 from up to 15 hex colours for slots 1..15 (slot 0 transparent); unused slots stay None."""
    assert len(hexes) <= SLOTS - 1, name
    slots = [None] + [_c(h) for h in hexes] + [None] * (SLOTS - 1 - len(hexes))
    return Palette16(slots, tint_group(name), name)


# Redrawn 16-colour tile palettes (P5d), by map-type batch. Each keeps the 4-colour family colours it replaces
# so tiles of the same family that are not redrawn yet (ledges, path edges) still sit seamlessly next to them.
TILE16 = {
    # route / outdoor vegetation: 1 outline, 2-3 shadow, 4-8 grass ramp, 9-10 cream, 11-12 trunk, 13-15 accents
    "route16": pal16("route16", ("183020", "285830", "409048", "58A850", "78C060", "98D068", "B0E080", "C8E898",
                                 "F8F0C0", "E8D8A0", "805828", "A87838", "E04848", "F8D850", "F8F8F8")),
}


def _mix(a, b, t):
    """Colour a moved fraction t towards b, snapped to multiples of 8."""
    return tuple(min(248, int(round((x + (y - x) * t) / 8.0)) * 8) for x, y in zip(a, b))


def ramp16(name, p4):
    """Expand a 4-colour family palette (lightest -> darkest) into a 16-colour one.

    Every original colour stays in the palette, so redrawn and not-yet-redrawn tiles of a family still match.
    Returns (Palette16, ramps): ramps[i] lists the slots (light -> dark) that source index i is shaded with."""
    c0, c1, c2, c3 = p4
    wanted = (
        (c0, _mix(c0, c1, 0.5)),
        (_mix(c1, c0, 0.4), c1, _mix(c1, c2, 0.4)),
        (_mix(c2, c1, 0.35), c2, _mix(c2, c3, 0.4)),
        (c3, _mix(c3, c2, 0.4)),
    )
    # outline first (slot 1), then dark -> light so the ramp reads like the 4-colour to16() layout
    colours, ramps = [], []
    for grp in reversed(wanted):
        ids = []
        for c in reversed(grp):
            if c not in colours:
                colours.append(c)
            ids.append(colours.index(c) + 1)
        ramps.append(tuple(reversed(ids)))
    ramps.reverse()
    assert len(colours) <= SLOTS - 1, name
    slots = [None] + colours + [None] * (SLOTS - 1 - len(colours))
    return Palette16(slots, tint_group(name), name), tuple(ramps)


# Town / interior / cave families redrawn to 16 colours (P5d batch 2). 'x' -> palette 'x16' built from TILE['x'].
REDRAWN = ("town", "roof_red", "roof_blue", "roof_center", "roof_gym", "wall", "wall_window", "door", "glass_door",
           "sign_center", "sign_mart", "sign_gym",
           "floor_wood", "floor_tile", "carpet", "wall_in", "window_in", "furniture", "tv", "bed", "tech", "plant",
           "heal", "mart_shelf", "rug",
           "cave", "cave_water")
# P5d batch 3: remaining route / water, dungeon, league and every gym family
REDRAWN += ("outdoor", "flowers", "path", "sand", "rocky", "fence", "water", "waterfall", "bridge", "mountain", "snow",
            "ice", "gym_wall", "gym", "puzzle", "ruins", "league", "dark", "forest_gap", "tower", "gate", "building")
REDRAWN += tuple(n for n in TILE if n.startswith("gym_") and n not in REDRAWN)
RAMPS16 = {}
for _n in REDRAWN:
    TILE16[_n + "16"], RAMPS16[_n + "16"] = ramp16(_n + "16", TILE[_n])
PALETTES16.update(TILE16)

# --------------------------------------------------------------------------
# Battle backdrops: one entry per environment, day colours (lightest -> darkest).
# slots: sky = back wall / horizon, ground = floor, platform = the two mon platforms.
# Night variants come from night_variant(); rules and checks: docs/ART_STYLE.md, art/style_check.py.
# --------------------------------------------------------------------------
BATTLE_ENV = {
    "grass": {
        "sky": pal("F0F8F8","C8E8F8","98D0F0","68A8E0"),
        "ground": pal("F8F0C0","98D068","409048","183020"),
        "platform": pal("E0F0A0","98D068","58A048","285830"),
    },
    "tall_grass": {
        "sky": pal("F0F8F8","C8E8F8","98D0F0","68A8E0"),
        "ground": pal("D8F098","68B848","307838","102818"),
        "platform": pal("C8E888","68B848","388040","183820"),
    },
    "forest": {
        "sky": pal("C8E0C0","90C090","58A068","286040"),
        "ground": pal("A8D070","509840","286830","102818"),
        "platform": pal("98C868","58A040","307030","102010"),
    },
    "cave": {
        "sky": pal("E0C090","B89060","906038","281810"),
        "ground": pal("E0C090","B08858","906038","281810"),
        "platform": pal("D0B080","B88850","906038","281810"),
    },
    "water": {
        "sky": pal("F8F8F8","C8E8F8","98D0F0","6098D0"),
        "ground": pal("E0F0F8","B8E0F8","4890E8","182860"),
        "platform": pal("E8F0F8","98C8E8","5088C8","183060"),
    },
    "snow": {
        "sky": pal("F8F8F8","E0E8F8","B8D0F0","8098D0"),
        "ground": pal("F8F8F8","D8E8F8","98B8E8","283868"),
        "platform": pal("F8F8F8","C8D8F0","88A8D8","384880"),
    },
    "sand": {
        "sky": pal("F8F0D8","F8E0A8","F0C880","D8A060"),
        "ground": pal("F8F0C0","F0D898","C8A060","583820"),
        "platform": pal("F0E0A8","D8B878","B08850","583820"),
    },
    "indoor": {
        "sky": pal("F8F0E0","E8E0C8","C0B098","383028"),
        "ground": pal("F8E0B0","D8B078","A07040","402818"),
        "platform": pal("E8D098","C09860","906838","402818"),
    },
    "building": {
        "sky": pal("F8F8F0","E8E0C8","C0B8A0","383028"),
        "ground": pal("F8F8F8","D8E0E8","A0B0C0","404858"),
        "platform": pal("E8F0F8","B8C8D8","8898B0","404858"),
    },
    "league": {
        "sky": pal("E8D8F8","B090D8","8060B8","201040"),
        "ground": pal("F0E8F8","C8B0E8","9070C8","301860"),
        "platform": pal("E0D0F8","A888D8","7858B0","301860"),
    },
    "gym_sprout": {
        "sky": pal("C8F8A0","88D058","489838","183820"),
        "ground": pal("E8F8C8","88D058","489838","183820"),
        "platform": pal("C8F0A0","70C048","409030","183820"),
    },
    "gym_tide": {
        "sky": pal("D8F0F8","A8D8F0","6098D0","103878"),
        "ground": pal("E8F0F8","A8D8F0","6098D0","103878"),
        "platform": pal("E8C890","C09058","906038","402010"),
    },
    "gym_spark": {
        "sky": pal("C8D0E0","98A0B8","687090","101020"),
        "ground": pal("F8F098","F0C020","A09040","383018"),
        "platform": pal("B0B8D0","8890A8","687090","101020"),
    },
    "gym_stone": {
        "sky": pal("E0D8C8","B8A888","907860","282018"),
        "ground": pal("E8E0D0","C8B898","A08868","282018"),
        "platform": pal("D0C0A0","A89070","806850","282018"),
    },
    "gym_mist": {
        "sky": pal("F0E8F8","D0C0F0","9880D0","483878"),
        "ground": pal("F0E8F8","D0C0F0","9880D0","483878"),
        "platform": pal("E0D0F8","B8A0E8","8868C8","483878"),
    },
    "gym_ember": {
        "sky": pal("D8B8A8","B08070","885850","181010"),
        "ground": pal("F8D880","F89830","C06020","301810"),
        "platform": pal("E0A860","C07038","905028","301810"),
    },
    "gym_frost": {
        "sky": pal("F8F8F8","D0E8F8","90D0F0","3868B0"),
        "ground": pal("F8F8F8","D0E8F8","90D0F0","3868B0"),
        "platform": pal("E8F8F8","B8E0F8","78B8E8","3868B0"),
    },
    "gym_dusk": {
        "sky": pal("A898E8","8070C8","6050A8","281858"),
        "ground": pal("B0A0E8","8068C8","6048A8","281858"),
        "platform": pal("F8E8A0","C0A860","907838","281858"),
    },
}

NIGHT_MUL = (0.72, 0.76, 0.95)  # same multiplier BattleScreen applies to its night backdrop


def night_variant(p):
    return tuple(tuple(min(248, round(ch * NIGHT_MUL[i] / 8) * 8) for i, ch in enumerate(c)) for c in p)


def _mix(a, b, t):
    return tuple(round((a[i] + (b[i] - a[i]) * t) / 8) * 8 for i in range(3))


def type_ramp(type_hex):
    """Effect/sprite starter ramp for a type: [highlight, light, main, dark], lightest first."""
    main = _c(type_hex)
    dark = tuple(round(ch * 0.5 / 8) * 8 for ch in main)
    return (_mix(main, (248, 248, 248), 0.75), _mix(main, (248, 248, 248), 0.4), main, dark)


if __name__ == "__main__":
    print(len(TILE), "tile palettes;", len(ROLE), "role colours")


# Extended 16-slot palette: slots 0-3 are the character's 4 palette roles, 4-8 are derived shades.
HI, SH = 0.28, 0.30
EXT = {"W_sh": 4, "S_hi": 5, "S_sh": 6, "P_hi": 7, "P_sh": 8}


def _mix(c, to, f):
    return tuple(int(round((a + (b - a) * f) / 8)) * 8 for a, b in zip(c, to))


def ext_palette(pal):
    """4 role colours -> 9 colours: highlight / shadow ramps for skin and role colour, grey shade for white."""
    w, s, pr, k = [tuple(c[:3]) for c in pal]
    return [w, s, pr, k, _mix(w, k, 0.22), _mix(s, w, HI), _mix(s, k, SH), _mix(pr, w, HI), _mix(pr, k, SH)]
