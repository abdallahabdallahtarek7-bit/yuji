import math, random, os
from PIL import Image

R = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "assets", "jjk", "textures") + "/"
for d in ("skin", "entity", "particle"):
    os.makedirs(R + d, exist_ok=True)
random.seed(7)

# ---------------------------------------------------------------- skins
def faces(u, v, w, h, d):
    return {
        "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d),
        "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
        "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h),
    }

def fill(img, rect, col):
    x, y, w, h = rect
    for i in range(w):
        for j in range(h):
            img.putpixel((x + i, y + j), col)

def px(img, rect, x, y, col):
    img.putpixel((rect[0] + x, rect[1] + y), col)

PARTS = {  # name: (u, v, w, h, d)
    "head": (0, 0, 8, 8, 8), "hat": (32, 0, 8, 8, 8), "body": (16, 16, 8, 12, 4),
    "rarm": (40, 16, 4, 12, 4), "larm": (32, 48, 4, 12, 4),
    "rleg": (0, 16, 4, 12, 4), "lleg": (16, 48, 4, 12, 4),
}

def shade(c, f):
    return tuple(max(0, min(255, int(x * f))) for x in c[:3]) + (255,)

def hair_pixels(img, f, hair, dark):
    # f = faces of head or hat
    fill(img, f["top"], hair)
    fill(img, f["back"], hair)
    for side in ("right", "left"):
        r = f[side]
        for i in range(r[2]):
            for j in range(3 if i > 1 else 4):
                px(img, r, i, j, hair)
    fr = f["front"]
    for i in range(8):
        for j in range(2):
            px(img, fr, i, j, hair)
    for i in (0, 1, 3, 4, 6, 7):  # fringe spikes
        px(img, fr, i, 2, hair)
    px(img, fr, 0, 3, hair); px(img, fr, 7, 3, hair)
    for i in range(8):
        px(img, fr, i, 0, dark)

def make_skin(name, skin, hair, hairdark, eye, top, topdark, pants, shoe, accent, tattoo=None, sleeves_skin=False, white_bottom=False):
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    P = {k: faces(*v) for k, v in PARTS.items()}
    # head
    for k, r in P["head"].items(): fill(img, r, skin)
    hair_pixels(img, P["head"], hair, hairdark)
    fr = P["head"]["front"]
    for x0 in (1, 5):  # eyes
        px(img, fr, x0, 4, (255, 255, 255, 255)); px(img, fr, x0 + 1, 4, eye)
        px(img, fr, x0, 3, shade(hair, 0.7)); px(img, fr, x0 + 1, 3, shade(hair, 0.7))
    for i in (3, 4): px(img, fr, i, 6, shade(skin, 0.7))
    px(img, fr, 3, 5, shade(skin, 0.9)); px(img, fr, 4, 5, shade(skin, 0.9))
    # hat layer (spiky hair volume)
    h = P["hat"]
    fill(img, h["top"], hair)
    for side in ("right", "left", "back"):
        r = h[side]
        for i in range(r[2]):
            px(img, r, i, 0, hair)
            if i % 2 == 0: px(img, r, i, 1, hair)
    for i in (0, 2, 4, 6): px(img, h["front"], i, 0, hair)
    # body
    for k, r in P["body"].items(): fill(img, r, top)
    b = P["body"]
    for k in ("front", "back"):
        r = b[k]
        for i in range(8):
            for j in range(12):
                if (i + j) % 7 == 0: px(img, r, i, j, topdark)
        for i in range(8): px(img, r, i, 0, accent); px(img, r, i, 1, accent)
    for j in range(2, 12): px(img, b["front"], 3, j, shade(top, 1.4)); px(img, b["front"], 4, j, shade(top, 1.4))
    for j in range(12, 12): pass
    # arms / legs
    for nm in ("rarm", "larm"):
        for k, r in P[nm].items():
            fill(img, r, skin if sleeves_skin else top)
        if not sleeves_skin:
            for k in ("front", "back", "left", "right"):
                r = P[nm][k]
                for i in range(r[2]):
                    for j in (10, 11): px(img, r, i, j, skin)
                    px(img, r, i, 0, shade(top, 1.2))
    for nm in ("rleg", "lleg"):
        for k, r in P[nm].items():
            fill(img, r, pants)
        for k in ("front", "back", "left", "right"):
            r = P[nm][k]
            for i in range(r[2]):
                for j in (10, 11): px(img, r, i, j, shoe)
                if white_bottom and j == 0: pass
    if white_bottom:
        for nm in ("rleg", "lleg"):
            for k in ("front", "back", "left", "right"):
                r = P[nm][k]
                for i in range(r[2]):
                    for j in range(10):
                        px(img, r, i, j, shade(pants, 1.0 - 0.05 * ((i + j) % 3)))
    if tattoo:
        tattoo(img, P)
    return img

# -- Yuji
yuji = make_skin("yuji", (241, 201, 170, 255), (226, 118, 112, 255), (150, 70, 80, 255), (120, 60, 30, 255),
                 (28, 32, 62, 255), (22, 25, 50, 255), (24, 26, 48, 255), (12, 12, 16, 255), (192, 38, 52, 255))
# Yuji skin now comes from tools/convert_user_skin.py (user-supplied HD skin)

