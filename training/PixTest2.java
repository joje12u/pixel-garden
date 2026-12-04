import java.io.FileInputStream;
/** desktop check: java PixTest2 pix.bin CLS SEED TEMP TRIES  -> prints the chosen sprite like export_pix2.py */
public class PixTest2 {
    public static void main(String[] a) throws Exception {
        PixAI ai = new PixAI(new FileInputStream(a[0]));
        int cls = Integer.parseInt(a[1]), seed = Integer.parseInt(a[2]); ai.temp = Integer.parseInt(a[3]); int tries = Integer.parseInt(a[4]);
        ai.setSeed(seed); ai.resetBest();
        long t0 = System.currentTimeMillis();
        for (int k = 0; k < tries; k++) { ai.begin(cls); while (!ai.done()) ai.paint(); ai.keepIfBest(); }
        ai.useBest();
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < 256; i++) { if (i > 0) sb.append(','); sb.append(ai.img[i]); }
        System.out.println(sb); System.err.println((System.currentTimeMillis() - t0) + " ms");
    }
}
