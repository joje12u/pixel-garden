# Train the Pixel Garden painter.
# usage: python train_pix.py TAG HIDDEN TOTAL_STEPS     e.g. python train_pix.py pix 256 6000
# Resumable: re-run the same command to continue from TAG.ckpt. LIMIT=seconds stops a run early (default 1100).
import sys, os, time, math, numpy as np, torch, torch.nn as nn
TAG, H, TOTAL = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
torch.set_num_threads(2)
NC, NK = 64, 5; V = NC + NK
TOK = np.load('pix_tok.npy'); CAT = np.load('pix_cat.npy')
rng = np.random.default_rng(int(time.time()))
ids = [np.where(CAT == c)[0] for c in range(NK)]
hold = [a[:300] for a in ids]; trn = [a[300:] for a in ids]
PW = np.array([.35, .15, .25, .10, .15])
class Net(nn.Module):
    def __init__(s):
        super().__init__()
        s.E = nn.Embedding(V, 3 * H); s.A = nn.Embedding(V, 3 * H)
        s.Pc = nn.Embedding(16, 3 * H); s.Pr = nn.Embedding(16, 3 * H)
        for e in (s.A, s.Pc, s.Pr): nn.init.normal_(e.weight, 0, 0.02)
        s.wh = nn.Linear(H, 3 * H); s.out = nn.Linear(H, NC)
    def forward(s, img, c):
        B = img.shape[0]
        prev = torch.cat([c[:, None] + NC, img[:, :-1]], 1)
        above = torch.cat([(c[:, None] + NC).expand(B, 16), img[:, :-16]], 1)
        pos = torch.arange(256)
        inp = s.E(prev) + s.A(above) + (s.Pc(pos % 16) + s.Pr(pos // 16))[None]
        h = torch.zeros(B, H); outs = []
        for t in range(256):
            gh = s.wh(h); xr, xz, xn = inp[:, t].chunk(3, -1); hr, hz, hn = gh.chunk(3, -1)
            r = torch.sigmoid(xr + hr); z = torch.sigmoid(xz + hz); n = torch.tanh(xn + r * hn)
            h = (1 - z) * n + z * h; outs.append(h)
        return s.out(torch.stack(outs, 1))
def batch(B, src):
    c = rng.choice(NK, B, p=PW); x = np.stack([TOK[rng.choice(src[k])] for k in c]).reshape(B, 16, 16)
    flip = rng.random(B) < .5; x[flip] = x[flip, :, ::-1]
    return torch.from_numpy(x.reshape(B, 256).astype(np.int64)), torch.from_numpy(c)
m = Net(); opt = torch.optim.Adam(m.parameters(), lr=2e-3); step = 0; ck = TAG + '.ckpt'
if os.path.exists(ck):
    st = torch.load(ck); m.load_state_dict(st['m']); opt.load_state_dict(st['o']); step = st['step']; print('resume', step)
lf = nn.CrossEntropyLoss(); PEAK = 2e-3; t0 = time.time(); LIMIT = float(os.environ.get('LIMIT', '1100'))
def lr(s): return PEAK * min(1, s / 200) * (0.03 + 0.97 * 0.5 * (1 + math.cos(math.pi * min(1, s / TOTAL))))
def save(): torch.save({'m': m.state_dict(), 'o': opt.state_dict(), 'step': step, 'H': H}, ck + '.tmp'); os.replace(ck + '.tmp', ck)
while step < TOTAL and time.time() - t0 < LIMIT:
    for g in opt.param_groups: g['lr'] = lr(step)
    x, c = batch(48, trn); lo = m(x, c); loss = lf(lo.reshape(-1, NC), x.reshape(-1))
    opt.zero_grad(); loss.backward(); nn.utils.clip_grad_norm_(m.parameters(), 1.0); opt.step(); step += 1
    if step % 200 == 0:
        with torch.no_grad(): x, c = batch(96, hold); vl = lf(m(x, c).reshape(-1, NC), x.reshape(-1)).item()
        print(step, round(loss.item(), 3), 'val', round(vl, 3), round(time.time() - t0), 's', flush=True); save()
save(); print('stopped at', step, 'of', TOTAL, flush=True)
