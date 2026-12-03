import sys, numpy as np
from PIL import Image
pal = np.vstack([[0,0,0], np.load('pix_pal.npy')]).astype(np.uint8)
rows = [l.strip().split(':') for l in open(sys.argv[1]) if ':' in l]
by = {}
for c, s in rows: by.setdefault(int(c), []).append(np.array(list(map(int, s.split(',')))))
n = max(len(v) for v in by.values()); grid = np.zeros((len(by) * 17, n * 17, 3), np.uint8) + 40
for c in sorted(by):
    for j, t in enumerate(by[c]):
        im = pal[t.reshape(16, 16)]; im[t.reshape(16, 16) == 0] = 40; grid[c*17:c*17+16, j*17:j*17+16] = im
Image.fromarray(grid).resize((grid.shape[1]*4, grid.shape[0]*4), Image.NEAREST).save(sys.argv[2])
