import numpy as np
rng = np.random.default_rng(0)
pal = np.load('data/atlas/palette.npy').astype(np.float32); tok = np.load('data/atlas/tokens.npy', mmap_mode='r'); cat = np.load('cat.npy')
plant = np.where(cat < 4)[0]; other = rng.choice(np.where(cat == 4)[0], 80000, replace=False)
idx = np.concatenate([plant, other]); T = np.asarray(tok[np.sort(idx)]); C = cat[np.sort(idx)]
# k-means palette (63 colours) weighted by usage
cnt = np.bincount(T.ravel(), minlength=len(pal)).astype(np.float64); cnt[0] = 0
used = np.where(cnt > 0)[0]; X = pal[used]; w = cnt[used]
K = 63; cen = X[rng.choice(len(X), K, replace=False, p=w / w.sum())]
for it in range(40):
    d = ((X[:, None] - cen[None]) ** 2).sum(-1); a = d.argmin(1)
    for k in range(K):
        m = a == k
        if m.any(): cen[k] = (X[m] * w[m, None]).sum(0) / w[m].sum()
# luminance-sort the palette for readability
cen = cen[np.argsort(cen @ np.array([.3, .59, .11]))]
d = ((pal[:, None] - cen[None]) ** 2).sum(-1); remap = d.argmin(1) + 1; remap[0] = 0
T2 = remap[T].astype(np.uint8)
np.save('pix_tok.npy', T2); np.save('pix_cat.npy', C); np.save('pix_pal.npy', np.round(cen).astype(np.uint8))
print(T2.shape, np.bincount(C))
# preview grid
from PIL import Image
P = np.vstack([[255, 0, 255], np.round(cen)]).astype(np.uint8)
grid = np.zeros((5 * 17, 12 * 17, 3), np.uint8) + 40
for c in range(5):
    ii = rng.choice(np.where(C == c)[0], 12, replace=False)
    for j, i in enumerate(ii):
        im = P[T2[i].reshape(16, 16)]; im[T2[i].reshape(16, 16) == 0] = 40
        grid[c * 17:c * 17 + 16, j * 17:j * 17 + 16] = im
Image.fromarray(grid).resize((grid.shape[1] * 4, grid.shape[0] * 4), Image.NEAREST).save('preview_data.png')
