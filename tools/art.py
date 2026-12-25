"""Turns the pictures in art/ into the game's resources.

python tools/art.py [--preview sheet.png]
Each picture was drawn on one plain colour: that colour is taken away (see-through), the picture is cut to the thing itself and made small.
"""
import sys
from pathlib import Path
import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent; ART = ROOT / "art"; RES = ROOT / "app/src/main/res/drawable-nodpi"
RES.mkdir(parents=True, exist_ok=True)

def cut(name, longest, square=False, near=18, soft=30):
    """The thing of a picture without the plain colour around it: see-through where the colour is the ground's, with the ground's tint taken out of the soft edge."""
    rgb = np.asarray(Image.open(ART / f"{name}.png").convert("RGB")).astype(np.float32)
    edge = np.concatenate([rgb[:12].reshape(-1, 3), rgb[-12:].reshape(-1, 3), rgb[:, :12].reshape(-1, 3), rgb[:, -12:].reshape(-1, 3)]); ground = np.median(edge, axis=0)
    far = np.sqrt(((rgb - ground) ** 2).sum(axis=2)); a = np.clip((far - near) / soft, 0, 1); a = a * a * (3 - 2 * a)
    clear = np.clip((rgb - (1 - a[..., None]) * ground) / np.maximum(a[..., None], .05), 0, 255)
    ys, xs = np.where(a > .3); x0, x1, y0, y1 = xs.min(), xs.max() + 1, ys.min(), ys.max() + 1
    if square:  # a round thing keeps its middle in the middle
        half = max(x1 - x0, y1 - y0) // 2 + 4; cx, cy = (x0 + x1) // 2, (y0 + y1) // 2; x0, x1, y0, y1 = cx - half, cx + half, cy - half, cy + half
    im = Image.fromarray(np.dstack([clear, a * 255]).astype(np.uint8), "RGBA").crop((int(x0), int(y0), int(x1), int(y1)))
    scale = longest / max(im.size); im = im.resize((round(im.width * scale), round(im.height * scale)), Image.LANCZOS)
    out = RES / f"{name.replace('-', '_')}.webp"; im.save(out, "WEBP", quality=90, method=6)
    print(f"{name}: ground #{int(ground[0]):02X}{int(ground[1]):02X}{int(ground[2]):02X}, {im.size}, {out.stat().st_size // 1024} KB"); return im

NAMES = ["ball-red", "ball-gold", "ball-blue", "bell", "cane", "star", "cookie", "sock", "flake", "bow"]
# (The star was drawn with a glow around it, which keeps the ground's blue: it is cut closer.)
tree = cut("tree", 900); made = [cut(n, 220, near=75 if n == "star" else 18, soft=40 if n == "star" else 30) for n in NAMES]

# Where the green of the tree is (not its pot or trunk), as a grid for the rules: an ornament hangs only where there is tree.
COLS, ROWS = 24, 32
px = np.asarray(tree).astype(np.float32); r, g, b, alpha = px[..., 0], px[..., 1], px[..., 2], px[..., 3]
green = (alpha > 128) & (g > r * 1.15) & (g > b * 1.15)
h, w = green.shape; rows = []
for j in range(ROWS):
    y0, y1 = j * h // ROWS, (j + 1) * h // ROWS; row = ""
    for i in range(COLS):
        x0, x1 = i * w // COLS, (i + 1) * w // COLS; row += "#" if green[y0:y1, x0:x1].mean() >= .5 else "."
    rows.append(row)
ys, xs = np.where(green); top = ys.min(); tip_x = int(round(xs[ys <= top + 6].mean() / w * 1000)); tip_y = int(round((top + 4) / h * 1000))
out = ROOT / "app/src/main/java/com/jeiel85/teuri/core/Fir.kt"
out.write_text('package com.jeiel85.teuri.core\n\n'
    '/**\n * Made by tools/art.py from art/tree.png, not by hand: where the green of the tree is in its picture, row by row from the top (\'#\' is tree),\n'
    ' * and where its tip is, in thousandths of the picture\'s width and height.\n */\n'
    'val FIR = listOf(\n' + "".join(f'    "{row}",\n' for row in rows) + ')\n'
    f'const val TIP_X = {tip_x}\nconst val TIP_Y = {tip_y}\n'
    f'/** How wide the picture is for its height. */\nconst val SHAPE = {w / h:.4f}f\n', "utf-8", newline="\n")
print("\n".join(rows)); print("tip", tip_x, tip_y, "shape", round(w / h, 4))
if "--preview" in sys.argv:
    # Laid on a light and on a dark ground, to see the cut edges.
    sheet = Image.new("RGB", (1200 + tree.width, max(tree.height + 30, 560)), "#F4EADB"); sheet.paste(Image.new("RGB", (1200, 280), "#22324A"), (tree.width + 30, 280))
    sheet.paste(tree, (15, 15), tree)
    for k, im in enumerate(made):
        for dark in (0, 1): sheet.paste(im.resize((im.width // 2, im.height // 2), Image.LANCZOS), (tree.width + 40 + k * 114, 60 + dark * 280), im.resize((im.width // 2, im.height // 2), Image.LANCZOS))
    sheet.save(sys.argv[sys.argv.index("--preview") + 1])
