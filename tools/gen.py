"""武器の絵を作る(16x16)"""
import os
from PIL import Image

OUT = 'src/main/resources/assets/bodymagic/textures/item'
os.makedirs(OUT, exist_ok=True)
DARK, RED, LIGHT = (74, 4, 14, 255), (168, 16, 36, 255), (240, 80, 96, 255)


def save(name, pixels):
    size = 8 if OUT.endswith('particle') else 16
    im = Image.new('RGBA', (size, size))
    for (x, y), c in pixels.items():
        if 0 <= x < size and 0 <= y < size:
            im.putpixel((x, y), c)
    im.save(f'{OUT}/{name}.png')


blade = {}
for i in range(10):
    x, y = 5 + i, 10 - i
    blade[x, y] = RED
    blade[x - 1, y] = LIGHT
    blade[x, y + 1] = DARK
for x, y in [(3, 9), (4, 10), (5, 11), (6, 12), (3, 12), (2, 13), (1, 14)]:
    blade[x, y] = DARK
save('blood_blade', blade)

whip = {(1 + i, 14 - i): DARK for i in range(4)}
for i, p in enumerate([(5, 10), (6, 9), (6, 8), (6, 7), (7, 6), (8, 5), (9, 5), (10, 6), (11, 7), (12, 7), (13, 6), (14, 5), (14, 4), (13, 3), (12, 2)]):
    whip[p] = LIGHT if i % 3 == 0 else RED
save('blood_whip', whip)

# 血の水滴の粒(しずく形)
OUT = 'src/main/resources/assets/bodymagic/textures/particle'
os.makedirs(OUT, exist_ok=True)
SHAPE = ['...d....', '...d....', '..drd...', '..drd...', '.drrrd..', '.dlrrd..', '.drrrd..', '..ddd...']
save('blood_drop', {(x, y): {'d': DARK, 'r': RED, 'l': LIGHT}[c]
                    for y, row in enumerate(SHAPE) for x, c in enumerate(row) if c != '.'})
