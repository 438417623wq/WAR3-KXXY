import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import java.util.ArrayList;
import java.util.List;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.BitmapFontCache;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.SingleStringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.LeaderboardFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;

/** CPU-only frame/glyph geometry checks; debug renderer uses a proxy without a GL context. */
public final class LeaderboardUiTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        Path root = Paths.get(args[0]);
        installNoContextGraphics();
        for (float scale : new float[] { 0.5f, 1f, 1.5f, 2f }) {
            for (int rows : new int[] { 0, 1, 4, 12 }) geometry(scale, rows);
            textGeometry(scale);
        }
        timerLifetime();
        wiring(root);
        System.out.println("PASS: " + checks + " UI assertions; actual Frame geometry, TimerDialog lifetime, source/FDF wiring; no GL");
    }

    private static void geometry(float scale, int rows) {
        SimpleFrame root = new SimpleFrame("root", null);
        root.setWidth(800 * scale);
        root.setHeight(600 * scale);
        SimpleFrame board = new SimpleFrame("board", root);
        board.setWidth(290 * scale);
        board.setHeight((18 * (rows + 1) + 18) * scale);
        board.addSetPoint(new SetPoint(FramePoint.TOPRIGHT, root, FramePoint.TOPRIGHT, -12 * scale, -55 * scale));
        SimpleFrame backdrop = new SimpleFrame("backdrop", board);
        backdrop.setWidth(256 * scale);
        backdrop.setHeight(256 * scale);
        backdrop.setWidth(0);
        backdrop.setHeight(0);
        backdrop.setSetAllPoints(true, 0);
        board.add(backdrop);
        SimpleFrame value = new SimpleFrame("value", board);
        value.setWidth(61 * scale);
        value.setHeight(18 * scale);
        value.addSetPoint(new SetPoint(FramePoint.TOPRIGHT, board, FramePoint.TOPRIGHT, -9 * scale, -30 * scale));
        board.add(value);
        board.positionBounds(null, null);
        check(close(board.getFramePointY(FramePoint.TOP), 545 * scale), "board stays below resource bar");
        check(close(backdrop.getFramePointY(FramePoint.TOP), board.getFramePointY(FramePoint.TOP)), "backdrop top follows board");
        check(close(backdrop.getFramePointY(FramePoint.BOTTOM), board.getFramePointY(FramePoint.BOTTOM)), "backdrop bottom follows board");
        check(close(backdrop.getFramePointX(FramePoint.LEFT), board.getFramePointX(FramePoint.LEFT)), "backdrop left follows board");
        check(close(backdrop.getFramePointX(FramePoint.RIGHT), board.getFramePointX(FramePoint.RIGHT)), "backdrop right follows board");
        check(value.getFramePointX(FramePoint.RIGHT) < backdrop.getFramePointX(FramePoint.RIGHT), "score stays inside right border");
        check(board.getFramePointY(FramePoint.BOTTOM) > 0, "12 player rows stay on screen");
        SimpleFrame timer = new SimpleFrame("timer", root);
        timer.setWidth(170 * scale);
        timer.setHeight(30 * scale);
        timer.addSetPoint(new SetPoint(FramePoint.TOPRIGHT, board, FramePoint.BOTTOMRIGHT, 0, -4 * scale));
        timer.positionBounds(null, null);
        check(timer.getFramePointY(FramePoint.TOP) < board.getFramePointY(FramePoint.BOTTOM), "timer stacks below scoreboard");
        check(close(timer.getFramePointX(FramePoint.RIGHT), board.getFramePointX(FramePoint.RIGHT)), "timer shares right margin");
        board.setHeight((18 * (rows + 2) + 18) * scale);
        board.positionBounds(null, null);
        timer.positionBounds(null, null);
        check(close(backdrop.getFramePointY(FramePoint.TOP), 545 * scale), "refresh keeps top anchored");
        check(timer.getFramePointY(FramePoint.TOP) < backdrop.getFramePointY(FramePoint.BOTTOM), "timer follows resized board");
    }

    private static void timerLifetime() {
        SimpleFrame frame = new SimpleFrame("TimerDialog", null);
        frame.setVisible(false);
        CTimerDialog dialog = new CTimerDialog(null, frame, null, null);
        check(!dialog.isVisible() && !dialog.isDestroyed(), "timer initially hidden");
        dialog.setVisible(true);
        check(dialog.isVisible() && dialog.getFrame() == frame, "timer exposes owned frame");
        dialog.destroy();
        dialog.setVisible(true);
        check(dialog.isDestroyed() && !dialog.isVisible() && !frame.isVisible(), "destroy cannot reshow timer");
        dialog.destroy();
        check(dialog.isDestroyed(), "timer destruction idempotent");
    }

    private static void wiring(Path root) throws Exception {
        String ui = read(root.resolve("core/src/com/etheller/warsmash/viewer5/handlers/w3x/ui/MeleeUI.java"));
        String create = method(ui, "public CTimerDialog createTimerDialog(");
        String destroy = method(ui, "public void destroyTimerDialog(");
        check(create.contains("createFrameScoped(\"TimerDialog\""), "timer uses private FDF instance");
        check(create.contains("findDialogFrame(timerDialog, \"TimerDialogValue\")"), "timer binds correct FDF value");
        check(create.contains("findDialogFrame(timerDialog, \"TimerDialogTitle\")"), "timer binds title");
        check(create.contains("timerDialog.setVisible(false)") && create.contains("timerDialog.positionBounds("), "timer starts hidden and positioned");
        check(create.contains("this.timerDialogs.add(dialog)") && create.contains("this.rootFrame.add(timerDialog)"), "timer registered for update and render");
        check(destroy.contains("this.timerDialogs.remove(dialog)") && destroy.contains("dialog.destroy()")
                && destroy.contains("this.rootFrame.remove(dialog.getFrame())"), "timer removed from update and render");
        String select = method(ui, "public void selectUnitFromScript(");
        check(select.contains("new ArrayList<>(this.selectedUnits)"), "script selection retains previous group");
        check(select.contains("selection.contains(renderUnit)") && select.contains("selection.add(renderUnit)")
                && select.contains("selection.remove(renderUnit)"), "script select and deselect retain membership semantics");
        check(select.contains("this.war3MapViewer.doSelectUnit(") && select.contains("selectUnits(selection)"), "script selection refreshes world and full UI");
        check(method(ui, "public void clearSelection()").contains("selectUnits(new ArrayList<RenderUnit>())"), "clear selection refreshes full UI");
        String selectUnits = method(ui, "private void selectUnits(");
        check(selectUnits.contains("listener.dispose()") && selectUnits.contains("this.multiSelectUnitStateListeners.clear()"), "selection refresh cleans subscriptions");
        String view = read(root.resolve("core/src/com/etheller/warsmash/viewer5/handlers/w3x/ui/dialog/LeaderboardFrame.java"));
        check(view.contains("backdrop.setWidth(0)") && view.contains("backdrop.setHeight(0)"), "backdrop template dimensions reset");
        check(view.contains("setText(this.title, board.getLabel(), board.getLabelColor())"), "resolved native title reaches StringFrame intact");
        Path fdf = root.resolve("diagnostics/map-script-audit-20261204-01/timer-ui-war3/UI_FrameDef_UI_TimerDialog.fdf");
        String definition = read(fdf);
        check(definition.contains("\"TimerDialogValue\"") && !definition.contains("\"TimeDialogValue\""), "original TimerDialog FDF field spelling");
    }

    private static void installNoContextGraphics() {
        // StringFrame eagerly constructs an unused debug ShapeRenderer. Use the same
        // no-context GL proxy pattern as GlOwnershipTest; no window/context is opened.
        com.badlogic.gdx.utils.GdxNativesLoader.load();
        com.badlogic.gdx.Gdx.app = (com.badlogic.gdx.Application) java.lang.reflect.Proxy.newProxyInstance(
                LeaderboardUiTest.class.getClassLoader(), new Class<?>[] { com.badlogic.gdx.Application.class },
                (p, m, a) -> m.getName().equals("getType") ? com.badlogic.gdx.Application.ApplicationType.Desktop : defaultValue(m.getReturnType()));
        com.badlogic.gdx.Gdx.graphics = (com.badlogic.gdx.Graphics) java.lang.reflect.Proxy.newProxyInstance(
                LeaderboardUiTest.class.getClassLoader(), new Class<?>[] { com.badlogic.gdx.Graphics.class },
                (p, m, a) -> defaultValue(m.getReturnType()));
        com.badlogic.gdx.graphics.GL20 gl = (com.badlogic.gdx.graphics.GL20) java.lang.reflect.Proxy.newProxyInstance(
                LeaderboardUiTest.class.getClassLoader(), new Class<?>[] { com.badlogic.gdx.graphics.GL20.class },
                (p, m, a) -> {
                    String name = m.getName();
                    if (name.startsWith("glDraw")) throw new AssertionError("Headless layout test must not draw");
                    if (name.equals("glGetShaderiv")) ((java.nio.IntBuffer) a[2]).put(0, 1);
                    if (name.equals("glGetProgramiv")) ((java.nio.IntBuffer) a[2]).put(0,
                            ((Integer) a[1]) == com.badlogic.gdx.graphics.GL20.GL_LINK_STATUS ? 1 : 0);
                    if (name.startsWith("glCreate") || name.equals("glGenBuffer")) return 1;
                    return defaultValue(m.getReturnType());
                });
        com.badlogic.gdx.Gdx.gl = gl;
        com.badlogic.gdx.Gdx.gl20 = gl;
    }

    private static Object defaultValue(Class<?> type) {
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0f;
        return null;
    }

    private static void textGeometry(float scale) throws Exception {
        Viewport viewport = new Viewport() {
            @Override public void update(int width, int height, boolean centerCamera) { }
        };
        viewport.setWorldSize(800 * scale, 600 * scale);
        // Supply only the CPU layout dependencies; skip GameUI's asset/GL constructor.
        GameUI root = (GameUI) allocate(GameUI.class);
        field(root, "renderBounds", new Rectangle(0, 0, 800 * scale, 600 * scale));
        field(root, "viewport", viewport);
        field(root, "glyphLayout", new GlyphLayout());
        SimpleFrame panel = new SimpleFrame("SmashLeaderboard", root);
        BitmapFont font = font(scale);
        StringFrame title = new StringFrame("title", panel, Color.WHITE, TextJustify.CENTER, TextJustify.MIDDLE,
                font, "", null, null);
        panel.add(title);
        LeaderboardFrame view = (LeaderboardFrame) allocate(LeaderboardFrame.class);
        field(view, "root", root);
        field(view, "viewport", viewport);
        field(view, "frame", panel);
        field(view, "font", font);
        field(view, "title", title);
        field(view, "rows", new ArrayList<>());
        CLeaderboard board = new CLeaderboard(1);
        board.setLabel("== Wave 01 ==");
        board.addItem("WorldEdit", 100, 0);
        board.setSizeByItemCount(1);
        Method refresh = LeaderboardFrame.class.getDeclaredMethod("refresh", CLeaderboard.class);
        refresh.setAccessible(true);
        refresh.invoke(view, board);
        assertTextInsets(view, panel, scale);
        board.setLabel("== Wave 01 ==|nRemaining player scores");
        board.addItem("WorldEdit|nBonus", Integer.MIN_VALUE, 1);
        board.setSizeByItemCount(2);
        refresh.invoke(view, board);
        assertTextInsets(view, panel, scale);
        board.sortByValue(true);
        board.setStyle(false, true, true, true);
        refresh.invoke(view, board);
        assertTextInsets(view, panel, scale);
    }

    private static void assertTextInsets(LeaderboardFrame view, SimpleFrame panel, float scale) throws Exception {
        float left = panel.getFramePointX(FramePoint.LEFT) + 18 * scale;
        float right = panel.getFramePointX(FramePoint.RIGHT) - 18 * scale;
        float top = panel.getFramePointY(FramePoint.TOP) - 18 * scale;
        float bottom = panel.getFramePointY(FramePoint.BOTTOM) + 18 * scale;
        List<StringFrame> text = new ArrayList<>();
        text.add((StringFrame) get(view, "title"));
        for (Object row : (List<?>) get(view, "rows")) {
            text.add((StringFrame) get(row, "label"));
            text.add((StringFrame) get(row, "value"));
            TextureFrame icon = (TextureFrame) get(row, "icon");
            if (icon.isVisible()) {
                check(icon.getFramePointX(FramePoint.LEFT) >= left, "player icon inset from inner border");
                check(icon.getFramePointY(FramePoint.TOP) <= top && icon.getFramePointY(FramePoint.BOTTOM) >= bottom,
                        "player icon vertically inside inner border");
            }
        }
        for (StringFrame frame : text) {
            if (!frame.isVisible()) continue;
            check(frame.getAssignedHeight() > 0, "text has an explicit line box");
            for (Object part : (List<?>) get(frame, "internalFrames")) {
                SingleStringFrame run = (SingleStringFrame) part;
                BitmapFont font = (BitmapFont) get(run, "frameFont");
                BitmapFontCache cache = font.getCache();
                cache.setText((String) get(run, "text"), run.getFramePointX(FramePoint.LEFT), run.getFramePointY(FramePoint.TOP));
                float[] vertices = cache.getVertices();
                for (int i = 0; i < cache.getVertexCount(0); i += 5) {
                    check(vertices[i] >= left - 0.1f && vertices[i] <= right + 0.1f,
                            "actual glyph vertex inside left/right gold border: " + frame.getName() + " text=" + frame.getText()
                                    + " x=" + vertices[i] + " allowed=" + left + ".." + right + " scale=" + scale);
                    check(vertices[i + 1] >= bottom - 0.1f && vertices[i + 1] <= top + 0.1f,
                            "actual glyph vertex inside top/bottom gold border: " + frame.getName());
                }
            }
        }
    }

    private static BitmapFont font(float scale) {
        BitmapFont.BitmapFontData data = new BitmapFont.BitmapFontData() {
            @Override public void setGlyphRegion(BitmapFont.Glyph glyph, TextureRegion region) { }
        };
        data.lineHeight = 14;
        data.capHeight = 10;
        data.ascent = 0;
        data.descent = -3;
        data.down = -14;
        data.spaceXadvance = 5;
        for (int c = 32; c < 127; c++) {
            BitmapFont.Glyph glyph = new BitmapFont.Glyph();
            glyph.id = c;
            glyph.width = c == 32 ? 0 : 6;
            glyph.height = c == 32 ? 0 : 10;
            glyph.xadvance = c == 32 ? 5 : 7;
            glyph.yoffset = -10;
            data.setGlyph(c, glyph);
        }
        data.setScale(scale);
        return new BitmapFont(data, new TextureRegion(), false);
    }

    private static Object allocate(Class<?> type) throws Exception {
        Class<?> unsafeType = Class.forName("sun.misc.Unsafe");
        Field field = unsafeType.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return unsafeType.getMethod("allocateInstance", Class.class).invoke(field.get(null), type);
    }

    private static Field findField(Object object, String name) throws Exception {
        for (Class<?> type = object.getClass(); type != null; type = type.getSuperclass()) {
            try { Field field = type.getDeclaredField(name); field.setAccessible(true); return field; }
            catch (NoSuchFieldException next) { }
        }
        throw new NoSuchFieldException(name);
    }
    private static void field(Object object, String name, Object value) throws Exception { findField(object, name).set(object, value); }
    private static Object get(Object object, String name) throws Exception { return findField(object, name).get(object); }

    private static String method(String source, String signature) {
        int start = source.indexOf(signature);
        if (start < 0) throw new AssertionError("Missing " + signature);
        int open = source.indexOf('{', start);
        int depth = 1;
        int end = open + 1;
        while (depth > 0 && end < source.length()) {
            char c = source.charAt(end++);
            if (c == '{') depth++;
            if (c == '}') depth--;
        }
        return source.substring(open + 1, end - 1);
    }
    private static String read(Path path) throws Exception { return new String(Files.readAllBytes(path), StandardCharsets.UTF_8); }
    private static boolean close(float a, float b) { return Math.abs(a - b) < 0.01f; }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
}
