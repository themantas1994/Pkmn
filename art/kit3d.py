"""Small original CC0 construction kit. Coordinates are tiles, +Y up, +Z south."""
import json
from pathlib import Path

from PIL import Image, ImageDraw

import pixlib

OUT = Path(pixlib.GFX) / "kit3d"
# Prototype footprints only. Prefabs sharing a size can share a placeholder node.
BUILDINGS = {
    "house": (4, 3), "house_blue": (4, 3), "lab": (6, 3), "house_big": (6, 3),
    "center": (5, 3), "mart": (4, 3), "gym": (6, 4), "grove": (4, 3),
    "p3a_tower": (4, 5), "p3b_tower": (6, 5), "p3b_league": (8, 4),
    "p3c_hall": (7, 3), "p3c_tower": (5, 5), "p3c_shrine": (5, 3),
    "p4a_lighthouse": (4, 4), "p4a_wreck": (5, 2),
}
# One 16x16 swatch per surface, with a small baked highlight and shadow.
SWATCHES = [
    ("#a0b0a8", "#c8d0b8", "#788880"), ("#788880", "#909890", "#606870"),
    ("#b07848", "#d09860", "#885838"), ("#408858", "#68b060", "#286040"),
    ("#e0c890", "#f0e0b0", "#b89070"), ("#b85048", "#d87050", "#903848"),
    ("#704830", "#a06840", "#503830"), ("#e8a858", "#f8d880", "#b07848"),
]


def atlas():
    image = Image.new("RGBA", (16 * len(SWATCHES), 16))
    pen = ImageDraw.Draw(image)
    for i, (base, light, shade) in enumerate(SWATCHES):
        x = i * 16
        pen.rectangle((x, 0, x + 15, 15), base)
        for y in range(0, 16, 8):
            pen.line((x, y, x + 15, y), light)
            pen.line((x, y + 7, x + 15, y + 7), shade)
            seam = x + (4 if y else 12)
            pen.line((seam, y + 1, seam, y + 6), shade)
    pixlib.save_png(image, OUT / "atlas.png")
    shadow = Image.new("RGBA", (16, 8))
    ImageDraw.Draw(shadow).ellipse((1, 1, 14, 6), "black")
    pixlib.save_png(shadow, OUT / "shadow.png")


class Piece:
    def __init__(self, name):
        self.name = name
        self.vertices = []
        self.indices = []

    def face(self, swatch, normal, *corners):
        start = len(self.vertices) // 8
        for xyz, (u, v) in zip(corners, [(0, 0), (0, 1), (1, 1), (1, 0)]):
            self.vertices.extend((*xyz, *normal, (swatch + u) / len(SWATCHES), v))
        self.indices.extend(start + i for i in (0, 1, 2, 2, 3, 0))

    def box(self, x, y, z, w, h, depth, top, side):
        r, t, s = x + w, y + h, z + depth
        self.face(top, (0, 1, 0), (x, t, z), (x, t, s), (r, t, s), (r, t, z))
        self.face(side, (0, 0, 1), (x, t, s), (x, y, s), (r, y, s), (r, t, s))
        self.face(side, (0, 0, -1), (r, t, z), (r, y, z), (x, y, z), (x, t, z))
        self.face(side, (1, 0, 0), (r, t, s), (r, y, s), (r, y, z), (r, t, z))
        self.face(side, (-1, 0, 0), (x, t, z), (x, y, z), (x, y, s), (x, t, s))

    def add_to(self, model):
        part = dict(id=self.name, type="TRIANGLES", indices=self.indices)
        model["meshes"].append(dict(attributes=["POSITION", "NORMAL", "TEXCOORD0"],
                                    vertices=self.vertices, parts=[part]))
        model["nodes"].append(dict(id=self.name, parts=[dict(meshpartid=self.name, materialid="paint")]))


def build():
    atlas()
    model = dict(version=[0, 1], id="kit", meshes=[], nodes=[], materials=[
        dict(id="paint", textures=[dict(id="atlas", filename="atlas.png", type="DIFFUSE")])])
    block = Piece("stone")
    block.box(0, 0, 0, 1, 1, 1, 0, 1)
    block.add_to(model)
    tree = Piece("sapling")
    tree.box(.375, 0, .375, .25, 1, .25, 2, 6)
    tree.box(0, .625, 0, 1, 1, 1, 3, 3)
    tree.box(.125, 1.625, .125, .75, .375, .75, 3, 3)
    tree.add_to(model)
    step = Piece("ledge")
    step.box(0, 0, 0, 1, .5, .5, 0, 1)
    step.box(0, 0, .5, 1, .25, .5, 0, 1)
    step.add_to(model)
    bridge = Piece("deck")
    bridge.box(0, -.25, 0, 1, .5, 1, 2, 6)
    for z in (0, .9375):
        bridge.box(0, .25, z, 1, .375, .0625, 2, 6)
    bridge.add_to(model)
    for w, depth in sorted(set(BUILDINGS.values())):
        house = Piece(f"shell_{w}x{depth}")
        house.box(0, 0, 0, w, 1.5, depth, 4, 4)
        house.box(-.0625, 1.5, -.0625, w + .125, .5, depth + .125, 5, 5)
        house.box(1.25, .5, depth, .5, .5, .0625, 6, 6)
        house.box(w / 2, 0, depth, .875, 1.25, .0625, 6, 6)
        house.add_to(model)

    tiles = {key: dict(kind="flat") for key in ("grass", "grass_alt", "flowers", "path", "tall_grass", "sand")}
    tiles.update(mountain_wall=dict(kind="block", model="stone", height=1),
                 tree=dict(kind="prop", model="sapling", ground="grass"),
                 tree_bottom=dict(kind="prop", model="sapling", ground="grass"),
                 tree_top=dict(kind="part", owner="tree_bottom", dx=0, dy=1, ground="grass"),
                 ledge_s=dict(kind="step", model="ledge", height=.5),
                 bridge_h=dict(kind="bridge", model="deck", height=.25),
                 water=dict(kind="water", height=-.25))
    for name in "roof_l roof_m roof_r wall_l wall_window door wall_r".split():
        tiles[name] = dict(kind="part")
    buildings = {name: f"shell_{w}x{d}" for name, (w, d) in BUILDINGS.items()}
    nodes = {node["id"] for node in model["nodes"]}
    assert all(t["model"] in nodes for t in tiles.values() if "model" in t)
    assert set(buildings.values()) <= nodes
    pixlib.save_json(dict(tiles=tiles, buildings=buildings), OUT / "kit.json")
    (OUT / "kit.g3dj.json").write_text(json.dumps(model, separators=(",", ":")) + "\n", encoding="utf-8")

    attribution = Path(pixlib.ASSETS) / "ATTRIBUTION.json"
    data = json.loads(attribution.read_text(encoding="utf-8"))
    glob = "assets/gfx/kit3d/*"
    if not any(row["pathGlob"] == glob for row in data["entries"]):
        data["entries"].append(dict(pathGlob=glob, source="Original models and textures generated by art/kit3d.py",
                                    license="CC0-1.0", author="Pokémon Crystalline contributors",
                                    redistributable=True, status="generated"))
        pixlib.save_json(data, attribution)
