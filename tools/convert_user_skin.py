"""Convert the user's HD legacy (64x32 layout, 4x scale) Yuji skin into a modern 64x64 layout PNG
(256x256) + a 'marked' variant with Sukuna's face markings, for the possession cutscene."""
from PIL import Image
import os
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "src", "main", "resources", "assets", "jjk", "textures", "skin")
S = 4  # HD scale (256 wide = 64 * 4)

src = Image.open(os.path.join(HERE, "yuji_source.png")).convert("RGB")
small = src.resize((64 * S, 32 * S), Image.BOX)   # undo the 2x preview upscale, averaging the noise

def is_white(c): return min(c) >= 238

img = Image.new("RGBA", (64 * S, 64 * S), (0, 0, 0, 0))
for x in range(64 * S):
    for y in range(32 * S):
        c = small.getpixel((x, y))
        img.putpixel((x, y), (0, 0, 0, 0) if is_white(c) else c + (255,))

def rect_opaque(x0, y0, x1, y1):  # base layer: vanilla makes these opaque (white eyes etc. stay white)
    for x in range(x0 * S, x1 * S):
        for y in range(y0 * S, y1 * S):
            r, g, b, a = img.getpixel((x, y))
            if a == 0:
                img.putpixel((x, y), small.getpixel((x, y)) + (255,))
rect_opaque(0, 0, 32, 16); rect_opaque(0, 16, 56, 32)

def copy_rect(x, y, xo, yo, w, h):  # vanilla legacy-skin conversion, mirrored horizontally
    for i in range(w * S):
        for j in range(h * S):
            p = img.getpixel((x * S + i, y * S + j))
            img.putpixel(((x + xo) * S + (w * S - 1 - i), (y + yo) * S + j), p)
for a in [(4, 16, 16, 32, 4, 4), (8, 16, 24, 32, 4, 4), (0, 20, 24, 32, 4, 12), (4, 20, 16, 32, 4, 12),
          (8, 20, 8, 32, 4, 12), (12, 20, 16, 32, 4, 12), (44, 16, -8, 32, 4, 4), (48, 16, -8, 32, 4, 4),
          (40, 20, 0, 32, 4, 12), (44, 20, -8, 32, 4, 12), (48, 20, -16, 32, 4, 12), (52, 20, -8, 32, 4, 12)]:
    copy_rect(*a)
img.save(os.path.join(OUT, "yuji.png"))

# marked variant: Sukuna's face markings + red eyes drawn on Yuji's face (face front = (8,8,8,8))
m = img.copy()
def block(px, py, col):  # one logical 64x64 pixel
    for i in range(S):
        for j in range(S):
            m.putpixel((px * S + i, py * S + j), col)
black = (20, 8, 14, 255)
for j in (4, 5, 6):
    block(8, 8 + j, black); block(15, 8 + j, black)       # cheek bands
for i in (11, 12): block(i, 12, black); block(i, 15, black)  # nose bridge + chin
for x0 in (9, 13):                                          # second pair of eyes
    block(x0, 13, (200, 20, 30, 255)); block(x0 + 1, 13, (200, 20, 30, 255))
for x0 in (9, 13): block(x0 + 1, 12, (170, 10, 20, 255))  # pupils -> red
for bx in (44, 52, 36, 44):                                  # wrist bands on both arms (front faces)
    pass
for (bx, by) in [(44, 30), (45, 30), (46, 30), (47, 30), (36, 62), (37, 62), (38, 62), (39, 62)]:
    block(bx, by, black)
m.save(os.path.join(OUT, "yuji_marked.png"))
print("converted", img.size)
