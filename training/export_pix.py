# quantize pix GRU -> pix.bin ; includes bit-exact python reference of PixAI.java
import sys, struct, numpy as np, torch
TAG = sys.argv[1] if len(sys.argv) > 1 else 'pix'; OUT = sys.argv[2] if len(sys.argv) > 2 else 'pix.bin'
st = torch.load(TAG + '.ckpt'); sd = st['m']; H = st['H']; NC, NK = 64, 5; V = NC + NK; Q = 4096
def q16(W): return np.clip(np.round(W.numpy() * Q), -32767, 32767).astype(np.int32)
E, A, Pc, Pr = q16(sd['E.weight']), q16(sd['A.weight']), q16(sd['Pc.weight']), q16(sd['Pr.weight'])
def qrows(W):
    W = W.numpy(); s = np.abs(W).max(1) / 127.0 + 1e-12
    return np.clip(np.round(W / s[:, None]), -127, 127).astype(np.int8), np.round(s * 65536).astype(np.int64)
qh, mh = qrows(sd['wh.weight']); qo, mo = qrows(sd['out.weight'])
bh = np.round(sd['wh.bias'].numpy() * Q).astype(np.int64); bo = np.round(sd['out.bias'].numpy() * Q).astype(np.int64)
pal = np.load('pix_pal.npy')
with open(OUT, 'wb') as f:
    f.write(struct.pack('>4sHHH', b'PIX1', V, NC, H))
    for T in (E, A, Pc, Pr): f.write(T.astype('>i2').tobytes())
    f.write(qh.tobytes()); f.write(mh.astype('>i4').tobytes()); f.write(bh.astype('>i4').tobytes())
    f.write(qo.tobytes()); f.write(mo.astype('>i4').tobytes()); f.write(bo.astype('>i4').tobytes())
    f.write(pal.astype(np.uint8).tobytes())   # 63 x RGB (index 1..63)
# ---- reference (same integer math as Java) ----
EXP = []; e = 1 << 30
for i in range(4096): EXP.append((e + (1 << 13)) >> 14); e = (e * 1069555701) >> 30
TANH = []
for i in range(1025):
    k = i - 512; a = abs(k); idx = a * 8; ex = EXP[idx] if idx < 4096 else 0
    t = ((65536 - ex) * 4096 * 2 + (65536 + ex)) // ((65536 + ex) * 2); TANH.append(-t if k < 0 else t)
TANH = np.array(TANH, np.int64)
def tanh(x): x = np.clip(x, -32768, 32768); return TANH[(x >> 6) + 512]
def sig(x): return (tanh(x >> 1) + 4096) >> 1
class Rng:
    def __init__(s, x): s.x = x & 0x7fffffff
    def nxt(s, n): s.x = (s.x * 1103515245 + 12345) & 0x7fffffff; return (s.x >> 8) % n
def gen(cls, seed, temp=80):
    rng = Rng(seed); h = np.zeros(H, np.int64); img = []
    qh64, qo64 = qh.astype(np.int64), qo.astype(np.int64)
    for t in range(256):
        prev = cls + NC if t == 0 else img[t - 1]; ab = cls + NC if t < 16 else img[t - 16]
        x = E[prev] + A[ab] + Pc[t % 16] + Pr[t // 16]
        g = ((qh64 @ h) * mh >> 16) + bh
        r = sig(x[:H] + g[:H]); z = sig(x[H:2*H] + g[H:2*H]); n = tanh(x[2*H:] + ((r * g[2*H:]) >> 12))
        h = n + ((z * (h - n)) >> 12)
        lo = ((qo64 @ h) * mo >> 16) + bo
        m = lo.max(); tot = 0; w = []
        for l in lo:
            d = (int(m - l) * 100 // temp) >> 4; ee = EXP[d] if d < 4096 else 0; w.append(ee); tot += ee
        tt = rng.nxt(tot); acc = 0; c = NC - 1
        for i, ee in enumerate(w):
            acc += ee
            if tt < acc: c = i; break
        img.append(c)
    return img
if __name__ == '__main__' and len(sys.argv) > 3:
    print(','.join(map(str, gen(int(sys.argv[3]), int(sys.argv[4])))))
