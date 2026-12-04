# Quantize the v2 painter -> pix.bin (format PIX2), plus a bit-exact Python reference of PixAI.java.
# usage: python export_pix2.py TAG OUT.bin            export
#        python export_pix2.py TAG OUT.bin CLS SEED [TEMP] [CAREFUL]   also print one reference sprite
import sys, struct, numpy as np, torch
TAG = sys.argv[1] if len(sys.argv) > 1 else 'pix2'; OUT = sys.argv[2] if len(sys.argv) > 2 else 'pix.bin'
st = torch.load(TAG + '.ckpt'); sd = st['m']; H = st['H']; G = 3 * H; NC, NK = 64, 5; V = NC + NK
Wih = sd['gru.weight_ih_l0'].double(); bih = sd['gru.bias_ih_l0'].double()
fold = lambda Em: (Em.double() @ Wih.T).numpy() * 4096.0           # Q12 gate pre-activations
TABS = [fold(sd['emb.%d.weight' % i]) for i in range(4)]
Pc = fold(sd['Pc.weight']) + bih.numpy() * 4096.0; Pr = fold(sd['Pr.weight'])
def q8rows(T):                                                     # int8 rows, value = (q * s) >> 8
    s = np.maximum(np.ceil(np.abs(T).max(1) / 127.0 * 256), 1).astype(np.int64)
    q = np.clip(np.round(T * 256 / s[:, None]), -127, 127).astype(np.int8); return q, s
QT = [q8rows(T) for T in TABS + [Pc, Pr]]
def qrows(W):
    W = W.numpy(); s = np.abs(W).max(1) / 127.0 + 1e-12
    return np.clip(np.round(W / s[:, None]), -127, 127).astype(np.int8), np.round(s * 65536).astype(np.int64)
qh, mh = qrows(sd['gru.weight_hh_l0']); qo, mo = qrows(sd['out.weight'])
bh = np.round(sd['gru.bias_hh_l0'].numpy() * 4096).astype(np.int64); bo = np.round(sd['out.bias'].numpy() * 4096).astype(np.int64)
pal = np.load('pix_pal.npy')
with open(OUT, 'wb') as f:
    f.write(struct.pack('>4sHHH', b'PIX2', V, NC, H))
    for q, s in QT: f.write(q.tobytes()); f.write(s.astype('>i4').tobytes())
    f.write(qh.tobytes()); f.write(mh.astype('>i4').tobytes()); f.write(bh.astype('>i4').tobytes())
    f.write(qo.tobytes()); f.write(mo.astype('>i4').tobytes()); f.write(bo.astype('>i4').tobytes())
    f.write(pal.astype(np.uint8).tobytes())
# ---- reference: same integer math as PixAI.java ----
EXP = []; e = 1 << 30
for i in range(4096): EXP.append((e + (1 << 13)) >> 14); e = (e * 1069555701) >> 30
TANH = []
for i in range(1025):
    k = i - 512; a = abs(k); idx = a * 8; ex = EXP[idx] if idx < 4096 else 0
    t = ((65536 - ex) * 4096 * 2 + (65536 + ex)) // ((65536 + ex) * 2); TANH.append(-t if k < 0 else t)
TANH = np.array(TANH, np.int64)
def tanh(x): x = np.clip(x, -32768, 32768); return TANH[(x >> 6) + 512]
def sig(x): return (tanh(x >> 1) + 4096) >> 1
CUT = 870                        # min-p: drop colours < 1/30 as likely as the best one
class Rng:
    def __init__(s, x): s.x = x & 0x7fffffff
    def nxt(s, n): s.x = (s.x * 1103515245 + 12345) & 0x7fffffff; return (s.x >> 8) % n
QT64 = [(q.astype(np.int64), s) for q, s in QT]; qh64, qo64 = qh.astype(np.int64), qo.astype(np.int64)
def row(k, r): q, s = QT64[k]; return (q[r] * s[r]) >> 8
def gen(cls, rng, temp=80):
    h = np.zeros(H, np.int64); img = [0] * 256; K = cls + NC; surp = 0; occ = 0
    for t in range(256):
        r, c = t >> 4, t & 15
        nb = [K if c == 0 else img[t - 1], K if r == 0 else img[t - 16],
              K if (r == 0 or c == 0) else img[t - 17], K if (r == 0 or c == 15) else img[t - 15]]
        x = row(0, nb[0]) + row(1, nb[1]) + row(2, nb[2]) + row(3, nb[3]) + row(4, c) + row(5, r)
        g = ((qh64 @ h) * mh >> 16) + bh
        rr = sig(x[:H] + g[:H]); z = sig(x[H:2*H] + g[H:2*H]); n = tanh(x[2*H:] + ((rr * g[2*H:]) >> 12))
        h = n + ((z * (h - n)) >> 12)
        lo = ((qo64 @ h) * mo >> 16) + bo
        m = int(lo.max()); cut = 4096 if int(lo[0]) == m else CUT; tot = 0; tot1 = 0; w = []; w1 = []
        for l in lo:
            d = (int(m - l) * 100 // temp) >> 4; ee = EXP[d] if d < cut else 0; w.append(ee); tot += ee
            d1 = int(m - l) >> 4; e1 = EXP[d1] if d1 < 4096 else 0; w1.append(e1); tot1 += e1
        tt = rng.nxt(tot); acc = 0; ch = NC - 1
        for i, ee in enumerate(w):
            acc += ee
            if tt < acc: ch = i; break
        img[t] = ch
        if w1[ch] * 12 < tot1: surp += 1
        if ch: occ += 1
    return img, surp, occ
def score(surp, occ, img): nc = len(set(img) - {0}); return surp * 3 + (25 * (7 - nc) if nc < 7 else 0) + (2000 if occ < 40 else 0)
def best(cls, seed, temp=80, tries=3):
    rng = Rng(seed); bestimg = None; bs = 1 << 30
    for k in range(tries):
        img, s, o = gen(cls, rng, temp); sc = score(s, o, img)
        if sc < bs: bs = sc; bestimg = img
    return bestimg
if __name__ == '__main__' and len(sys.argv) > 4:
    cls, seed = int(sys.argv[3]), int(sys.argv[4]); temp = int(sys.argv[5]) if len(sys.argv) > 5 else 80
    tries = int(sys.argv[6]) if len(sys.argv) > 6 else 1
    print(','.join(map(str, best(cls, seed, temp, tries))))
