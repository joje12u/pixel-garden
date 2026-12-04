import javax.microedition.lcdui.*;
import javax.microedition.io.Connector;
import javax.microedition.io.file.FileConnection;
import java.io.OutputStream;

public class PixCanvas extends Canvas implements Runnable {
    static final String[] CLS = {"Flower", "Tree", "Plant", "Mushroom", "Anything"};
    static final int BG = 0x23262e, BG2 = 0x2b2f38;
    private PixAI ai;
    private final PixMidlet mid;
    private volatile boolean alive = true, busy = false;
    private volatile int req = 0;            // 1 new, 2 remix, 3 garden
    private int cls = 0, keepRow = 7;
    private boolean garden = false, careful = true;
    private int[][] gImgs = new int[12][]; private int gCount = 0;
    private String status = "Loading brain...";
    private long lastMs = 0; private int imgNo = 0;

    public PixCanvas(PixMidlet m) { mid = m; setFullScreenMode(true); new Thread(this).start(); }
    public void stop() { alive = false; synchronized (this) { notifyAll(); } }

    public void run() {
        try { ai = new PixAI(getClass().getResourceAsStream("/pix.bin")); }
        catch (Throwable t) { status = "Load failed: " + t; repaint(); return; }
        ai.setKeepRow(keepRow);
        request(1);
        while (alive) {
            int r;
            synchronized (this) { while (alive && req == 0) { try { wait(); } catch (InterruptedException e) {} } r = req; req = 0; }
            if (!alive) break;
            busy = true;
            if (r == 3) { gardenLoop(); busy = false; continue; }
            long t0 = System.currentTimeMillis();
            boolean remix = r == 2 && ai.done() && ai.rewindTo(keepRow);
            int tries = careful ? 3 : 1;
            ai.resetBest();
            for (int k = 0; k < tries && alive && req == 0; k++) {
                if (k > 0 || !remix) { if (remix) ai.rewindTo(keepRow); else ai.begin(cls); }
                String what = remix ? "Remixing" : "Painting a " + CLS[cls].toLowerCase();
                status = what + (tries > 1 ? "  (try " + (k + 1) + "/3)" : "") + "...";
                while (alive && !ai.done() && req == 0) {
                    int p = ai.paint();
                    if ((p & 15) == 15) repaint();
                }
                if (ai.done()) ai.keepIfBest();
                if (remix && k + 1 < tries && ai.done()) ai.useBest();   // keep the saved state for the next rewind
            }
            if (ai.done() && tries > 1) ai.useBest();
            lastMs = System.currentTimeMillis() - t0;
            busy = false;
            if (ai.done()) { imgNo++; status = (lastMs / 100) / 10.0 + " s" + (careful ? " (careful)" : "") + "   5 new  9 remix  * save"; }
            repaint();
        }
    }

    private void gardenLoop() {
        garden = true; gCount = 0; status = "Garden: painting 12  (any key stops)"; repaint();
        for (int k = 0; k < 12 && alive && garden; k++) {
            int tries = careful ? 3 : 1; ai.resetBest();
            for (int j = 0; j < tries && alive && garden; j++) {
                ai.begin(cls);
                while (alive && garden && !ai.done()) { int p = ai.paint(); if ((p & 63) == 63) repaint(); }
                if (ai.done()) ai.keepIfBest();
            }
            if (garden && tries > 1) ai.useBest();
            if (!garden) break;
            int[] c = new int[256]; System.arraycopy(ai.img, 0, c, 0, 256); gImgs[k] = c; gCount = k + 1; repaint();
        }
        status = "Garden done. 0: again  5: single"; repaint();
    }

    private synchronized void request(int r) { req = r; notifyAll(); }

    protected void keyPressed(int k) {
        if (garden) { garden = false; if (!busy) repaint(); else status = "Stopping..."; return; }
        int ga = 0; try { ga = getGameAction(k); } catch (Exception e) {}
        if (k == KEY_NUM5 || (ga == FIRE && k != KEY_NUM5)) request(1);
        else if (k == KEY_NUM9) request(2);
        else if (k == KEY_NUM2 || ga == UP) { cls = (cls + 4) % 5; status = "Next: " + CLS[cls] + " (press 5)"; }
        else if (k == KEY_NUM8 || ga == DOWN) { cls = (cls + 1) % 5; status = "Next: " + CLS[cls] + " (press 5)"; }
        else if (k == KEY_NUM1) { if (ai != null && ai.temp > 40) ai.temp -= 10; status = "Calmer: " + (ai == null ? 0 : ai.temp) + "%"; }
        else if (k == KEY_NUM3) { if (ai != null && ai.temp < 120) ai.temp += 10; status = "Wilder: " + (ai == null ? 0 : ai.temp) + "%"; }
        else if (k == KEY_NUM4) { keepRow = keepRow > 2 ? keepRow - 1 : 2; if (ai != null) ai.setKeepRow(keepRow); status = "Remix keeps top " + keepRow + " rows (next picture)"; }
        else if (k == KEY_NUM6) { keepRow = keepRow < 13 ? keepRow + 1 : 13; if (ai != null) ai.setKeepRow(keepRow); status = "Remix keeps top " + keepRow + " rows (next picture)"; }
        else if (k == KEY_NUM7) { careful = !careful; status = careful ? "Careful: best of 3 (slower)" : "Quick: one try"; }
        else if (k == KEY_NUM0) { if (!busy) request(3); }
        else if (k == KEY_STAR) { if (!busy) save(); }
        repaint();
    }
    protected void keyRepeated(int k) { }

