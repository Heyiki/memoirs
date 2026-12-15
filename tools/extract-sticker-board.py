"""Cut the transparent stickers out of the supplied watercolor reference board.

Usage: python tools/generate-cozy-stickers.py
       python tools/extract-sticker-board.py <reference-board.png>
"""
from collections import deque
from pathlib import Path
import sys
from PIL import Image, ImageDraw, ImageFilter

MAIN = Path(__file__).resolve().parents[1] / 'app/src/main'
source = Image.open(sys.argv[1]).convert('RGB')
assert source.size == (1536, 1024), 'Expected the original 1536 × 1024 board'

for name, bounds in [
    ('paper-cat', (661, 16, 938, 290)),
    ('journal-calico', (951, 40, 1228, 291)),
    ('journal-black_cat', (1243, 16, 1520, 291)),
    ('journal-sleepy_cat', (14, 31, 367, 289)),
    ('journal-shiba', (412, 270, 674, 542)),
    ('journal-corgi', (29, 302, 380, 526)),
    ('journal-poodle', (675, 301, 985, 547)),
    ('journal-daisy', (501, 548, 724, 803)),
    ('journal-tulip', (722, 548, 910, 809)),
    ('journal-fern', (923, 555, 1089, 808)),
    ('journal-lavender', (1307, 547, 1521, 814)),
]:
    art = source.crop(bounds)
    width, height = art.size
    # The outline is brighter and less saturated than the beige board.
    mask = Image.new('L', art.size)
    mask.putdata([255 if r >= 249 and g >= 236 and b >= 221 else 0 for r,g,b in art.getdata()])
    mask = mask.filter(ImageFilter.MaxFilter(7)).filter(ImageFilter.MinFilter(7))
    draw = ImageDraw.Draw(mask)
    draw.rectangle((0, 0, width-1, height-1), outline=0, width=1)
    ImageDraw.floodfill(mask, (0, 0), 128)
    mask = mask.point(lambda p: 0 if p == 128 else 255)
    # Keep the sticker and its larger hand-drawn accents, dropping stray pixels.
    data = bytearray(mask.tobytes())
    clean = bytearray(len(data))
    for start, value in enumerate(data):
        if not value:
            continue
        data[start] = 0
        group = [start]
        queue = deque(group)
        while queue:
            pos = queue.popleft()
            for neighbor in (pos-1, pos+1, pos-width, pos+width):
                # The outermost pixel is transparent, so no row can wrap.
                if data[neighbor]:
                    data[neighbor] = 0
                    queue.append(neighbor)
                    group.append(neighbor)
        if len(group) >= 84:
            for pos in group:
                clean[pos] = 255
    mask = Image.frombytes('L', art.size, bytes(clean)).filter(ImageFilter.GaussianBlur(.65))
    art.putalpha(mask)
    art = art.crop(mask.getbbox())
    ratio = 1000/max(art.size)
    art = art.resize(tuple(round(n*ratio) for n in art.size), Image.Resampling.LANCZOS)
    # A little transparent padding keeps watercolor edges from touching the handles.
    sticker = Image.new('RGBA', (art.width+24, art.height+24))
    sticker.paste(art, (12, 12))
    sticker.save(MAIN / 'assets/stickers' / f'{name}.png', optimize=True)
    sticker.thumbnail((128, 128), Image.Resampling.LANCZOS)
    sticker.save(MAIN / 'res/drawable-nodpi' / f'sticker_{name.replace("-", "_")}.png', optimize=True)
