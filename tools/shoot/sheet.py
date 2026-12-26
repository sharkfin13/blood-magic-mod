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
