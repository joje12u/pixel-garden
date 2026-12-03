import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Pixel-art painter: GRU that paints a 16x16 sprite one pixel at a time. Integer-only (CLDC 1.1). */
public class PixAI {
    public int V, NC, H;
    private short[] E, A, Pc, Pr;      // Q12 input tables, 3H wide
    private byte[] wh, wo;
    private int[] mh, bh, mo, bo;
    private int[] h, nh, g, lo, w, x;
    public int[] pal = new int[64];    // 0xRRGGBB, index 0 = transparent
    public int[] img = new int[256];
    public int t;                      // next pixel to paint
    public int cls, temp = 80;
    private int seed;
    private static int[] TANH, EXP;
    private int[] savedH; private int savedT = -1, saveAt = 96;

    public PixAI(InputStream in) throws IOException {
        DataInputStream d = new DataInputStream(in);
        byte[] mg = new byte[4]; d.readFully(mg);
        V = d.readUnsignedShort(); NC = d.readUnsignedShort(); H = d.readUnsignedShort();
        int G = 3 * H;
        E = rs(d, V * G); A = rs(d, V * G); Pc = rs(d, 16 * G); Pr = rs(d, 16 * G);
        wh = new byte[G * H]; d.readFully(wh); mh = ri(d, G); bh = ri(d, G);
        wo = new byte[NC * H]; d.readFully(wo); mo = ri(d, NC); bo = ri(d, NC);
        for (int i = 1; i < 64; i++) pal[i] = (d.readUnsignedByte() << 16) | (d.readUnsignedByte() << 8) | d.readUnsignedByte();
        h = new int[H]; nh = new int[H]; g = new int[G]; lo = new int[NC]; w = new int[NC]; x = new int[G];
        savedH = new int[H];
        if (TANH == null) tables();
        seed = (int) (System.currentTimeMillis() & 0x7fffffff);
    }
    private static short[] rs(DataInputStream d, int n) throws IOException { short[] a = new short[n]; for (int i = 0; i < n; i++) a[i] = d.readShort(); return a; }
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

    /** start a new picture of class c (0 flower,1 tree,2 plant,3 mushroom,4 anything) */
    public void begin(int c) { cls = c; t = 0; savedT = -1; for (int i = 0; i < H; i++) h[i] = 0; for (int i = 0; i < 256; i++) img[i] = 0; }

    /** redraw everything from row `row` down, keeping the rows above (needs a finished picture painted by begin) */
    public boolean rewindTo(int row) {
        if (savedT != row * 16) return false;
        System.arraycopy(savedH, 0, h, 0, H); t = savedT;
        for (int i = t; i < 256; i++) img[i] = 0;
        return true;
    }
    public void setKeepRow(int row) { saveAt = row * 16; }

    public boolean done() { return t >= 256; }

    /** paint one pixel; returns its index */
    public int paint() {
        if (t == saveAt) { System.arraycopy(h, 0, savedH, 0, H); savedT = t; }
        int G = 3 * H, HH = H;
        int prev = t == 0 ? cls + NC : img[t - 1], ab = t < 16 ? cls + NC : img[t - 16];
        int pe = prev * G, pa = ab * G, pc = (t & 15) * G, pr = (t >> 4) * G;
        for (int i = 0; i < G; i++) x[i] = E[pe + i] + A[pa + i] + Pc[pc + i] + Pr[pr + i];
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
        int m = Integer.MIN_VALUE;
        for (int v = 0, o = 0; v < NC; v++, o += HH) {
            int acc = 0; for (int j = 0; j < HH; j++) acc += wo[o + j] * h[j];
            lo[v] = (int) (((long) acc * mo[v]) >> 16) + bo[v]; if (lo[v] > m) m = lo[v];
        }
        int tot = 0;
        for (int i = 0; i < NC; i++) { int d = ((m - lo[i]) * 100 / temp) >> 4; int e = d < 4096 ? EXP[d] : 0; w[i] = e; tot += e; }
        int r = rnd(tot), acc = 0, c = NC - 1;
        for (int i = 0; i < NC; i++) { acc += w[i]; if (r < acc) { c = i; break; } }
        img[t] = c;
        return t++;
    }
}
