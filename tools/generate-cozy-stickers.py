"""Generate original transparent stickers for the journal's cozy collection."""
from pathlib import Path
from math import cos, sin, tau
from PIL import Image, ImageChops, ImageDraw, ImageFilter

OUT = Path(__file__).resolve().parents[1] / 'app/src/main/res/drawable-nodpi'
FULL = OUT.parents[1] / 'assets/stickers'
FULL.mkdir(parents=True, exist_ok=True)
INK = '#8b5a44'
CREAM = '#fff5df'
SCALE = 8

def sticker(name, art, family='cozy'):
    im = Image.new('RGBA', (128*SCALE, 128*SCALE))
    d = ImageDraw.Draw(im)
    def coords(values):
        return tuple(round(v*SCALE) for v in values)
    def oval(box, fill, outline=INK, width=3):
        d.ellipse(coords(box), fill, outline, round(width*SCALE))
    def box(bounds, fill, radius=8, outline=INK):
        d.rounded_rectangle(coords(bounds), radius*SCALE, fill, outline, 3*SCALE)
    def poly(points, fill, outline=INK):
        d.polygon([coords(p) for p in points], fill)
        if outline:
            line(points + [points[0]], outline)
    def line(points, fill=INK, width=3):
        d.line([coords(p) for p in points], fill=fill, width=round(width*SCALE), joint='curve')
    def arc(bounds, start, end, fill=INK, width=2):
        d.arc(coords(bounds), start, end, fill, round(width*SCALE))
    def face(x, y):
        for off in (-11, 11):
            oval((x+off-2,y-2,x+off+2,y+3), INK, None)
            oval((x+off-5,y+7,x+off+5,y+12), '#ef9a92', None)
        arc((x-5,y+3,x+5,y+11), 0, 180)

    if art == 'tea':
        oval((85,58,112,89), '#efac95'); oval((92,64,105,82), '#ffffff00', None)
        box((25,51,96,100), '#f2b49d', 18); oval((25,43,96,63), '#b77d55'); face(60,73)
        arc((47,15,61,42), 85, 260, '#c99874', 3); arc((63,12,77,39), 85, 260, '#c99874', 3)
    elif art == 'cloud':
        edge=[(17,71,47,101),(27,43,74,96),(58,36,100,95),(82,60,113,101)]
        for b in edge: oval(b, '#adcadf', '#68849c', 3)
        box((28,72,102,101), '#adcadf', 12, '#68849c')
        for b in [(20,74,46,96),(31,47,72,95),(61,40,97,94),(84,63,109,97)]: oval(b,'#d2e8f4',None)
        d.rectangle(coords((31,76,99,97)), '#d2e8f4'); face(65,70)
    elif art == 'moon':
        oval((24,19,103,103), '#f9ce78')
        oval((55,11,111,69), '#ffffff00', None); face(50,68)
        poly([(96,15),(100,25),(110,29),(100,33),(96,43),(92,33),(82,29),(92,25)], '#f5b761')
    elif art == 'toast':
        box((31,35,99,108), '#d89059', 15); oval((20,23,110,62), '#d89059')
        box((37,40,93,101), '#f9d49a', 13, '#f9d49a'); oval((26,28,104,62), '#f9d49a', None)
        face(65,69); box((54,39,77,51), '#ffe78d', 4, '#f4b66e')
    elif art == 'letter':
        box((17,36,111,97), '#f8d3ab', 11)
        line([(22,92),(62,65),(106,92)]); poly([(18,43),(64,75),(110,43),(106,37),(22,37)], '#fff0ce')
        oval((50,60,64,74), '#e9827c', None); oval((63,60,77,74), '#e9827c', None)
        poly([(51,68),(63,83),(76,68)], '#e9827c', None)
    elif art == 'star':
        poly([(63,14),(77,44),(111,48),(86,72),(93,106),(64,90),(35,106),(41,73),(16,49),(50,44)], '#ffda83')
        face(63, 60)
    elif art == 'berry':
        poly([(55,21),(63,14),(69,25),(87,22),(80,37),(65,43),(47,36),(43,25)], '#8ca96f')
        oval((28,36,101,108), '#ef9a93'); face(64,62)
        for x,y in [(41,51),(85,51),(43,84),(57,91),(72,88),(84,83)]: oval((x,y,x+4,y+6), CREAM, None)
    elif art == 'book':
        poly([(17,34),(43,29),(63,38),(85,29),(111,35),(111,96),(86,91),(63,101),(40,91),(17,96)], '#ddb08b')
        poly([(22,34),(43,30),(63,41),(85,30),(106,34),(106,87),(84,85),(63,95),(42,85),(22,88)], CREAM)
        line([(63,42),(63,91)]); line([(29,53),(43,50),(55,56)], '#cf9d78'); line([(29,68),(43,65),(55,71)], '#cf9d78')
        poly([(86,31),(96,32),(96,64),(91,58),(86,64)], '#ea9d86')
    elif art == 'flower':
        line([(63,67),(64,111)], '#65906c', 5)
        poly([(64,99),(44,81),(32,84),(44,98),(64,103)], '#a8c593', None)
        poly([(65,94),(82,79),(94,81),(85,94),(65,101)], '#95b282', None)
        for i in range(7):
            x,y = 64+cos(i*tau/7)*21, 48+sin(i*tau/7)*21
            oval((x-12,y-13,x+12,y+13), '#f2a9b0')
        oval((50,34,78,62), '#f5cb76')
    elif art == 'leaf':
        line([(46,112),(60,82),(68,49),(73,18)], '#698969', 4)
        for i in range(5):
            x,y = 57+i*3, 90-i*15
            w = 22 - i*2
            poly([(x-1,y),(x-w,y-7),(x-w-4,y-18),(x-9,y-15)], '#90ad82', '#678b6d')
            poly([(x,y),(x+w,y-5),(x+w+6,y-15),(x+11,y-13)], '#b0c890', '#678b6d')
    elif art == 'paw':
        for x,y in [(31,49),(49,34),(73,31),(94,43)]: oval((x-9,y-11,x+9,y+11), '#e8a99d')
        oval((40,52,94,100), '#e8a99d')
    elif art == 'heart':
        oval((19,27,69,77), '#ed9d9d', None); oval((59,27,109,77), '#ed9d9d', None)
        poly([(22,54),(45,43),(85,43),(106,54),(101,73),(64,105),(28,74)], '#ed9d9d', None)
        arc((19,27,69,77), 175, 332); arc((59,27,109,77), 208, 366)
        line([(20,54),(25,70),(64,105),(102,70),(108,54)])
        arc((28,34,52,58), 184, 260, '#fff0df', 4)
    elif art == 'camera':
        box((37,30,73,56), '#737982', 6)
        box((16,42,112,97), '#6f7983', 12)
        box((18,44,110,65), '#c7cbd0', 9)
        box((85,49,103,59), '#faf0d9', 3)
        oval((42,48,89,95), '#d2c9bc'); oval((49,55,82,88), '#46556b')
        oval((55,58,72,69), '#abc3d2', None)
    elif art == 'drink':
        poly([(35,43),(94,43),(85,108),(44,108)], '#dfb890')
        line([(65,45),(70,16),(86,15)], '#d29289', 5)
        box((30,36,98,47), CREAM, 5); face(64,64)
        for x,y in [(51,90),(62,96),(74,89),(78,98)]: oval((x-3,y-3,x+3,y+3), INK, None)
    elif art == 'butterfly':
        for x in (21,64):
            oval((x,32,x+43,72), '#c3afe2', '#9478a8')
            oval((x+6,60,x+36,92), '#edafc2', '#9478a8')
        oval((59,48,69,92), '#a883ad', '#806384')
        line([(62,50),(55,35),(48,32)], '#806384', 2)
        line([(66,50),(73,35),(80,32)], '#806384', 2)
        for x in (40,86): oval((x-6,45,x+6,57), CREAM, None)
    elif art.startswith('tape_'):
        pink = art == 'tape_pink'
        edge = [(8,45),(120,45),(116,51),(121,56),(117,62),(121,69),(116,75),(119,82),
                (7,82),(11,76),(7,70),(11,64),(7,57),(11,51)]
        poly(edge, '#f5c7c0b5' if pink else '#d4e2c5b5', None)
        pattern = Image.new('RGBA', im.size)
        paper = d
        d = ImageDraw.Draw(pattern)
        if pink:
            for i,x in enumerate(range(15,117,17)):
                y = 54 + 17*(i%2)
                for j in range(5):
                    px,py = x+cos(j*tau/5)*2.7,y+sin(j*tau/5)*2.7
                    oval((px-2,py-2,px+2,py+2), '#fff3ebdc', None)
                oval((x-1.4,y-1.4,x+1.4,y+1.4), '#d7858bd8', None)
                oval((x+4,y+3,x+8,y+5), '#8fab8dac', None)
                oval((x+6,70 if i%2==0 else 52,x+8,72 if i%2==0 else 54), '#fff4e7be', None)
        else:
            for x in range(12,122,12):
                d.rectangle(coords((x,45,x+5,82)), '#7fa78d80')
            for y in range(48,83,11):
                d.rectangle(coords((7,y,122,y+5)), '#8caf9280')
                for x in range(12,122,12):
                    d.rectangle(coords((x,y,x+5,y+5)), '#60947c9b')
        # Keep the pattern within the torn silhouette.
        pattern.putalpha(ImageChops.multiply(pattern.getchannel('A'), im.getchannel('A')))
        im.alpha_composite(pattern)
        d = paper
        line([(12,45),(115,45)], '#fff8ef88', 1)
        line([(12,81),(115,81)], '#76605150', 1)
    elif art.startswith('pin_'):
        coral = art == 'pin_coral'
        edge = '#b47778' if coral else '#7895ad'
        fill = '#ebacac' if coral else '#aac6df'
        rim = '#f4c5c3' if coral else '#c7dbee'
        # A straight-down view keeps the whole sticker inside the pin head.
        oval((25,25,103,103), fill, edge, 2)
        oval((31,31,97,97), fill, rim, 1.5)
    if not art.startswith(('tape_', 'pin_')):
        # Expand at quarter size, then smooth the die-cut edge back to full size.
        alpha = im.getchannel('A').resize((256, 256), Image.Resampling.LANCZOS)
        alpha = alpha.filter(ImageFilter.MaxFilter(13)).resize(im.size, Image.Resampling.LANCZOS)
        border = Image.new('RGBA', im.size, '#fffaf2')
        border.putalpha(alpha)
        im = Image.alpha_composite(border, im)
    if art.startswith('tape_'):
        im = im.crop(coords((0, 40, 128, 87)))
    im.save(FULL / f'{family}-{name}.png', optimize=True)
    im.thumbnail((128, 128), Image.Resampling.LANCZOS)
    prefix = 'sticker_' if family == 'cozy' else f'sticker_{family}_'
    im.save(OUT / f'{prefix}{name}.png', optimize=True)

for name in ('tea','cloud','moon','toast','letter','star','berry','book'):
    sticker(name, name)
for name in ('paw','heart','flower','leaf','camera','drink','butterfly'):
    sticker(name, name, 'paper')
for name in ('tape_pink','tape_green','pin_coral','pin_blue'):
    sticker(name, name, 'journal')

