"""撮ったスクショを、型と視点ごとに1枚にまとめる"""
import glob
import os
import re
import sys
from PIL import Image, ImageDraw

src, out = sys.argv[1], sys.argv[2]
os.makedirs(out, exist_ok=True)
groups = {}
for f in glob.glob(f'{src}/**/*.png', recursive=True):
    m = re.search(r'(blade|string)_(c?\d)_t(\d+)', os.path.basename(f))
    if m:
        groups.setdefault(f'{m[1]}_{m[2]}', []).append((int(m[3]), f))
for name, files in groups.items():
    W, H = (854, 480) if '_c' in name else (427, 240)
    sheet = Image.new('RGB', (W * 3, H * ((len(files) + 2) // 3)))
    for i, (t, f) in enumerate(sorted(files)):
        im = Image.open(f).convert('RGB').resize((W, H))
        ImageDraw.Draw(im).text((4, 4), f't={t}', fill=(255, 255, 0))
        sheet.paste(im, (i % 3 * W, i // 3 * H))
    sheet.save(f'{out}/{name}.jpg', quality=85)

# 構えの角度の見本を、A〜Dの1枚にする
angles = sorted(glob.glob(f'{src}/**/*angle_?*.png', recursive=True), key=lambda f: re.search(r'angle_(\d)', f)[1])
if angles:
    sheet = Image.new('RGB', (854 * 2, 480 * 2))
    for i, f in enumerate(angles[:4]):
        im = Image.open(f).convert('RGB').resize((854, 480))
        draw = ImageDraw.Draw(im)
        draw.rectangle([10, 10, 70, 70], fill=(0, 0, 0))
        draw.text((28, 14), 'ABCD'[i], fill=(255, 255, 0), font_size=44)
        sheet.paste(im, (i % 2 * 854, i // 2 * 480))
    sheet.save(f'{out}/angles.jpg', quality=88)
