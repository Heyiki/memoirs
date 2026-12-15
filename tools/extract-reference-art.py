"""Extract decorative artwork from the user-supplied concept board.

Usage: python tools/extract-reference-art.py <concept-board.png>
The app draws all names, dates, controls and record content itself.
"""
from pathlib import Path
import sys
from PIL import Image, ImageChops, ImageFilter, ImageDraw

source = Image.open(sys.argv[1]).convert("RGB")
out = Path(__file__).resolve().parents[1] / "app/src/main/res/drawable-nodpi"
out.mkdir(parents=True, exist_ok=True)

header = source.crop((32, 116, 423, 315))
def soft_patch(sample, target, size, feather, inset):
    patch = source.crop(sample).resize(size).filter(ImageFilter.GaussianBlur(2))
    mask = Image.new("L", size)
    x, y = inset
    ImageDraw.Draw(mask).rectangle((x, y, size[0] - x - 1, size[1] - y - 1), fill=255)
    header.paste(patch, target, mask.filter(ImageFilter.GaussianBlur(feather)))

# Remove the printed brand and settings icon before drawing live controls.
soft_patch((34, 119, 218, 137), (0, 6), (188, 116), 5, (5, 5))
soft_patch((350, 133, 376, 172), (328, 4), (57, 61), 4, (6, 4))
header.save(out / "reference_header.png")
source.crop((329, 465, 422, 484)).save(out / "reference_shelf_plank.png")

for name, box in [
    ("honey", (39, 322, 134, 467)),
    ("sky", (143, 322, 229, 467)),
    ("sage", (239, 322, 329, 467)),
]:
    cover = source.crop(box)
    # Preserve the illustration, binding and paper edges; replace printed names.
    x0, y0, x1, y1 = (10, 87, cover.width - 6, 119)
    patch = cover.crop((x0, 80, x1, 86)).resize((x1 - x0, y1 - y0))
    cover.paste(patch, (x0, y0))
    cover.save(out / f"reference_cover_{name}.png")

# Separate the binding and cover face from the artwork so they can be reused
# with any color or decoration. These layers share the blue book's crop.
sky = Image.open(out / "reference_cover_sky.png").convert("RGBA")
mountain = sky.crop((17, 30, 72, 78))
mountain.save(out / "notebook_mountain.png")
sage = Image.open(out / "reference_cover_sage.png").convert("RGBA")
sprig = sage.crop((27, 17, 75, 83))
sprig_alpha = Image.new("L", sprig.size)
for y in range(sprig.height):
    for x in range(sprig.width):
        r, g, b, _ = sprig.getpixel((x, y))
        sprig_alpha.putpixel((x, y), min(255, max(0, (154 - g) * 12, (134 - b) * 12)))
sprig.putalpha(sprig_alpha)
sprig.save(out / "notebook_sprig.png")

# Patch over the printed mountain using the surrounding paper, keeping the
# original binding, edge highlights and recessed frame in the face texture.
face = sky.convert("L")
patch = face.crop((73, 23, 78, 84)).resize((66, 61), Image.Resampling.BICUBIC)
patch_mask = Image.new("L", patch.size)
ImageDraw.Draw(patch_mask).rectangle((4, 4, 61, 57), fill=255)
face.paste(patch, (11, 23), patch_mask.filter(ImageFilter.GaussianBlur(1)))
# Center the tone at 128; the app maps that neutral tone to the chosen color.
face = face.point(lambda p: max(0, min(255, 128 + p - 158))).convert("RGBA")
face_mask = Image.new("L", face.size)
ImageDraw.Draw(face_mask).rounded_rectangle((1, 1, 83, 136), radius=8, fill=255)
face.putalpha(face_mask)
face.save(out / "notebook_cover_texture.png")

binding_mask = Image.new("L", sky.size)
draw = ImageDraw.Draw(binding_mask)
draw.rounded_rectangle((0, 3, 85, 140), radius=8, fill=255)
draw.rectangle((18, 134, 29, 144), fill=255)
sky.putalpha(binding_mask)
sky.save(out / "notebook_binding.png")

