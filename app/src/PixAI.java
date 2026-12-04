import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Pixel Garden v2 painter: a GRU paints a 16x16 sprite one pixel at a time, looking at the
 * pixels to the left, up-left, up and up-right. Integer-only (CLDC 1.1), int8 weights.
 */
public class PixAI {
    public int V, NC, H;
    private byte[][] T = new byte[6][];   // left, up, up-left, up-right, column, row tables (3H wide)
    private int[][] TS = new int[6][];    // their per-row scales: value = (q * s) >> 8
    private byte[] wh, wo;
    private int[] mh, bh, mo, bo;
    private int[] h, nh, g, lo, w, x;
    public int[] pal = new int[64];       // 0xRRGGBB, index 0 = transparent
    public int[] img = new int[256];
    public int t;                         // next pixel to paint
    public int cls, temp = 80;
    public int surp, occ;                 // surprise count and filled pixels of the current picture
    private int seed;
    private static int[] TANH, EXP;
    static final int CUT = 870;           // ignore colours less than 1/30 as likely as the best one
    private int[] savedH; private int savedT = -1, saveAt = 112;
    private int[] bestImg = new int[256], bestH; private int bestScore = Integer.MAX_VALUE, bestSavedT = -1;

    public PixAI(InputStream in) throws IOException {
        DataInputStream d = new DataInputStream(in);
        byte[] mg = new byte[4]; d.readFully(mg);
        V = d.readUnsignedShort(); NC = d.readUnsignedShort(); H = d.readUnsignedShort();
        int G = 3 * H;
        for (int k = 0; k < 6; k++) { int rows = k < 4 ? V : 16; T[k] = new byte[rows * G]; d.readFully(T[k]); TS[k] = ri(d, rows); }
        wh = new byte[G * H]; d.readFully(wh); mh = ri(d, G); bh = ri(d, G);
        wo = new byte[NC * H]; d.readFully(wo); mo = ri(d, NC); bo = ri(d, NC);
        for (int i = 1; i < 64; i++) pal[i] = (d.readUnsignedByte() << 16) | (d.readUnsignedByte() << 8) | d.readUnsignedByte();
        h = new int[H]; nh = new int[H]; g = new int[G]; lo = new int[NC]; w = new int[NC]; x = new int[G];
        savedH = new int[H]; bestH = new int[H];
        if (TANH == null) tables();
        seed = (int) (System.currentTimeMillis() & 0x7fffffff);
    }
    private static int[] ri(DataInputStream d, int n) throws IOException { int[] a = new int[n]; for (int i = 0; i < n; i++) a[i] = d.readInt(); return a; }
    private static void tables() {
        EXP = new int[4096]; long e = 1L << 30, f = 1069555701L;
        for (int i = 0; i < 4096; i++) { EXP[i] = (int) ((e + (1 << 13)) >> 14); e = (e * f) >> 30; }
        TANH = new int[1025];
        for (int i = 0; i <= 1024; i++) {
            int k = i - 512, a = k < 0 ? -k : k, idx = a * 8; long ex = idx < 4096 ? EXP[idx] : 0;
            long tt = ((65536L - ex) * 4096 * 2 + (65536L + ex)) / ((65536L + ex) * 2);
            TANH[i] = (int) (k < 0 ? -tt : tt);
        }
    }
    private static int tanh(int v) { if (v > 32768) v = 32768; else if (v < -32768) v = -32768; return TANH[(v >> 6) + 512]; }
    private static int sig(int v) { return (tanh(v >> 1) + 4096) >> 1; }
    public void setSeed(int s) { seed = s & 0x7fffffff; }
    private int rnd(int n) { seed = (seed * 1103515245 + 12345) & 0x7fffffff; return (seed >> 8) % n; }

    /** start a new picture of class c (0 flower, 1 tree, 2 plant, 3 mushroom, 4 anything) */
    public void begin(int c) { cls = c; t = 0; savedT = -1; surp = 0; occ = 0; for (int i = 0; i < H; i++) h[i] = 0; for (int i = 0; i < 256; i++) img[i] = 0; }

