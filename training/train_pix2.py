# Pixel Garden v2 painter: GRU that sees left, up-left, up and up-right neighbours.
# usage: python train_pix2.py TAG HIDDEN TOTAL_STEPS  (resumable; LIMIT env = seconds per run)
import sys, os, time, math, numpy as np, torch, torch.nn as nn
TAG, H, TOTAL = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
torch.set_num_threads(2)
NC, NK = 64, 5; V = NC + NK; D = 192; B = int(os.environ.get('BATCH', '64'))
TOK = np.load('pix_tok.npy'); CAT = np.load('pix_cat.npy')
rng = np.random.default_rng(int(time.time()))
ids = [np.where(CAT == c)[0] for c in range(NK)]
hold = [a[:300] for a in ids]; trn = [a[300:] for a in ids]
PW = np.array([.32, .17, .25, .11, .15])
def ctx(img, c):
    """neighbour tokens for every position; outside the canvas = class token"""
    Bn = img.shape[0]; k = (c + NC)
    P = k[:, None, None].expand(Bn, 17, 18).clone()                 # P[r+1][c+1] = img[r][c]
    P[:, 1:, 1:17] = img.view(Bn, 16, 16)
    up = P[:, :16, 1:17]; ul = P[:, :16, 0:16]; ur = P[:, :16, 2:18]; left = P[:, 1:, 0:16]
    return [t.reshape(Bn, 256) for t in (left, up, ul, ur)]
class Net(nn.Module):
    def __init__(s):
        super().__init__()
        s.emb = nn.ModuleList([nn.Embedding(V, D) for _ in range(4)])
        s.Pc = nn.Embedding(16, D); s.Pr = nn.Embedding(16, D)
        for e in list(s.emb) + [s.Pc, s.Pr]: nn.init.normal_(e.weight, 0, 0.1)
        s.gru = nn.GRU(D, H, batch_first=True); s.out = nn.Linear(H, NC)
    def forward(s, img, c):
        pos = torch.arange(256)
        x = sum(e(t) for e, t in zip(s.emb, ctx(img, c))) + (s.Pc(pos % 16) + s.Pr(pos // 16))[None]
        return s.out(s.gru(x)[0])
def batch(Bn, src):
    c = rng.choice(NK, Bn, p=PW); x = np.stack([TOK[rng.choice(src[k])] for k in c]).reshape(Bn, 16, 16)
    flip = rng.random(Bn) < .5; x[flip] = x[flip, :, ::-1]
    return torch.from_numpy(x.reshape(Bn, 256).astype(np.int64)), torch.from_numpy(c)
if __name__ == '__main__':
    m = Net(); opt = torch.optim.AdamW(m.parameters(), lr=3e-3, weight_decay=0.01); step = 0; ck = TAG + '.ckpt'
    if os.path.exists(ck):
        st = torch.load(ck); m.load_state_dict(st['m']); opt.load_state_dict(st['o']); step = st['step']; print('resume', step, flush=True)
    lf = nn.CrossEntropyLoss(); PEAK = 3e-3; t0 = time.time(); LIMIT = float(os.environ.get('LIMIT', '1100'))
    def lr(s): return PEAK * min(1, s / 300) * (0.02 + 0.98 * 0.5 * (1 + math.cos(math.pi * min(1, s / TOTAL))))
    def save(): torch.save({'m': m.state_dict(), 'o': opt.state_dict(), 'step': step, 'H': H, 'D': D}, ck + '.tmp'); os.replace(ck + '.tmp', ck)
    while step < TOTAL and time.time() - t0 < LIMIT:
        for g in opt.param_groups: g['lr'] = lr(step)
        x, c = batch(B, trn); lo = m(x, c); loss = lf(lo.reshape(-1, NC), x.reshape(-1))
        opt.zero_grad(); loss.backward(); nn.utils.clip_grad_norm_(m.parameters(), 1.0); opt.step(); step += 1
        if step % 250 == 0:
            m.eval()
            with torch.no_grad():
                xs, cs = batch(200, hold); vl = lf(m(xs, cs).reshape(-1, NC), xs.reshape(-1)).item()
            m.train()
            print(step, round(loss.item(), 3), 'val', round(vl, 3), round(time.time() - t0), 's', flush=True); save()
    save(); print('stopped at', step, 'of', TOTAL, flush=True)