footer = source.crop((31, 978, 340, 1109)).convert("RGBA")
mask = Image.new("L", footer.size, 255)
draw = ImageDraw.Draw(mask)
for y in range(22):
    draw.line((0, y, footer.width, y), fill=round(255 * y / 22))
for x in range(33):
    for y in range(footer.height):
        px = footer.width - 1 - x
        mask.putpixel((px, y), round(mask.getpixel((px, y)) * x / 33))
footer.putalpha(mask)
footer.save(out / "reference_footer.png")
source.crop((887, 181, 917, 823)).save(out / "reference_binding.png")
source.crop((1032, 128, 1140, 167)).resize((432, 156)).save(out / "reference_paper.png")

def sticker_crop(name, box):
    art = source.crop(box).convert("RGBA")
    mask = Image.new("L", art.size)
    for y in range(2, art.height - 2):
        for x in range(2, art.width - 2):
            r, g, b, _ = art.getpixel((x, y))
            if r < 223 or g < 194 or (r > 244 and g > 241 and b > 234):
                mask.putpixel((x, y), 255)
    mask = mask.filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.MinFilter(3))
    ImageDraw.floodfill(mask, (0, 0), 100)
    mask = mask.point(lambda pixel: 0 if pixel == 100 else 255)
    # Constrain colors shared by the flattened background and the sticker outline.
    outlines = {
        "heart": [(6, 11), (14, 5), (23, 6), (28, 11), (35, 5), (44, 5), (51, 12),
                  (53, 23), (47, 33), (31, 47), (26, 48), (7, 33), (2, 23), (2, 16)],
        "flower": [(24, 3), (33, 1), (40, 5), (43, 13), (49, 13), (54, 17), (57, 24),
                   (55, 30), (49, 34), (49, 42), (44, 51), (35, 53), (27, 49), (20, 53),
                   (11, 51), (7, 46), (6, 40), (9, 34), (3, 30), (1, 24), (3, 17),
                   (8, 12), (16, 11), (19, 13), (20, 7)],
        "leaf": [(10, 11), (21, 11), (27, 3), (38, 3), (44, 9), (43, 18), (39, 25),
                 (48, 24), (48, 31), (43, 36), (34, 39), (29, 45), (24, 49), (19, 49),
                 (18, 58), (13, 61), (9, 57), (11, 49), (7, 47), (3, 43), (2, 36),
                 (4, 30), (8, 28), (6, 22), (6, 16)],
        "butterfly": [(8, 10), (15, 10), (22, 14), (27, 18), (29, 16), (33, 22),
                      (38, 17), (42, 18), (49, 12), (55, 11), (59, 8), (65, 9), (66, 16),
                      (63, 25), (59, 30), (56, 32), (59, 38), (58, 43), (54, 47), (48, 48),
                      (43, 46), (39, 42), (36, 46), (31, 48), (24, 49), (20, 45), (19, 40),
                      (20, 35), (15, 33), (9, 28), (6, 23), (5, 16)],
    }
    if name in outlines:
        outline = Image.new("L", art.size)
        ImageDraw.Draw(outline).polygon(outlines[name], fill=255)
        mask = ImageChops.multiply(mask, outline)
    art.putalpha(mask.filter(ImageFilter.GaussianBlur(.55)))
    art.save(out / f"reference_{name}.png")

for name, box in [
    ("cat", (911, 908, 984, 965)),
    ("paw", (1014, 909, 1078, 965)),
    ("heart", (1108, 910, 1164, 964)),
    ("flower", (1204, 905, 1266, 963)),
    ("camera", (1016, 972, 1081, 1029)),
    ("drink", (1110, 971, 1160, 1034)),
    ("butterfly", (1198, 971, 1265, 1033)),
    ("leaf", (918, 973, 970, 1037)),
]:
    sticker_crop(name, box)
