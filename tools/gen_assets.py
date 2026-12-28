#!/usr/bin/env python3
"""Generates the Bear Client app icons and the "Bear Basic Textures" resource pack.

Everything is drawn in code, so no binary files need to live in git.
Usage:  python tools/gen_assets.py <app dir>
Writes: <app dir>/icons/bear.png, bear.ico, bear.icns
        <app dir>/resources/icon.png, BearBasicTextures.zip
Needs:  pip install pillow
"""
import io
import json
import os
import random
import struct
import sys
import zipfile

from PIL import Image, ImageDraw

app = sys.argv[1] if len(sys.argv) > 1 else "app"
icons_dir = os.path.join(app, "icons")
res_dir = os.path.join(app, "resources")
os.makedirs(icons_dir, exist_ok=True)
os.makedirs(res_dir, exist_ok=True)


def png_bytes(im):
    b = io.BytesIO()
    im.save(b, "PNG")
    return b.getvalue()


# ---------------------------------------------------------------- icons

HEAD = [
    "..BBB....BBB..",
    ".BBEBBBBBBEBB.",
    ".BBBBBBBBBBBB.",
    ".BBKKBBBBKKBB.",
    ".BBBBBBBBBBBB.",
    ".BBBBTTTTBBBB.",
    "..BBTTKKTTBB..",
    "..BBBTTTTBBB..",
    "...BBBBBBBB...",
]
COL = {"B": (107, 68, 35), "E": (160, 106, 74), "T": (201, 160, 116), "K": (20, 12, 8)}


