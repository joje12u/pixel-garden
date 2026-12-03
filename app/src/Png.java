import java.io.ByteArrayOutputStream;

/** Minimal PNG encoder (RGB, uncompressed deflate). */
public class Png {
    private static int[] CRC;
    private static int crc(byte[] b, int off, int len, int c) {
        if (CRC == null) {
            CRC = new int[256];
            for (int n = 0; n < 256; n++) { int k = n; for (int i = 0; i < 8; i++) k = (k & 1) != 0 ? 0xEDB88320 ^ (k >>> 1) : k >>> 1; CRC[n] = k; }
        }
        for (int i = 0; i < len; i++) c = CRC[(c ^ b[off + i]) & 0xff] ^ (c >>> 8);
        return c;
    }
    private static void i32(ByteArrayOutputStream o, int v) { o.write(v >>> 24); o.write(v >>> 16); o.write(v >>> 8); o.write(v); }
    private static void chunk(ByteArrayOutputStream o, String type, byte[] data) {
        i32(o, data.length);
        byte[] t = type.getBytes(); o.write(t, 0, 4); o.write(data, 0, data.length);
        int c = crc(t, 0, 4, 0xffffffff); c = crc(data, 0, data.length, c); i32(o, ~c);
    }
    public static byte[] encode(int[] rgb, int w, int h) {
        int row = w * 3 + 1; byte[] raw = new byte[row * h];
        for (int y = 0, p = 0; y < h; y++) {
            raw[p++] = 0;
            for (int x = 0; x < w; x++) { int c = rgb[y * w + x]; raw[p++] = (byte) (c >> 16); raw[p++] = (byte) (c >> 8); raw[p++] = (byte) c; }
        }
        ByteArrayOutputStream z = new ByteArrayOutputStream();
        z.write(0x78); z.write(0x01);
        int pos = 0;
        while (pos < raw.length) {
            int n = raw.length - pos; if (n > 65535) n = 65535;
            z.write(pos + n >= raw.length ? 1 : 0); z.write(n & 0xff); z.write(n >> 8); z.write(~n & 0xff); z.write((~n >> 8) & 0xff);
            z.write(raw, pos, n); pos += n;
        }
        int a = 1, b = 0;
        for (int i = 0; i < raw.length; i++) { a = (a + (raw[i] & 0xff)) % 65521; b = (b + a) % 65521; }
        i32(z, (b << 16) | a);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] sig = {(byte) 137, 80, 78, 71, 13, 10, 26, 10}; o.write(sig, 0, 8);
        ByteArrayOutputStream hd = new ByteArrayOutputStream();
        i32(hd, w); i32(hd, h); hd.write(8); hd.write(2); hd.write(0); hd.write(0); hd.write(0);
        chunk(o, "IHDR", hd.toByteArray()); chunk(o, "IDAT", z.toByteArray()); chunk(o, "IEND", new byte[0]);
        return o.toByteArray();
    }
}
