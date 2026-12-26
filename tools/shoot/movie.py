"""1tickごとのスクショ(mov_番号)を、半分の速さの動画にする"""
import glob
import os
import re
import shutil
import subprocess
import sys
import tempfile

frames = {}
for f in glob.glob(f'{sys.argv[1]}/**/*.png', recursive=True):
    m = re.search(r'mov_(\d{4})', os.path.basename(f))
    if m:
        frames[int(m[1])] = f
with tempfile.TemporaryDirectory() as tmp:
    for i, n in enumerate(sorted(frames)):
        shutil.copy(frames[n], f'{tmp}/{i:04d}.png')
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-framerate', '10', '-i', f'{tmp}/%04d.png',
                    '-c:v', 'libx264', '-pix_fmt', 'yuv420p', '-vf', 'scale=854:480', sys.argv[2]], check=True)
