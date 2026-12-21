"""Generates every model, blockstate, tag and texture the mod ships.

All textures are drawn here from scratch, so the art is original to this mod. Re-run after changing anything:

    python3 tools/generate_assets.py
"""
import json
import os
import random

from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources")
ASSETS = os.path.join(ROOT, "assets", "windyways")
DATA = os.path.join(ROOT, "data")

# wood name -> (vanilla leaves id, tinted by the game?)
LEAVES = {
    "oak": True, "spruce": True, "birch": True, "jungle": True, "acacia": True, "dark_oak": True, "mangrove": True,
    "cherry": False, "pale_oak": False, "azalea": False, "flowering_azalea": False,
}


def write_json(path, value):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as handle:
        json.dump(value, handle, indent=2)
        handle.write("\n")


def save(image, *parts):
    path = os.path.join(ASSETS, "textures", *parts)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    image.save(path)


def box(start, end, texture="#all", tint=False, faces=("down", "up", "north", "south", "west", "east")):
    face = {"texture": texture}
    if tint:
        face["tintindex"] = 0
    return {"from": start, "to": end, "faces": {name: dict(face) for name in faces}}


# ---------------------------------------------------------------- textures

def thin_ice():
    rng = random.Random(11)
    image = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            shade = rng.randint(-10, 10)
            image.putpixel((x, y), (188 + shade, 224 + shade // 2, 248, 150))
    # A few hairline cracks.
    for _ in range(3):
        x, y = rng.randint(0, 15), rng.randint(0, 15)
        for _ in range(rng.randint(5, 9)):
            image.putpixel((x % 16, y % 16), (245, 252, 255, 215))
            x += rng.choice((-1, 0, 1, 1))
            y += rng.choice((-1, 1, 1, 0))
    return image


def leaf_pile():
    rng = random.Random(23)
    palette = [(201, 120, 42), (184, 84, 38), (222, 164, 58), (150, 92, 40), (206, 96, 44), (120, 74, 36), (228, 190, 80)]
    image = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            image.putpixel((x, y), (86, 54, 28, 255))
    # Scatter small leaf shapes over a dark litter base.
    for _ in range(46):
        colour = rng.choice(palette)
        x, y = rng.randint(0, 15), rng.randint(0, 15)
        for dx, dy in rng.choice((((0, 0), (1, 0), (0, 1)), ((0, 0), (1, 0), (1, 1)), ((0, 0), (0, 1)), ((0, 0), (1, 0)))):
            image.putpixel(((x + dx) % 16, (y + dy) % 16), colour + (255,))
    return image


def puddle():
    rng = random.Random(31)
    image = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            shade = rng.randint(-8, 8)
            image.putpixel((x, y), (58 + shade, 104 + shade, 190 + shade, 150))
    for _ in range(5):
        x, y = rng.randint(0, 12), rng.randint(0, 15)
        for i in range(rng.randint(2, 4)):
            image.putpixel(((x + i) % 16, y), (150, 190, 240, 185))
    return image


def burned_ground():
    rng = random.Random(41)
    image = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            shade = rng.randint(24, 50)
            image.putpixel((x, y), (shade, shade - 4, shade - 6, 255))
    for _ in range(18):
        shade = rng.randint(92, 128)
        image.putpixel((rng.randint(0, 15), rng.randint(0, 15)), (shade, shade, shade, 255))
    for _ in range(5):
        image.putpixel((rng.randint(0, 15), rng.randint(0, 15)), (214, 96, 28, 255))
    return image


def bare_branches():
    rng = random.Random(53)
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for _ in range(7):
        x, y = rng.randint(0, 15), rng.randint(0, 15)
        colour = rng.choice(((92, 66, 40), (74, 52, 32), (110, 80, 50)))
        dx, dy = rng.choice(((1, 1), (1, -1), (1, 0), (0, 1)))
        for _ in range(rng.randint(6, 12)):
            image.putpixel((x % 16, y % 16), colour + (255,))
            if rng.random() < 0.3:
                image.putpixel(((x + 1) % 16, (y - 1) % 16), colour + (255,))
            x += dx if rng.random() < 0.85 else 0
            y += dy if rng.random() < 0.85 else rng.choice((-1, 1))
    return image


GOGGLES = [
    "................",
    "................",
    "................",
    "..SSSSSSSSSSSS..",
    ".SFFFFFFFFFFFFS.",
    ".FFLLLLFFLLLLFF.",
    ".FLLlLLLFLLlLLF.",
    ".FLlLLLLFLlLLLF.",
    ".FLLLLLLFLLLLLF.",
    ".FFLLLLFFLLLLFF.",
    "..FFFFF..FFFFF..",
    "................",
    "................",
    "................",
    "................",
    "................",
]


def goggles(frame, strap, lens, shine):
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    colours = {"S": strap, "F": frame, "L": lens, "l": shine}
    for y, row in enumerate(GOGGLES):
        for x, key in enumerate(row):
            if key in colours:
                image.putpixel((x, y), colours[key] + (255,))
    return image


def textures():
    save(thin_ice(), "block", "thin_ice.png")
    save(leaf_pile(), "block", "leaf_pile.png")
    save(puddle(), "block", "puddle.png")
    save(burned_ground(), "block", "burned_ground.png")
    save(bare_branches(), "block", "bare_branches.png")
    save(goggles((84, 60, 38), (58, 42, 28), (120, 220, 235), (220, 250, 255)), "item", "wind_goggles.png")
    save(goggles((70, 70, 78), (44, 44, 52), (236, 110, 48), (255, 214, 120)), "item", "temperature_goggles.png")


# ------------------------------------------------------- models and states

def block_item(name, model):
    write_json(os.path.join(ASSETS, "items", name + ".json"), {"model": {"type": "minecraft:model", "model": model}})


def simple_blocks():
    for name in ("thin_ice", "burned_ground"):
        write_json(os.path.join(ASSETS, "models", "block", name + ".json"),
                   {"parent": "minecraft:block/cube_all", "textures": {"all": "windyways:block/" + name}})
        write_json(os.path.join(ASSETS, "blockstates", name + ".json"), {"variants": {"": {"model": "windyways:block/" + name}}})
        block_item(name, "windyways:block/" + name)

    write_json(os.path.join(ASSETS, "models", "block", "puddle.json"), {
        "textures": {"all": "windyways:block/puddle", "particle": "windyways:block/puddle"},
        "elements": [box([0, 0, 0], [16, 0.5, 16], faces=("up",))],
    })
    write_json(os.path.join(ASSETS, "blockstates", "puddle.json"), {"variants": {"": {"model": "windyways:block/puddle"}}})
    write_json(os.path.join(ASSETS, "models", "item", "puddle.json"),
               {"parent": "minecraft:item/generated", "textures": {"layer0": "windyways:block/puddle"}})
    block_item("puddle", "windyways:item/puddle")

    variants = {}
    for layers in range(1, 9):
        model = "windyways:block/leaf_pile_" + str(layers)
        write_json(os.path.join(ASSETS, "models", "block", "leaf_pile_" + str(layers) + ".json"), {
            "textures": {"all": "windyways:block/leaf_pile", "particle": "windyways:block/leaf_pile"},
            "elements": [box([0, 0, 0], [16, layers * 2, 16])],
        })
        variants["layers=" + str(layers)] = {"model": model}
    write_json(os.path.join(ASSETS, "blockstates", "leaf_pile.json"), {"variants": variants})
    block_item("leaf_pile", "windyways:block/leaf_pile_2")


# Each stage is the leaf block broken into fewer, smaller clumps. They use the game's own leaf texture, so the
# crumbling block always matches the tree it came from, including under resource packs.
STAGES = {
    1: [([0, 3, 0], [13, 16, 12]), ([4, 0, 5], [16, 12, 16]), ([1, 1, 7], [10, 9, 15])],
    2: [([1, 7, 1], [9, 15, 9]), ([7, 1, 7], [15, 9, 15]), ([8, 8, 1], [14, 14, 7])],
    3: [([2, 9, 3], [7, 14, 8]), ([9, 2, 9], [14, 7, 14])],
}


def crumbling_leaves():
    write_json(os.path.join(ASSETS, "models", "block", "bare_branches.json"), {
        "textures": {"all": "windyways:block/bare_branches", "particle": "windyways:block/bare_branches"},
        "elements": [box([0, 0, 0], [16, 16, 16]), box([3, 3, 3], [13, 13, 13])],
    })

    for wood, tinted in LEAVES.items():
        name = "crumbling_" + wood + "_leaves"
        texture = "minecraft:block/" + wood + "_leaves"
        variants = {}
        for stage, clumps in STAGES.items():
            write_json(os.path.join(ASSETS, "models", "block", name + "_" + str(stage) + ".json"), {
                "textures": {"all": texture, "particle": texture},
                "elements": [box(start, end, tint=tinted) for start, end in clumps],
            })
            variants["stage=" + str(stage)] = {"model": "windyways:block/" + name + "_" + str(stage)}
        variants["stage=4"] = {"model": "windyways:block/bare_branches"}
        write_json(os.path.join(ASSETS, "blockstates", name + ".json"), {"variants": variants})


def items():
    for name in ("wind_goggles", "temperature_goggles"):
        write_json(os.path.join(ASSETS, "models", "item", name + ".json"),
                   {"parent": "minecraft:item/generated", "textures": {"layer0": "windyways:item/" + name}})
        block_item(name, "windyways:item/" + name)


# -------------------------------------------------------------------- data

def optional(*ids):
    return [{"id": "minecraft:" + block, "required": False} for block in ids]


def tags():
    tag = lambda namespace, name: os.path.join(DATA, namespace, "tags", "block", name + ".json")
    write_json(tag("windyways", "deciduous_leaves"), {"values": optional(
        "oak_leaves", "birch_leaves", "dark_oak_leaves", "cherry_leaves", "pale_oak_leaves", "azalea_leaves", "flowering_azalea_leaves")})
    write_json(tag("windyways", "weak_roofs"), {"values": ["#minecraft:planks", "#minecraft:wooden_slabs", "#minecraft:wool"] + optional(
        "glass", "tinted_glass", "hay_block", "bamboo_mosaic", "bamboo_mosaic_slab")})
    write_json(tag("windyways", "wildfire_fuel"), {"values": ["#minecraft:leaves", "windyways:leaf_pile"] + optional(
        "grass_block", "podzol", "moss_block", "hay_block", "rooted_dirt")})
    write_json(tag("windyways", "winter_dormant"), {"values": ["#minecraft:crops", "#minecraft:saplings"] + optional(
        "sugar_cane", "cactus", "bamboo", "bamboo_sapling", "cocoa", "sweet_berry_bush", "vine", "melon_stem", "pumpkin_stem",
        "brown_mushroom", "red_mushroom", "grass_block", "mycelium")})
    # Saplings can be planted on burned ground, and the right tools dig the new blocks.
    write_json(tag("minecraft", "dirt"), {"values": ["windyways:burned_ground"]})
    write_json(tag("minecraft", "mineable/shovel"), {"values": ["windyways:burned_ground"]})
    write_json(tag("minecraft", "mineable/hoe"), {"values": ["windyways:leaf_pile"]})
    write_json(tag("minecraft", "mineable/pickaxe"), {"values": ["windyways:thin_ice"]})

    write_json(os.path.join(DATA, "windyways", "loot_table", "blocks", "burned_ground.json"), {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "minecraft:dirt"}],
                   "conditions": [{"condition": "minecraft:survives_explosion"}]}],
    })


if __name__ == "__main__":
    textures()
    simple_blocks()
    crumbling_leaves()
    items()
    tags()
    print("assets generated")
