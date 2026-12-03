import java.io.*;
public class PixTest {
    public static void main(String[] a) throws Exception {
        PixAI p = new PixAI(new FileInputStream(a[0]));
        int n = Integer.parseInt(a[1]); int temp = a.length > 2 ? Integer.parseInt(a[2]) : 80;
        p.temp = temp;
        for (int k = 0; k < n; k++) {
            p.setSeed(1000 + k); p.begin(k % 5);
            while (!p.done()) p.paint();
            StringBuffer sb = new StringBuffer(); sb.append(k % 5).append(':');
            for (int i = 0; i < 256; i++) { if (i > 0) sb.append(','); sb.append(p.img[i]); }
            System.out.println(sb);
        }
    }
}
