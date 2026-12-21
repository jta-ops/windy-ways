"""Generates every model, blockstate, tag, loot table, recipe and texture the mod ships.

Wherever a block can borrow the game's own textures it does (leaf litter, logs, planks, ice, water), so it sits
naturally beside vanilla blocks and follows resource packs. The few textures drawn here are original to this mod.
Re-run after changing anything:

    python3 tools/generate_assets.py
"""
import json
import os
import random
import shutil

from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources")
ASSETS = os.path.join(ROOT, "assets", "windyways")
DATA = os.path.join(ROOT, "data")

LEAVES = ["oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak", "azalea", "flowering_azalea"]
WOODS = ["oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak"]
# The dark tint that turns a vanilla texture into its charred version. Must match ClientWeather.CHARRED.
CHARRED = 0x3A3531


def write_json(path, value):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as handle:
        json.dump(value, handle, indent=2)
        handle.write("\n")


def save(image, *parts):
    path = os.path.join(ASSETS, "textures", *parts)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    image.save(path)


def face(texture, tint=False, cull=None, uv=None, rotation=None):
    value = {"texture": texture}
    if tint:
        value["tintindex"] = 0
    if cull:
        value["cullface"] = cull
    if uv:
        value["uv"] = uv
    if rotation:
        value["rotation"] = rotation
    return value


SIDES = ("down", "up", "north", "south", "west", "east")


def box(start, end, texture="#all", tint=False, faces=SIDES, cull=False):
    return {"from": start, "to": end, "faces": {name: face(texture, tint, name if cull else None) for name in faces}}


def model(name, value):
    write_json(os.path.join(ASSETS, "models", *name.split("/")) + ".json", value)


def state(name, variants):
    write_json(os.path.join(ASSETS, "blockstates", name + ".json"), {"variants": variants})


def item(name, model_id, tint=None):
    definition = {"type": "minecraft:model", "model": model_id}
    if tint is not None:
        definition["tints"] = [{"type": "minecraft:constant", "value": tint}]
    write_json(os.path.join(ASSETS, "items", name + ".json"), {"model": definition})


# ---------------------------------------------------------------- textures

def shade(value, amount):
    return max(0, min(255, value + amount))


