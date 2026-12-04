import javax.microedition.midlet.MIDlet;
import javax.microedition.lcdui.*;

public class PixMidlet extends MIDlet implements CommandListener {
    private PixCanvas canvas;
    private final Command cmdExit = new Command("Exit", Command.EXIT, 1);
    private final Command cmdHelp = new Command("Help", Command.SCREEN, 2);
    private final Command cmdBack = new Command("Back", Command.BACK, 1);
    protected void startApp() {
        if (canvas == null) {
            canvas = new PixCanvas(this);
            canvas.addCommand(cmdExit); canvas.addCommand(cmdHelp); canvas.setCommandListener(this);
        }
        Display.getDisplay(this).setCurrent(canvas);
    }
    protected void pauseApp() { }
    protected void destroyApp(boolean u) { if (canvas != null) canvas.stop(); }
    public void commandAction(Command c, Displayable d) {
        if (c == cmdExit) { destroyApp(true); notifyDestroyed(); }
        else if (c == cmdHelp) {
            Form f = new Form("Pixel Garden");
            f.append("An AI painter that runs fully on this phone. It paints 16x16 pixel art, one pixel at a time.\n\n" +
                "5: paint a new picture\n9: remix (keep the top rows, repaint the rest)\n4 / 6: remix keeps fewer / more rows\n" +
                "2 / 8: type (Flower, Tree, Plant, Mushroom, Anything)\n1 / 3: calmer / wilder colours\n7: careful mode, paints 3 and keeps the most coherent (3x slower)\n0: garden mode, paints 12 at once\n*: save as PNG (the full path is shown after saving)\n\n" +
                "Brain v2: GRU that looks at the pixels left, up-left, up and up-right, trained on 71,000 plant sprites and 80,000 other sprites.");
            f.addCommand(cmdBack); f.setCommandListener(this); Display.getDisplay(this).setCurrent(f);
        } else if (c == cmdBack) Display.getDisplay(this).setCurrent(canvas);
    }
}
