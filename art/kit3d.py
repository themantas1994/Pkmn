"""3D construction kit: how every metatile is drawn in the 3D overworld. Coordinates are tiles, +Y up, +Z south.

The geometry is built at runtime (core/gfx3d) from each tile's own original pixel art, so the kit is only a table: one render
kind and its measures per metatile, plus the footprint of every building prefab.
"""
from pathlib import Path

from PIL import Image, ImageDraw

import pixlib

OUT = Path(pixlib.GFX) / "kit3d"
WORLD = Path(pixlib.ROOT) / "world"


def prefab_footprints():
    sizes = {}
    for path in [WORLD / "prefabs.txt", *sorted((WORLD / "prefabs").glob("*.txt"))]:
        name, rows = None, []
        for line in path.read_text(encoding="utf-8").splitlines():
            tokens = line.split("#")[0].split()
            if not tokens:
                continue
            if tokens[0] == "prefab":
                name, rows = tokens[1], []
            elif tokens[0] == "end":
                sizes[name] = f"{len(rows[0])}x{len(rows)}"
                name = None
            elif name and tokens[0] != "door":
                rows.append(tokens)
    return sizes


# Flat colours of the modelled furniture: dark against both the tan wood and the white tile floors, teal against the red rug.
COLOURS = dict(ink="201008", wood="8c3820", wood_light="b05430", wood_dark="5c2414", seat="28908c", counter_top="50709c")


def card(height, ground=None, depth=.25, width=1.0):
    piece = dict(kind="card", height=height, depth=depth)
    if width != 1.0:
        piece["width"] = width
    if ground:
        piece["ground"] = ground
    return piece


def classify(name):
    """The render piece of a metatile; raises for a name no rule covers, so a new tile cannot silently render flat."""
    if name.startswith("water") and name != "waterfall" or name in ("cave_water", "sea", "lava"):
        return dict(kind="water", height=-.25)
    if name == "waterfall":
        return dict(kind="flat")
    if name.startswith("ledge_"):
        return dict(kind="step", height=.25)
    if name.startswith("bridge_"):
        return dict(kind="bridge", height=.25)
    if name == "tree_top":
        return dict(kind="part", owner="tree_bottom", dx=0, dy=1, ground="grass")
    if name in ("tree", "tree_bottom", "cut_tree"):
        return card(1.6, "grass", depth=.5)
    # pieces of building prefabs; one standing outside a building is drawn as a wall block, door or sign
    if name == "door" or name.endswith("_door") or "roof" in name or name in ("wall_l", "wall_m", "wall_r", "wall_window", "gym_window") \
            or name.startswith(("center_wall", "mart_wall", "gym_wall_l", "gym_wall_m", "gym_wall_r")) and name != "gym_wall_mist" \
            or name in ("center_sign", "mart_sign", "gym_sign"):
        return dict(kind="part")
    if name.endswith("_entrance"):
        return dict(kind="gate", height=1.5)
    # bush_blossom and rock_ore fill their whole tile with the colours of the ground they grow from: cut out, little of
    # them would be left, so they stand as blocks
    if name in ("bush_blossom", "rock_ore"):
        return dict(kind="block", height=.75)
    # gym mazes have one-tile paths: walls this low leave the path behind them, and whoever walks it, in view
    if name.startswith(("puzzle_wall", "gym_wall_")):
        return dict(kind="block", height=.5)
    if "wall" in name or name in ("mountain_top", "cliff", "window_in"):
        tops = dict(cave_wall="cave_wall_top", wall_in="wall_in_top", mountain_wall="mountain_top", ruins_wall="ruins_floor")
        piece = dict(kind="block", height=1.0)
        if name in tops:
            piece["top"] = tops[name]
        return piece
    # chairs and tables are real shapes (seat, back, legs, table top) in the colours below, not their floor-toned 2D art
    if name == "chair":
        return dict(kind="chair", height=.3)
    if name == "table":
        return dict(kind="table", height=.5)
    boxes = dict(counter=.6, bookshelf=1.25, mart_shelf=1.0, bed_top=.35, bed_bottom=.35, healing_machine=.8)
    if name in boxes:
        piece = dict(kind="box", height=boxes[name])
        if name == "counter":
            piece["top"] = "counter_top"
        return piece
    if name == "sign":
        return card(1.25, "grass", depth=.08)
    if name == "fence_h":
        return card(.8, "grass", depth=.15)
    if name == "fence_v":
        return dict(kind="box", height=.55, width=.2, ground="grass")
    if name.startswith("bush"):
        return card(.8, "grass", depth=.45)
    if name in ("rock", "boulder"):
        return card(.75, "grass", depth=.45)
    if name == "cave_rock":
        return card(.75, "cave_floor", depth=.45)
    if "statue" in name:
        return card(1.4, depth=.35)
    if name.startswith("pillar"):
        return card(1.7, depth=.4)
    if name == "lamp_brazier":
        return card(1.4, "gym_floor_ember")  # cut against the plain floor: the hot one has the flame's colours
    if name.startswith("lamp"):
        return card(1.4)
    if name.startswith("plant"):
        return card(1.0, depth=.35)
    if name.startswith(("machine", "tv", "pc")):
        return card(.95, depth=.3)
    flat = ("grass", "flowers", "path", "tall_grass", "sand", "snow", "ice", "void", "rug", "rail", "circuit", "puzzle_switch", "stairs",
            "cave_ladder", "dock_plank", "float_platform", "rock_rubble", "town_floor", "spinner")
    if name.startswith(flat) or "floor" in name:
        return dict(kind="flat")
    raise ValueError(f"no 3D piece for metatile {name!r}")


def build():
    shadow = Image.new("RGBA", (16, 8))
    ImageDraw.Draw(shadow).ellipse((1, 1, 14, 6), "black")
    pixlib.save_png(shadow, OUT / "shadow.png")
    names = pixlib.load_json(Path(pixlib.GFX) / "tiles" / "world.json")["metatiles"]
    tiles = {name: classify(name) for name in names}
    pixlib.save_json(dict(tiles=tiles, buildings=prefab_footprints(), colours=COLOURS), OUT / "kit.json")
    for stale in ("atlas.png", "kit.g3dj.json"):
        (OUT / stale).unlink(missing_ok=True)

    attribution = Path(pixlib.ASSETS) / "ATTRIBUTION.json"
    data = pixlib.load_json(attribution)
    glob = "assets/gfx/kit3d/*"
    row = dict(pathGlob=glob, source="Original kit table and shadow generated by art/kit3d.py",
               license="CC0-1.0", author="Pokémon Crystalline contributors", redistributable=True, status="generated")
    data["entries"] = [e for e in data["entries"] if e["pathGlob"] != glob] + [row]
    pixlib.save_json(data, attribution)