def leaf_clusters():
    """Three greyscale leaf textures, each a thinner version of the one before, for the game to tint.

    Leaves are drawn as small lit clumps, brightest at the top left and darkest at the bottom right, the way vanilla
    foliage is shaded. The same clumps are used at every stage and simply drop out, so a tree thins without flicker.
    """
    rng = random.Random(7)
    clumps = []
    for _ in range(60):
        clumps.append((rng.randint(0, 15), rng.randint(0, 15), rng.choice((2, 3, 3, 4)), rng.randint(-14, 14)))

    def draw(count):
        image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        for cx, cy, size, tone in clumps[:count]:
            for dx in range(size):
                for dy in range(size):
                    # Knock the corners off so clumps read as round.
                    if size >= 3 and (dx, dy) in ((0, 0), (size - 1, size - 1), (0, size - 1), (size - 1, 0)) and (dx + dy + cx) % 2 == 0:
                        continue
                    light = 196 - (dx + dy) * (58 // size) + tone
                    if dx == size - 1 or dy == size - 1:
                        light -= 26
                    if dx == 0 and dy == 0:
                        light += 14
                    value = shade(light, 0)
                    image.putpixel(((cx + dx) % 16, (cy + dy) % 16), (value, value, value, 255))
        return image

    return draw(40), draw(21), draw(10)


def branches():
    """Bare twigs: a few forking limbs in three browns, drawn so they tile."""
    rng = random.Random(19)
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    dark, mid, light = (66, 46, 28, 255), (92, 66, 40, 255), (122, 92, 58, 255)

    def limb(x, y, dx, dy, length, thick):
        for step in range(length):
            image.putpixel((x % 16, y % 16), mid)
            if thick:
                image.putpixel(((x + 1) % 16, y % 16), dark)
                image.putpixel((x % 16, (y - 1) % 16), light)
            elif step % 3 == 0:
                image.putpixel((x % 16, y % 16), light)
            if step > 1 and rng.random() < 0.28:
                limb(x, y, rng.choice((-1, 1)), dy if dy else -1, max(2, length // 2), False)
            x += dx if rng.random() < 0.7 else 0
            y += dy if rng.random() < 0.8 else 0
            if dx == 0 and dy == 0:
                break

    limb(2, 15, 1, -1, 12, True)
    limb(13, 14, -1, -1, 9, True)
    limb(8, 6, 1, -1, 6, False)
    limb(4, 4, -1, -1, 4, False)
    return image


def ember_overlay():
    """Ash and a few live embers, laid over the charred ground."""
    rng = random.Random(41)
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for _ in range(26):
        x, y = rng.randint(0, 15), rng.randint(0, 15)
        grey = rng.randint(96, 150)
        image.putpixel((x, y), (grey, grey, grey - 4, 255))
        if rng.random() < 0.4:
            image.putpixel(((x + 1) % 16, y), (grey - 24, grey - 24, grey - 26, 255))
    for _ in range(4):
        x, y = rng.randint(1, 14), rng.randint(1, 14)
        image.putpixel((x, y), (255, 170, 60, 255))
        image.putpixel((x + 1, y), (214, 84, 24, 255))
        image.putpixel((x, y + 1), (150, 44, 16, 255))
    return image


LEAF_SPRITES = [
    ["........", "..ab....", ".abbc...", ".bbbcc..", "..bccd..", "...cdd..", "....d...", "........"],
    ["........", "....ab..", "...abbc.", "..abbcc.", ".abbccd.", ".bccdd..", "..dd....", "........"],
    ["........", "........", "..abbc..", ".abbbcc.", ".bbcccd.", "..ccdd..", "........", "........"],
]


def leaf_sprite(rows):
    image = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    tones = {"a": 255, "b": 224, "c": 186, "d": 148}
    for y, row in enumerate(rows):
        for x, key in enumerate(row):
            if key in tones:
                image.putpixel((x, y), (tones[key],) * 3 + (255,))
    return image


def gust_sprite():
    """A soft white streak: bright in the middle, fading to nothing at both ends."""
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for x in range(16):
        edge = min(x, 15 - x) / 7.5
        for y, strength in ((7, 1.0), (8, 0.75), (6, 0.3), (9, 0.2)):
            alpha = int(210 * strength * min(1.0, edge) ** 1.5)
            if alpha > 8:
                image.putpixel((x, y), (255, 255, 255, alpha))
    return image


GOGGLES = [
    "................",
    "................",
    "................",
    "....ssssssss....",
    "..ssSSSSSSSSss..",
    ".sRRRRRssRRRRRs.",
    ".RrLLLrRRrLLLrR.",
    ".RLwwLLRRLwwLLR.",
    ".RLwLLlRRLwLLlR.",
    ".RrLLlrRRrLLlrR.",
    "..rRRRr..rRRRr..",
    "................",
    "................",
    "................",
    "................",
    "................",
]


def goggles(strap, strap_light, rim, rim_dark, lens, lens_dark, shine):
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    colours = {"s": strap, "S": strap_light, "R": rim, "r": rim_dark, "L": lens, "l": lens_dark, "w": shine}
    for y, row in enumerate(GOGGLES):
        for x, key in enumerate(row):
            if key in colours:
                image.putpixel((x, y + 1), colours[key] + (255,))
    return image


ASH = [
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    ".......ab.......",
    "......abbc......",
    ".....abbbcc.....",
    "...aabbbbccc....",
    "..abbbbcbbccd...",
    ".abbbcbbbbcccd..",
    ".bbcbbbbccccdd..",
    "..cccccccdddd...",
    "................",
    "................",
]


def ash():
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    tones = {"a": (206, 204, 198), "b": (168, 166, 160), "c": (124, 122, 118), "d": (86, 84, 82)}
    for y, row in enumerate(ASH):
        for x, key in enumerate(row):
            if key in tones:
                image.putpixel((x, y), tones[key] + (255,))
    return image


def textures():
    shutil.rmtree(os.path.join(ASSETS, "textures"), ignore_errors=True)
    for stage, image in enumerate(leaf_clusters(), start=1):
        save(image, "block", "thinning_leaves_%d.png" % stage)
    save(branches(), "block", "bare_branches.png")
    save(ember_overlay(), "block", "ember_overlay.png")
    for index, rows in enumerate(LEAF_SPRITES):
        save(leaf_sprite(rows), "particle", "leaf_%d.png" % index)
    save(gust_sprite(), "particle", "gust.png")
    save(goggles((70, 48, 30), (112, 80, 50), (196, 158, 74), (140, 106, 44), (104, 214, 232), (58, 150, 178), (236, 252, 255)), "item", "wind_goggles.png")
    save(goggles((40, 40, 46), (78, 78, 88), (150, 152, 160), (98, 100, 108), (240, 122, 52), (178, 62, 30), (255, 226, 150)), "item", "temperature_goggles.png")
    save(ash(), "item", "ash.png")


# ------------------------------------------------------- models and states

def templates():
    model("block/tinted_cube_all", {
        "parent": "minecraft:block/block", "textures": {"particle": "#all"},
        "elements": [box([0, 0, 0], [16, 16, 16], tint=True, cull=True)],
    })
    model("block/tinted_cube_column", {
        "parent": "minecraft:block/block", "textures": {"particle": "#side"},
        "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": {
            "down": face("#end", True, "down"), "up": face("#end", True, "up"),
            "north": face("#side", True, "north"), "south": face("#side", True, "south"),
            "west": face("#side", True, "west"), "east": face("#side", True, "east")}}],
    })


def particles():
    write_json(os.path.join(ASSETS, "particles", "leaf.json"), {"textures": ["windyways:leaf_0", "windyways:leaf_1", "windyways:leaf_2"]})
    write_json(os.path.join(ASSETS, "particles", "gust.json"), {"textures": ["windyways:gust"]})


def leaf_pile():
    """A pile is the game's own leaf litter, stacked: one sheet per pixel of height, each turned a quarter turn."""
    litter = "minecraft:block/leaf_litter"
    variants = {}
    for layers in range(1, 9):
        sheets = []
        for index in range(layers * 2):
            height = 0.25 + index
            turn = (index * 90) % 360
            sheets.append({"from": [0, height, 0], "to": [16, height, 16], "faces": {
                "up": face("#all", True, rotation=turn), "down": face("#all", True, rotation=turn)}})
        # Two upright sheets give the pile a body when seen from the side.
        if layers >= 2:
            top = layers * 2 - 0.5
            sheets.append({"from": [0, 0, 8], "to": [16, top, 8], "faces": {"north": face("#all", True), "south": face("#all", True)}})
            sheets.append({"from": [8, 0, 0], "to": [8, top, 16], "faces": {"west": face("#all", True), "east": face("#all", True)}})
        model("block/leaf_pile_%d" % layers, {"ambientocclusion": False, "textures": {"all": litter, "particle": litter}, "elements": sheets})
        variants["layers=%d" % layers] = {"model": "windyways:block/leaf_pile_%d" % layers}
    state("leaf_pile", variants)
    model("item/leaf_pile", {"parent": "minecraft:item/generated", "textures": {"layer0": litter}})
    item("leaf_pile", "windyways:item/leaf_pile", tint=0xB5722E)


def crumbling_leaves():
    """Stage by stage the leaves thin and the branches inside show through, ending as bare branches."""
    cross = [
        {"from": [0.8, 0, 8], "to": [15.2, 16, 8], "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True},
         "faces": {"north": face("#branch"), "south": face("#branch")}},
        {"from": [8, 0, 0.8], "to": [8, 16, 15.2], "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True},
         "faces": {"west": face("#branch"), "east": face("#branch")}},
    ]
    for stage in (1, 2, 3):
        elements = [box([0, 0, 0], [16, 16, 16], "#leaves", tint=True, cull=True)]
        if stage <= 2:
            elements.append(box([3, 3, 3], [13, 13, 13], "#leaves", tint=True))
        if stage >= 2:
            elements += cross
        model("block/crumbling_leaves_%d" % stage, {
            "parent": "minecraft:block/block", "ambientocclusion": False,
            "textures": {"leaves": "windyways:block/thinning_leaves_%d" % stage, "branch": "windyways:block/bare_branches",
                         "particle": "windyways:block/thinning_leaves_%d" % stage},
            "elements": elements,
        })
    model("block/bare_branches", {
        "parent": "minecraft:block/block", "ambientocclusion": False,
        "textures": {"branch": "windyways:block/bare_branches", "particle": "windyways:block/bare_branches"},
        "elements": [box([0, 0, 0], [16, 16, 16], "#branch", cull=True)] + cross,
    })
    variants = {"stage=%d" % stage: {"model": "windyways:block/crumbling_leaves_%d" % stage} for stage in (1, 2, 3)}
    variants["stage=4"] = {"model": "windyways:block/bare_branches"}
    for wood in LEAVES:
        state("crumbling_" + wood + "_leaves", variants)


def charred():
    """The charring algorithm: any vanilla block's own texture, shown through a soot-dark tint."""
    for wood in WOODS:
        log = "charred_" + wood + "_log"
        model("block/" + log, {"parent": "windyways:block/tinted_cube_column", "textures": {
            "end": "minecraft:block/%s_log_top" % wood, "side": "minecraft:block/%s_log" % wood}})
        state(log, {
            "axis=y": {"model": "windyways:block/" + log},
            "axis=z": {"model": "windyways:block/" + log, "x": 90},
            "axis=x": {"model": "windyways:block/" + log, "x": 90, "y": 90},
        })
        item(log, "windyways:block/" + log, tint=CHARRED)

        planks = "charred_" + wood + "_planks"
        model("block/" + planks, {"parent": "windyways:block/tinted_cube_all", "textures": {"all": "minecraft:block/%s_planks" % wood}})
        state(planks, {"": {"model": "windyways:block/" + planks}})
        item(planks, "windyways:block/" + planks, tint=CHARRED)

    # Burned ground: charred dirt with ash and embers lying on it.
    model("block/burned_ground", {
        "parent": "minecraft:block/block",
        "textures": {"all": "minecraft:block/coarse_dirt", "ash": "windyways:block/ember_overlay", "particle": "minecraft:block/coarse_dirt"},
        "elements": [
            box([0, 0, 0], [16, 16, 16], tint=True, cull=True),
            {"from": [0, 16.02, 0], "to": [16, 16.02, 16], "faces": {"up": face("#ash")}},
        ],
    })
    state("burned_ground", {"": {"model": "windyways:block/burned_ground"}})
    item("burned_ground", "windyways:block/burned_ground", tint=CHARRED)


def other_blocks():
    # Brittle ice wears the cracked look of the game's own frosted ice.
    model("block/brittle_ice", {"parent": "minecraft:block/cube_all", "textures": {"all": "minecraft:block/frosted_ice_2"}})
    state("brittle_ice", {"": {"model": "windyways:block/brittle_ice"}})
    item("brittle_ice", "windyways:block/brittle_ice")

    # A trickle is a skin of the game's own water, tinted like the water around it.
    water = "minecraft:block/water_still"
    model("block/trickle", {"textures": {"all": water, "particle": water},
                            "elements": [box([0, 0, 0], [16, 1.5, 16], tint=True, faces=("up", "north", "south", "west", "east"))]})
    state("trickle", {"": {"model": "windyways:block/trickle"}})

    # Weather vane: an iron post with a copper arrow that swings to show where the wind is blowing to.
    post = [
        box([7, 0, 7], [9, 12, 9], "#post"),
        box([6, 0, 6], [10, 1, 10], "#post"),
        box([6.5, 12, 6.5], [9.5, 13, 9.5], "#post"),
    ]
    arrow = [
        box([7.5, 13, 1], [8.5, 15, 15], "#arrow"),      # shaft, pointing north
        box([6.5, 12.5, 1], [9.5, 15.5, 3], "#arrow"),   # head
        box([7.5, 12, 12], [8.5, 16, 15], "#arrow"),     # tail fin
    ]

    def turned(elements, angle):
        return [dict(element, rotation={"origin": [8, 8, 8], "axis": "y", "angle": angle}) for element in elements]

    textures_ = {"post": "minecraft:block/anvil", "arrow": "minecraft:block/copper_block", "particle": "minecraft:block/copper_block"}
    model("block/weather_vane", {"parent": "minecraft:block/block", "textures": textures_, "elements": post + arrow})
    # Element rotation of -45 turns the north-pointing arrow towards the east: north-east.
    model("block/weather_vane_diagonal", {"parent": "minecraft:block/block", "textures": textures_, "elements": post + turned(arrow, -45)})
    # Wind index: 0 east, 1 south-east, 2 south, 3 south-west, 4 west, 5 north-west, 6 north, 7 north-east.
    cardinal = {6: 0, 0: 90, 2: 180, 4: 270}
    diagonal = {7: 0, 1: 90, 3: 180, 5: 270}
    variants = {}
    for wind, turn in cardinal.items():
        variants["wind=%d" % wind] = {"model": "windyways:block/weather_vane", "y": turn}
    for wind, turn in diagonal.items():
        variants["wind=%d" % wind] = {"model": "windyways:block/weather_vane_diagonal", "y": turn}
    state("weather_vane", variants)
    item("weather_vane", "windyways:block/weather_vane")


def items():
    for name in ("wind_goggles", "temperature_goggles", "ash"):
        model("item/" + name, {"parent": "minecraft:item/generated", "textures": {"layer0": "windyways:item/" + name}})
        item(name, "windyways:item/" + name)


# -------------------------------------------------------------------- data

def optional(*ids):
    return [{"id": "minecraft:" + block, "required": False} for block in ids]


def loot(name, drops, chance=None):
    entry = {"rolls": 1, "entries": [{"type": "minecraft:item", "name": drops}], "conditions": [{"condition": "minecraft:survives_explosion"}]}
    pools = [entry]
    if chance:
        pools.append({"rolls": 1, "entries": [{"type": "minecraft:item", "name": chance[0]}],
                      "conditions": [{"condition": "minecraft:random_chance", "chance": chance[1]}]})
    write_json(os.path.join(DATA, "windyways", "loot_table", "blocks", name + ".json"), {"type": "minecraft:block", "pools": pools})


def recipe(name, pattern, key, result, count=1, category="misc"):
    write_json(os.path.join(DATA, "windyways", "recipe", name + ".json"), {
        "type": "minecraft:crafting_shaped", "category": category, "pattern": pattern, "key": key,
        "result": {"id": result, "count": count}})


def data():
    shutil.rmtree(os.path.join(DATA, "windyways", "loot_table"), ignore_errors=True)
    shutil.rmtree(os.path.join(DATA, "windyways", "recipe"), ignore_errors=True)
    tag = lambda namespace, name: os.path.join(DATA, namespace, "tags", "block", name + ".json")
    logs = ["windyways:charred_%s_log" % wood for wood in WOODS]
    planks = ["windyways:charred_%s_planks" % wood for wood in WOODS]

    write_json(tag("windyways", "deciduous_leaves"), {"values": optional(
        "oak_leaves", "birch_leaves", "dark_oak_leaves", "cherry_leaves", "pale_oak_leaves", "azalea_leaves", "flowering_azalea_leaves")})
    write_json(tag("windyways", "weak_roofs"), {"values": ["#minecraft:planks", "#minecraft:wooden_slabs", "#minecraft:wool"] + optional(
        "glass", "tinted_glass", "hay_block", "bamboo_mosaic", "bamboo_mosaic_slab")})
    write_json(tag("windyways", "wildfire_fuel"), {"values": ["#minecraft:leaves", "#minecraft:logs", "#minecraft:planks", "#minecraft:wool", "windyways:leaf_pile"] + optional(
        "grass_block", "podzol", "moss_block", "hay_block", "rooted_dirt")})
    write_json(tag("windyways", "winter_dormant"), {"values": ["#minecraft:crops", "#minecraft:saplings"] + optional(
        "sugar_cane", "cactus", "bamboo", "bamboo_sapling", "cocoa", "sweet_berry_bush", "vine", "melon_stem", "pumpkin_stem",
        "brown_mushroom", "red_mushroom", "grass_block", "mycelium")})
    write_json(tag("windyways", "charred_logs"), {"values": logs})
    write_json(tag("minecraft", "dirt"), {"values": ["windyways:burned_ground"]})
    write_json(tag("minecraft", "mineable/shovel"), {"values": ["windyways:burned_ground"]})
    write_json(tag("minecraft", "mineable/hoe"), {"values": ["windyways:leaf_pile"]})
    write_json(tag("minecraft", "mineable/pickaxe"), {"values": ["windyways:brittle_ice", "windyways:weather_vane"]})
    write_json(tag("minecraft", "mineable/axe"), {"values": logs + planks})

    loot("burned_ground", "minecraft:dirt", chance=("windyways:ash", 0.5))
    loot("weather_vane", "windyways:weather_vane")
    for wood in WOODS:
        loot("charred_%s_log" % wood, "minecraft:charcoal", chance=("windyways:ash", 0.25))
        loot("charred_%s_planks" % wood, "windyways:charred_%s_planks" % wood)

    recipe("wind_goggles", ["LXL", "GLG"], {"L": "minecraft:leather", "G": "minecraft:glass_pane", "X": "minecraft:feather"}, "windyways:wind_goggles", category="equipment")
    recipe("temperature_goggles", ["LXL", "GLG"], {"L": "minecraft:leather", "G": "minecraft:glass_pane", "X": "minecraft:redstone"}, "windyways:temperature_goggles", category="equipment")
    recipe("weather_vane", ["C", "I", "I"], {"C": "minecraft:copper_ingot", "I": "minecraft:iron_ingot"}, "windyways:weather_vane")


if __name__ == "__main__":
    for folder in ("models", "blockstates", "items", "particles"):
        shutil.rmtree(os.path.join(ASSETS, folder), ignore_errors=True)
    textures()
    templates()
    particles()
    leaf_pile()
    crumbling_leaves()
    charred()
    other_blocks()
    items()
    data()
    print("assets generated")