    private void save() {
        if (ai == null || !ai.done()) return;
        final int S = 8, W = 16 * S;
        final int[] rgb = new int[W * W];
        for (int y = 0; y < W; y++) for (int x = 0; x < W; x++) { int c = ai.img[(y / S) * 16 + x / S]; rgb[y * W + x] = c == 0 ? 0xffffff : ai.pal[c]; }
        status = "Saving..."; repaint();
        new Thread() { public void run() {
            String name = CLS[cls].toLowerCase() + "_" + (System.currentTimeMillis() % 100000) + ".png";
            byte[] png = Png.encode(rgb, W, W);
            java.util.Vector dirs = new java.util.Vector();
            addDir(dirs, System.getProperty("fileconn.dir.photos"));
            addDir(dirs, System.getProperty("fileconn.dir.graphics"));
            addDir(dirs, "file:///c:/Pictures/"); addDir(dirs, "file:///c:/Other/");
            addDir(dirs, "file:///e:/Pictures/"); addDir(dirs, "file:///e:/Other/");
            try {
                java.util.Enumeration en = javax.microedition.io.file.FileSystemRegistry.listRoots();
                while (en.hasMoreElements()) { String rt = "file:///" + en.nextElement(); addDir(dirs, rt + "Pictures/"); addDir(dirs, rt); }
            } catch (Throwable t) {}
            String err = "";
            for (int i = 0; i < dirs.size(); i++) {
                String dir = (String) dirs.elementAt(i);
                try {
                    FileConnection fc = (FileConnection) Connector.open(dir + name);
                    if (!fc.exists()) fc.create();
                    OutputStream o = fc.openOutputStream(); o.write(png); o.close(); fc.close();
                    status = "Saved: " + dir.substring(8) + name; repaint(); return;
                } catch (SecurityException se) { status = "Save blocked: allow file access in the app's settings"; repaint(); return; }
                catch (Throwable t) { err = t.toString(); }
            }
            status = "Save failed: " + err; repaint();
        } }.start();
    }

    private static void addDir(java.util.Vector v, String d) {
        if (d == null || d.length() == 0) return;
        if (!d.endsWith("/")) d = d + "/";
        if (!v.contains(d)) v.addElement(d);
    }

    private void sprite(Graphics g, int[] img, int x0, int y0, int s, int upto) {
        for (int i = 0; i < 256; i++) {
            int px = x0 + (i & 15) * s, py = y0 + (i >> 4) * s;
            int c = i < upto ? img[i] : 0;
            if (c == 0) g.setColor((((i & 15) + (i >> 4)) & 1) == 0 ? BG : BG2); else g.setColor(ai.pal[c]);
            g.fillRect(px, py, s, s);
        }
    }

    protected void paint(Graphics g) {
        int W = getWidth(), Hh = getHeight();
        g.setColor(0x15171c); g.fillRect(0, 0, W, Hh);
        Font f = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_MEDIUM), fs = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_PLAIN, Font.SIZE_SMALL);
        g.setFont(f); g.setColor(0x9be37b);
        g.drawString("Pixel Garden  -  " + CLS[cls] + "  " + (ai == null ? 80 : ai.temp) + "%", 4, 2, Graphics.TOP | Graphics.LEFT);
        int top = f.getHeight() + 6;
        if (ai != null) {
            if (garden || (gCount > 0 && !busy && status.startsWith("Garden"))) {
                int s = Math.min((W - 8) / 3, (Hh - top - fs.getHeight() - 8) / 4) / 16; int cell = s * 16 + 4;
                int x0 = (W - 3 * cell) / 2;
                for (int k = 0; k < 12; k++) {
                    int cx = x0 + (k % 3) * cell, cy = top + (k / 3) * cell;
                    if (k < gCount) sprite(g, gImgs[k], cx, cy, s, 256);
                    else if (k == gCount && garden) sprite(g, ai.img, cx, cy, s, ai.t);
                    else { g.setColor(BG); g.fillRect(cx, cy, s * 16, s * 16); }
                }
            } else {
                int s = Math.min(W - 8, Hh - top - 2 * fs.getHeight() - 8) / 16; int x0 = (W - s * 16) / 2;
                sprite(g, ai.img, x0, top, s, ai.t);
            }
        }
        g.setFont(fs); g.setColor(0xd0d0d0);
        g.drawString(status, 4, Hh - 2 * fs.getHeight() - 2, Graphics.TOP | Graphics.LEFT);
        g.setColor(0x808890);
        g.drawString("2/8 type 1/3 calm 7 careful 0 garden", 4, Hh - fs.getHeight() - 1, Graphics.TOP | Graphics.LEFT);
    }
}