# -- Sukuna
def sukuna_marks(img, P):
    black = (20, 10, 16, 255)
    fr = P["head"]["front"]
    # cheek bands + nose bridge band + chin line
    for j in (4, 5, 6):
        px(img, fr, 0, j, black); px(img, fr, 7, j, black)
    for i in (3, 4): px(img, fr, i, 4, black)
    for i in (3, 4): px(img, fr, i, 7, black)
    for x0 in (1, 5):  # second pair of eyes (red) under the first
        px(img, fr, x0, 5, (200, 20, 30, 255)); px(img, fr, x0 + 1, 5, (200, 20, 30, 255))
    # torso: bare chest with black stripes
    b = P["body"]
    for k in ("front", "back"):
        r = b[k]
        for i in range(8):
            for j in range(12):
                px(img, r, i, j, (236, 194, 165, 255))
        for j in (2, 3, 5, 6, 8):
            for i in range(1, 7): px(img, r, i, j, black)
        for j in range(0, 9): px(img, r, 3, j, black); px(img, r, 4, j, black)
        for i in range(8):
            for j in (9, 10, 11): px(img, r, i, j, (225, 225, 235, 255) if j != 10 else (90, 40, 120, 255))
    for k in ("left", "right", "top", "bottom"):
        fill(img, b[k], (236, 194, 165, 255))
    for nm in ("rarm", "larm"):
        for k in ("front", "back", "left", "right"):
            r = P[nm][k]
            for i in range(r[2]):
                for j in range(12):
                    px(img, r, i, j, (236, 194, 165, 255))
                for j in (2, 3, 6, 7, 10): px(img, r, i, j, black)
    # beard-ish chin hint, markings on hat-free area
sukuna = make_skin("sukuna", (236, 194, 165, 255), (236, 140, 168, 255), (190, 90, 130, 255), (170, 10, 20, 255),
                   (236, 194, 165, 255), (200, 160, 130, 255), (228, 228, 238, 255), (50, 30, 60, 255), (236, 194, 165, 255),
                   tattoo=sukuna_marks, sleeves_skin=True, white_bottom=True)
sukuna.save(R + "skin/sukuna.png")

# ------------------------------------------------------- curse textures
PAL = [  # base, wisp
    ((46, 40, 62), (150, 125, 220)),
    ((26, 52, 48), (90, 230, 190)),
    ((60, 44, 22), (250, 175, 60)),
    ((62, 20, 20), (255, 95, 50)),
    ((16, 5, 10), (235, 25, 70)),
]

def noise(x, y, s):
    return (math.sin(x * 0.55 + math.sin(y * 0.31 + s) * 3.1) + math.sin(y * 0.47 + math.sin(x * 0.23 - s) * 2.7)
            + math.sin((x + y) * 0.21 + s * 2)) / 3.0

EYES = [(9, 11), (10, 11), (13, 11), (14, 11), (9, 12), (14, 12),   # humanoid head front (8,8)-(16,16)
        (39, 8), (40, 8), (42, 8), (43, 8), (39, 9), (43, 9)]       # beast head front

for g, (base, wisp) in enumerate(PAL):
    img = Image.new("RGBA", (64, 64)); glow = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    for x in range(64):
        for y in range(64):
            n = noise(x, y, g * 1.7)
            w = max(0.0, abs(n) * 2 - 0.9)
            t = min(1.0, w * 2.2)
            c = tuple(int(base[k] * (1 - t) + wisp[k] * t * 0.85) for k in range(3))
            j = random.randint(-6, 6)
            c = tuple(max(0, min(255, v + j)) for v in c)
            a = 240 if random.random() > 0.04 else 120
            img.putpixel((x, y), c + (a,))
            if t > 0.55:
                glow.putpixel((x, y), wisp + (int(160 * t),))
    for (ex, ey) in EYES:
        img.putpixel((ex, ey), (255, 255, 255, 255))
        glow.putpixel((ex, ey), (255, 255, 255, 255))
        if ex + 1 < 64: glow.putpixel((min(63, ex), ey - 1), wisp + (200,))
    img.save(R + "entity/curse_g%d.png" % g)
    glow.save(R + "entity/curse_g%d_glow.png" % g)

# ------------------------------------------------------ particle sprites
def radial(name, inner, outer, core=(255, 255, 255), size=16, power=1.8, tint_edge=None):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0)); c = (size - 1) / 2
    for x in range(size):
        for y in range(size):
            d = math.hypot(x - c, y - c) / c
            if d >= 1: continue
            a = (1 - d) ** power
            col = tuple(int(outer[k] * d + inner[k] * (1 - d)) for k in range(3))
            if d < 0.25: col = tuple(int((core[k] + col[k]) / 2) for k in range(3))
            img.putpixel((x, y), col + (int(255 * min(1, a * 1.4)),))
    img.save(R + "particle/" + name + ".png")

radial("cursed_energy", (200, 170, 255), (110, 60, 220))
radial("red_spark", (255, 235, 200), (255, 50, 20), core=(255, 255, 255), power=1.3)

# black spark: angular dark shard with a red rim
img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
for x in range(16):
    for y in range(16):
        dx, dy = x - 7.5, y - 7.5
        u = (dx + dy) / 1.414; v = (dx - dy) / 1.414
        s = abs(u) / 7.5 + (abs(v) / 2.2) ** 1.0
        if s < 1:
            if s > 0.78: img.putpixel((x, y), (210, 10, 30, 255))
            else: img.putpixel((x, y), (6, 0, 10, 255))
img.save(R + "particle/black_spark.png")

# slash flash: thin diagonal streak, white core red rim
img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
for x in range(16):
    for y in range(16):
        dx, dy = x - 7.5, y - 7.5
        u = (dx + dy) / 1.414; v = (dx - dy) / 1.414
        s = abs(u) / 8.0 + (abs(v) / 1.3)
        if s < 1:
            if s < 0.45: img.putpixel((x, y), (255, 255, 255, 255))
            else: img.putpixel((x, y), (255, 40, 60, 220))
img.save(R + "particle/slash_flash.png")
print("textures ok")