    /** forget earlier candidates before a best-of-N round */
    public void resetBest() { bestScore = Integer.MAX_VALUE; }
    /** lower is better: few surprising pixels, but not a plain few-colour blob */
    public int score() {
        boolean[] seen = new boolean[NC]; int nc = 0;
        for (int i = 0; i < 256; i++) { int v = img[i]; if (v != 0 && !seen[v]) { seen[v] = true; nc++; } }
        return surp * 3 + (nc < 7 ? 25 * (7 - nc) : 0) + (occ < 40 ? 2000 : 0);
    }
    /** after a finished candidate: remember it if it is the most coherent so far */
    public void keepIfBest() {
        int s = score();
        if (s < bestScore) { bestScore = s; System.arraycopy(img, 0, bestImg, 0, 256); System.arraycopy(savedH, 0, bestH, 0, H); bestSavedT = savedT; }
    }
    /** show the best candidate (remix then continues from it) */
    public void useBest() {
        System.arraycopy(bestImg, 0, img, 0, 256); System.arraycopy(bestH, 0, savedH, 0, H); savedT = bestSavedT; t = 256;
    }

    /** redraw everything from row `row` down, keeping the rows above */
    public boolean rewindTo(int row) {
        if (savedT != row * 16) return false;
        System.arraycopy(savedH, 0, h, 0, H); t = savedT;
        for (int i = t; i < 256; i++) img[i] = 0;
        surp = 0; occ = 0; for (int i = 0; i < t; i++) if (img[i] != 0) occ++;
        return true;
    }
    public void setKeepRow(int row) { saveAt = row * 16; }
    public boolean done() { return t >= 256; }

    private void add(int k, int r, int G) {
        byte[] q = T[k]; int s = TS[k][r], o = r * G;
        for (int i = 0; i < G; i++) x[i] += (q[o + i] * s) >> 8;
    }

    /** paint one pixel; returns its index */
    public int paint() {
        if (t == saveAt) { System.arraycopy(h, 0, savedH, 0, H); savedT = t; }
        int G = 3 * H, HH = H, r0 = t >> 4, c0 = t & 15, K = cls + NC;
        for (int i = 0; i < G; i++) x[i] = 0;
        add(0, c0 == 0 ? K : img[t - 1], G);
        add(1, r0 == 0 ? K : img[t - 16], G);
        add(2, (r0 == 0 || c0 == 0) ? K : img[t - 17], G);
        add(3, (r0 == 0 || c0 == 15) ? K : img[t - 15], G);
        add(4, c0, G); add(5, r0, G);
        int[] hh = h;
        for (int r = 0, o = 0; r < G; r++, o += HH) {
            int acc = 0; for (int j = 0; j < HH; j++) acc += wh[o + j] * hh[j];
            g[r] = (int) (((long) acc * mh[r]) >> 16) + bh[r];
        }
        for (int j = 0; j < HH; j++) {
            int r = sig(x[j] + g[j]), z = sig(x[HH + j] + g[HH + j]);
            int n = tanh(x[2 * HH + j] + ((r * g[2 * HH + j]) >> 12));
            nh[j] = n + ((z * (hh[j] - n)) >> 12);
        }
        int[] tm = h; h = nh; nh = tm;
        int m = Integer.MIN_VALUE, cut;
        for (int v = 0, o = 0; v < NC; v++, o += HH) {
            int acc = 0; for (int j = 0; j < HH; j++) acc += wo[o + j] * h[j];
            lo[v] = (int) (((long) acc * mo[v]) >> 16) + bo[v]; if (lo[v] > m) m = lo[v];
        }
        cut = lo[0] == m ? 4096 : CUT; int tot = 0, tot1 = 0;
        for (int i = 0; i < NC; i++) {
            int d = ((m - lo[i]) * 100 / temp) >> 4; int e = d < cut ? EXP[d] : 0; w[i] = e; tot += e;
            int d1 = (m - lo[i]) >> 4; tot1 += d1 < 4096 ? EXP[d1] : 0;
        }
        int r = rnd(tot), acc = 0, c = NC - 1;
        for (int i = 0; i < NC; i++) { acc += w[i]; if (r < acc) { c = i; break; } }
        int dc = (m - lo[c]) >> 4, ec = dc < 4096 ? EXP[dc] : 0;
        if (ec * 12 < tot1) surp++;
        if (c != 0) occ++;
        img[t] = c;
        return t++;
    }
}