def make_icon(size):
    r = size // 6
    bg = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(bg)
    for y in range(size):
        t = y / (size - 1)
        d.line([(0, y), (size, y)], fill=(int(8 + 38 * t * 0.9), int(13 + 24 * t * 0.9), int(38 + 49 * t * 0.9), 255))
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, size - 1, size - 1], radius=r, fill=255)
    im = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    im.paste(bg, (0, 0), mask)
    d = ImageDraw.Draw(im)
    rnd = random.Random(3)
    for _ in range(26):
        x = rnd.randrange(size)
        y = rnd.randrange(int(size * 0.5))
        d.rectangle([x, y, x + size // 128, y + size // 128], fill=(255, 255, 255, 200))
    d.ellipse([int(size * 0.68), int(size * 0.1), int(size * 0.68) + size // 6, int(size * 0.1) + size // 6],
              fill=(244, 239, 208, 255))

    def pine(cx, base, ht, c):
        top = base - ht
        for rr in range(ht):
            f = rr / ht
            half = int(ht * 0.27 * (0.15 + 0.85 * f) * (0.6 + 0.4 * ((f * 4) % 1)))
            d.line([(cx - half, top + rr), (cx + half, top + rr)], fill=c)

    for cx, ht, c in ((int(size * 0.10), int(size * 0.55), (6, 21, 14, 255)),
                      (int(size * 0.27), int(size * 0.40), (10, 38, 28, 255)),
                      (int(size * 0.90), int(size * 0.52), (6, 21, 14, 255)),
                      (int(size * 0.74), int(size * 0.38), (10, 38, 28, 255))):
        pine(cx, size - int(size * 0.04), ht, c)
    s = size // 18
    ox = (size - 14 * s) // 2
    oy = int(size * 0.30)
    for ry, row in enumerate(HEAD):
        for cx, ch in enumerate(row):
            if ch == ".":
                continue
            d.rectangle([ox + cx * s, oy + ry * s, ox + (cx + 1) * s - 1, oy + (ry + 1) * s - 1], fill=COL[ch] + (255,))
    return im


big = make_icon(512)
big.resize((256, 256), Image.NEAREST).save(os.path.join(icons_dir, "bear.png"))
big.resize((64, 64), Image.NEAREST).save(os.path.join(res_dir, "icon.png"))

# Windows .ico (PNG-compressed entries)
sizes = [16, 32, 48, 64, 128, 256]
imgs = [png_bytes(big.resize((s, s), Image.LANCZOS)) for s in sizes]
ico = struct.pack("<HHH", 0, 1, len(sizes))
offset = 6 + 16 * len(sizes)
entries = b""
data = b""
for s, b in zip(sizes, imgs):
    entries += struct.pack("<BBBBHHII", 0 if s == 256 else s, 0 if s == 256 else s, 0, 0, 1, 32, len(b), offset + len(data))
    data += b
with open(os.path.join(icons_dir, "bear.ico"), "wb") as f:
    f.write(ico + entries + data)


# macOS .icns (PNG payloads)
def chunk(t, b):
    return t + struct.pack(">I", len(b) + 8) + b


body = b"".join([
    chunk(b"icp4", png_bytes(big.resize((16, 16), Image.LANCZOS))),
    chunk(b"icp5", png_bytes(big.resize((32, 32), Image.LANCZOS))),
    chunk(b"ic07", png_bytes(big.resize((128, 128), Image.LANCZOS))),
    chunk(b"ic08", png_bytes(big.resize((256, 256), Image.LANCZOS))),
    chunk(b"ic09", png_bytes(big)),
])
with open(os.path.join(icons_dir, "bear.icns"), "wb") as f:
    f.write(b"icns" + struct.pack(">I", len(body) + 8) + body)

# ---------------------------------------------------------------- Basic Textures resource pack

pack_path = os.path.join(res_dir, "BearBasicTextures.zip")
zf = zipfile.ZipFile(pack_path, "w", zipfile.ZIP_DEFLATED)
seen = set()
BLOCK = "assets/minecraft/textures/block/"


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3])


def save(name, img):
    if name in seen:
        return
    seen.add(name)
    zf.writestr(BLOCK + name + ".png", png_bytes(img))


def base(c, edge=True, size=16):
    """Flat color with a slightly lighter top/left edge and darker bottom/right edge."""
    im = Image.new("RGBA", (size, size), c + (255,))
    if edge:
        d = ImageDraw.Draw(im)
        d.line([(0, 0), (size - 1, 0)], fill=shade(c, 1.10) + (255,))
        d.line([(0, 0), (0, size - 1)], fill=shade(c, 1.06) + (255,))
        d.line([(0, size - 1), (size - 1, size - 1)], fill=shade(c, 0.86) + (255,))
        d.line([(size - 1, 0), (size - 1, size - 1)], fill=shade(c, 0.90) + (255,))
    return im


def flat(name, c, edge=True):
    save(name, base(c, edge))


def with_specks(name, bc, speck, pts):
    im = base(bc)
    px = im.load()
    for (x, y) in pts:
        for dx in (0, 1):
            for dy in (0, 1):
                px[x + dx, y + dy] = speck + (255,)
    save(name, im)


for n, c in {
    "stone": (125, 125, 125), "cobblestone": (112, 112, 112), "mossy_cobblestone": (104, 121, 98),
    "dirt": (134, 96, 67), "coarse_dirt": (119, 85, 59), "sand": (219, 207, 163), "red_sand": (190, 102, 33),
    "gravel": (131, 127, 126), "clay": (160, 166, 179), "snow": (249, 254, 254), "packed_ice": (141, 180, 250),
    "netherrack": (97, 38, 38), "soul_sand": (81, 62, 50), "bedrock": (85, 85, 85), "obsidian": (20, 18, 29),
    "end_stone": (219, 222, 158), "deepslate": (80, 80, 84), "deepslate_top": (87, 87, 91),
    "cobbled_deepslate": (77, 77, 80), "sandstone_top": (224, 214, 170), "sandstone": (216, 203, 155),
    "sandstone_bottom": (224, 214, 170), "red_sandstone_top": (186, 99, 29), "red_sandstone": (181, 97, 31),
    "red_sandstone_bottom": (186, 99, 29), "grass_block_top": (150, 150, 150),  # gray: tinted by biome color
    "grass_block_snow": (249, 254, 254), "podzol_top": (91, 63, 24), "mycelium_top": (111, 99, 105),
    "farmland": (110, 72, 40), "farmland_moist": (70, 44, 22),
}.items():
    flat(n, c)

side = Image.new("RGBA", (16, 16), (134, 96, 67, 255))
ImageDraw.Draw(side).rectangle([0, 0, 15, 3], fill=(105, 160, 60, 255))
save("grass_block_side", side)
ov = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
ImageDraw.Draw(ov).rectangle([0, 0, 15, 3], fill=(150, 150, 150, 255))
save("grass_block_side_overlay", ov)
pod = Image.new("RGBA", (16, 16), (134, 96, 67, 255))
ImageDraw.Draw(pod).rectangle([0, 0, 15, 3], fill=(91, 63, 24, 255))
save("podzol_side", pod)

pts = [(3, 3), (10, 2), (6, 8), (11, 10), (2, 12)]
ores = {"coal": (30, 30, 30), "iron": (216, 175, 147), "gold": (252, 238, 75), "diamond": (93, 236, 245),
        "redstone": (220, 20, 20), "lapis": (38, 97, 206), "emerald": (23, 221, 98), "copper": (224, 124, 92)}
for k, c in ores.items():
    with_specks(k + "_ore", (125, 125, 125), c, pts)
    with_specks("deepslate_" + k + "_ore", (80, 80, 84), c, pts)
with_specks("nether_gold_ore", (97, 38, 38), (252, 238, 75), pts)
with_specks("nether_quartz_ore", (97, 38, 38), (235, 230, 220), pts)

woods = {"oak": ((162, 130, 78), (104, 83, 50)), "spruce": ((114, 84, 48), (58, 37, 16)),
         "birch": ((196, 176, 118), (216, 215, 210)), "jungle": ((160, 115, 80), (85, 68, 25)),
         "acacia": ((168, 90, 50), (103, 96, 86)), "dark_oak": ((66, 43, 20), (60, 46, 26)),
         "mangrove": ((117, 54, 48), (84, 66, 36)), "cherry": ((226, 178, 172), (54, 33, 44)),
         "pale_oak": ((233, 226, 220), (121, 100, 90))}
for w, (planks, log) in woods.items():
    flat(w + "_planks", planks)
    flat(w + "_log", log)
    flat(w + "_log_top", shade(planks, 0.95))
    flat(w + "_leaves", (110, 110, 110) if w != "cherry" else (232, 152, 190), edge=False)
flat("azalea_leaves", (104, 140, 60), edge=False)

for n, c in {
    "stone_bricks": (122, 121, 122), "bricks": (150, 97, 83), "andesite": (136, 136, 137), "diorite": (188, 188, 188),
    "granite": (149, 103, 85), "polished_andesite": (132, 135, 134), "polished_diorite": (193, 193, 195),
    "polished_granite": (154, 107, 89), "smooth_stone": (158, 158, 158), "deepslate_bricks": (70, 70, 71),
    "blackstone": (42, 36, 41), "basalt_side": (73, 72, 78), "basalt_top": (80, 81, 86),
    "quartz_block_side": (236, 230, 223), "tuff": (108, 109, 102), "calcite": (223, 224, 220),
    "dripstone_block": (134, 107, 92),
}.items():
    flat(n, c)

colors = {"white": (233, 236, 236), "orange": (240, 118, 19), "magenta": (189, 68, 179), "light_blue": (58, 175, 217),
          "yellow": (248, 197, 39), "lime": (112, 185, 25), "pink": (237, 141, 172), "gray": (62, 68, 71),
          "light_gray": (142, 142, 134), "cyan": (21, 137, 145), "purple": (121, 42, 172), "blue": (53, 57, 157),
          "brown": (114, 71, 40), "green": (84, 109, 27), "red": (160, 39, 34), "black": (20, 21, 25)}
terra = {"white": (209, 178, 161), "orange": (161, 83, 37), "magenta": (149, 88, 108), "light_blue": (113, 108, 137),
         "yellow": (186, 133, 35), "lime": (103, 117, 52), "pink": (161, 78, 78), "gray": (57, 42, 35),
         "light_gray": (135, 107, 98), "cyan": (87, 91, 91), "purple": (118, 70, 86), "blue": (74, 59, 91),
         "brown": (77, 51, 36), "green": (76, 83, 42), "red": (143, 61, 46), "black": (37, 22, 16)}
for k, c in colors.items():
    flat(k + "_wool", c, edge=False)
    flat(k + "_concrete", c)
    flat(k + "_terracotta", terra[k])
flat("terracotta", (152, 94, 67))

for n, c in {
    "glowstone": (171, 131, 84), "sea_lantern": (172, 199, 190), "shroomlight": (240, 146, 70), "magma": (142, 63, 31),
    "crafting_table_top": (144, 103, 60), "crafting_table_side": (130, 96, 58), "crafting_table_front": (140, 100, 60),
    "furnace_top": (110, 110, 110), "furnace_side": (122, 122, 122), "furnace_front": (117, 117, 117),
    "bookshelf": (150, 118, 70), "hay_block_side": (190, 160, 20), "hay_block_top": (168, 140, 10),
    "pumpkin_side": (198, 118, 24), "pumpkin_top": (180, 106, 22), "melon_side": (111, 145, 30),
    "melon_top": (140, 160, 40), "tnt_side": (190, 60, 50), "tnt_top": (150, 150, 150), "tnt_bottom": (150, 150, 150),
    "cactus_side": (15, 110, 30), "cactus_top": (20, 125, 35), "iron_block": (220, 220, 220),
    "gold_block": (246, 208, 61), "diamond_block": (98, 237, 228), "emerald_block": (42, 203, 87),
    "lapis_block": (31, 67, 140), "coal_block": (16, 16, 16), "redstone_block": (170, 24, 5),
    "copper_block": (192, 107, 79), "netherite_block": (66, 61, 63),
}.items():
    flat(n, c)

g = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
ImageDraw.Draw(g).rectangle([0, 0, 15, 15], outline=(200, 225, 230, 255))
save("glass", g)
gp = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
ImageDraw.Draw(gp).rectangle([7, 0, 8, 15], fill=(200, 225, 230, 255))
save("glass_pane_top", gp)

# liquids: single static frame, no animation strips
flat("water_still", (50, 100, 220), edge=False)
flat("water_flow", (60, 110, 225), edge=False)
flat("lava_still", (220, 100, 20), edge=False)
flat("lava_flow", (230, 110, 25), edge=False)

zf.writestr("pack.mcmeta", json.dumps(
    {"pack": {"description": "Bear Basic Textures - flat, simple, no animations", "min_format": 97, "max_format": 97}},
    indent=2))
pi = Image.new("RGBA", (64, 64), (11, 13, 38, 255))
d = ImageDraw.Draw(pi)
d.rectangle([0, 40, 63, 63], fill=(15, 51, 34, 255))
fur, ear, mz, k = (107, 68, 35, 255), (160, 106, 74, 255), (201, 160, 116, 255), (20, 12, 8, 255)
d.rectangle([14, 16, 26, 26], fill=fur)
d.rectangle([38, 16, 50, 26], fill=fur)
d.rectangle([17, 19, 23, 26], fill=ear)
d.rectangle([41, 19, 47, 26], fill=ear)
d.rectangle([12, 22, 52, 52], fill=fur)
d.rectangle([22, 36, 42, 52], fill=mz)
d.rectangle([28, 38, 36, 42], fill=k)
d.rectangle([20, 28, 26, 33], fill=k)
d.rectangle([38, 28, 44, 33], fill=k)
zf.writestr("pack.png", png_bytes(pi))
zf.close()

print("assets written to", app, "-", len(seen), "block textures")
