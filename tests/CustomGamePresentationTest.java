import java.lang.reflect.*;
import java.util.*;
import com.badlogic.gdx.*;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.*;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.*;
import com.etheller.warsmash.desktop.DesktopLauncher;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.*;
import com.etheller.warsmash.util.AbstractListItemProperty;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapFlag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MenuUI;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MeleeUI;

/** Real GL regression through the custom-game menu callbacks and map loading path.
 * Runs in its own process/evidence directory; never writes to map archives or user profiles.
 */
public final class CustomGamePresentationTest {
    private static int checks;
    private static String map;
    private static int visibility;
    private static MenuUI menu;
    private static War3MapConfig selectedConfig;
    private static int stage;
    private static long started = System.nanoTime();
    private static int firstTick = -1;
    private static long firstFrame;

    private static Object get(Object target, String name) throws Exception {
        Class<?> type = target.getClass();
        while (type != null) {
            try { Field field = type.getDeclaredField(name); field.setAccessible(true); return field.get(target); }
            catch (NoSuchFieldException missing) { type = type.getSuperclass(); }
        }
        throw new NoSuchFieldException(name);
    }
    private static void set(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name); field.setAccessible(true); field.set(target, value);
    }
    private static Object call(Object target, String name, Class<?>[] types, Object... args) throws Exception {
        Method method = target.getClass().getDeclaredMethod(name, types); method.setAccessible(true);
        return method.invoke(target, args);
    }
    private static void check(boolean condition, String label) {
        checks++;
        if (!condition) throw new AssertionError(label);
        Gdx.files.local("checks.txt").writeString("PASS " + label + "\n", true, "UTF-8");
    }
    private static void click(String field) throws Exception { ((GlueButtonFrame) get(menu, field)).onClick(0); }
    private static void shot(String name) {
        Pixmap pixels = ScreenUtils.getFrameBufferPixmap(0, 0, Gdx.graphics.getBackBufferWidth(),
                Gdx.graphics.getBackBufferHeight());
        try { PixmapIO.writePNG(Gdx.files.local(name + ".png"), pixels, -1, true); }
        finally { pixels.dispose(); }
    }
    private static UIFrame findFrame(UIFrame parent, String name) {
        if (name.equals(parent.getName())) return parent;
        if (parent instanceof AbstractUIFrame) {
            ListIterator<UIFrame> it = ((AbstractUIFrame) parent).getChildIterator();
            while (it.hasPrevious()) {
                UIFrame found = findFrame(it.previous(), name);
                if (found != null) return found;
            }
        }
        return null;
    }
    private static void selectMap() throws Exception {
        GameUI root = (GameUI) get(menu, "rootFrame");
        ListBoxFrame list = (ListBoxFrame) findFrame((UIFrame) get(menu, "skirmish"), "MapListBox");
        List<?> items = (List<?>) get(list, "listItems");
        for (int i = 0; i < items.size(); i++) {
            String value = ((AbstractListItemProperty) items.get(i)).getRawValue();
            if (value.replace((char) 92, '/').equalsIgnoreCase(map)) {
                list.setSelectedIndex(i);
                ((ListBoxFrame.ListBoxSelelectionListener) get(list, "selectionListener")).onSelectionChanged(i, value);
                list.positionBounds(root, (Viewport) get(menu, "uiViewport"));
                selectedConfig = (War3MapConfig) get(menu, "currentMapConfig");
                check(selectedConfig != null, "map selected through lobby listener: " + map);
                return;
            }
        }
        throw new AssertionError("Map missing from custom-game list: " + map);
    }
    private static void checkPreview() throws Exception {
        Object pane = get(menu, "skirmishMapInfoPane");
        TextureFrame frame = (TextureFrame) get(pane, "minimapImageTextureFrame");
        Texture texture = ((TextureRegion) get(frame, "texture")).getTexture();
        check(texture.getWidth() > 1 && texture.getHeight() > 1, "preview is real artwork, not transparent placeholder");
        Gdx.files.local("preview.txt").writeString(texture.getWidth() + "x" + texture.getHeight() + "\n", false);
    }
    private static void chooseVisibility() throws Exception {
        call(menu, "showSkirmishPane", new Class<?>[] {boolean.class}, false);
        PopupMenuFrame popup = (PopupMenuFrame) get(menu, "advMapVisibilityMenu");
        CMapFlag[] flags = {CMapFlag.MAP_FOG_HIDE_TERRAIN, CMapFlag.MAP_FOG_MAP_EXPLORED, CMapFlag.MAP_FOG_ALWAYS_VISIBLE};
        for (int index = 0; index < 4; index++) {
            popup.onClickItem(0, index);
            for (int flag = 0; flag < flags.length; flag++) {
                check(selectedConfig.isMapFlagSet(flags[flag]) == (index == flag + 1),
                        "visibility menu " + index + " sets " + flags[flag]);
            }
        }
        popup.onClickItem(0, visibility);
        popup.getPopupMenuFrame().setVisible(false);
        call(menu, "showSkirmishPane", new Class<?>[] {boolean.class}, true);
        call(menu, "showSkirmishPane", new Class<?>[] {boolean.class}, false);
        check(get(menu, "currentMapConfig") == selectedConfig, "advanced pane roundtrip preserves selected config");
        check(selectedConfig.isMapFlagSet(CMapFlag.MAP_FOG_ALWAYS_VISIBLE) == (visibility == 3),
                "advanced pane roundtrip preserves always-visible choice");
    }
    private static void checkFog(CSimulation game) throws Exception {
        boolean oldMask = (boolean) get(game, "fogMaskEnabled"), oldFog = (boolean) get(game, "fogEnabled");
        game.setFogMaskEnabled(true); game.setFogEnabled(true);
        try {
            check(game.isFogEnabled() == (visibility != 3), "effective fog matches lobby after script enables fog");
            check(game.isFogMaskEnabled() == (visibility < 2), "effective mask matches lobby after script enables mask");
            CFogState expected = visibility == 3 ? CFogState.VISIBLE : visibility == 2 ? CFogState.FOGGED : CFogState.MASKED;
            check(game.getFogStateFromSettings(CFogState.MASKED.getMask()) == expected.getMask(), "unexplored cells honor lobby visibility");
            check(game.getFogStateFromSettings(CFogState.FOGGED.getMask()) ==
                    (visibility == 3 ? CFogState.VISIBLE : CFogState.FOGGED).getMask(), "explored cells honor lobby visibility");
            check(game.getFogStateFromSettings(CFogState.VISIBLE.getMask()) == CFogState.VISIBLE.getMask(), "visible cells stay visible");
            game.setFogMaskEnabled(false); game.setFogEnabled(false);
            check(game.getFogStateFromSettings(CFogState.MASKED.getMask()) == CFogState.VISIBLE.getMask(), "script may reveal map under default/explored settings");
        }
        finally { game.setFogMaskEnabled(oldMask); game.setFogEnabled(oldFog); }
        if (visibility == 3) {
            check(!game.isFogEnabled() && !game.isFogMaskEnabled(), "always-visible survived actual map initialization");
            for (int x = 0; x < game.getPathingGrid().getWidth(); x += 32) {
                for (int y = 0; y < game.getPathingGrid().getHeight(); y += 32) {
                    check(game.getPlayer(0).getFogOfWar().isVisible(game, x / 4, y / 4), "remote fog cell visible " + x + "," + y);
                }
            }
        }
    }
    private static void checkBars(WarsmashGdxMapScreen screen) throws Exception {
        Object outer = get(screen, "meleeUI");
        MeleeUI melee = outer instanceof MeleeUI ? (MeleeUI) outer : (MeleeUI) get(outer, "meleeUI");
        GameUI root = (GameUI) get(melee, "rootFrame");
        List<?> bars = (List<?>) get(melee, "hpBarFrames");
        set(melee, "hpBarFrameIndex", bars.size());
        UIFrame fresh = (UIFrame) call(melee, "getHpBar", new Class<?>[0]);
        List<UIFrame> order = new ArrayList<>();
        ListIterator<UIFrame> iterator = root.getChildIterator();
        while (iterator.hasPrevious()) order.add(0, iterator.previous());
        int console = order.indexOf(get(melee, "consoleUI"));
        int top = order.indexOf(get(melee, "upperButtonBar"));
        check(console >= 0, "HUD is attached to frame tree");
        for (Object bar : bars) {
            check(order.indexOf(bar) >= 0 && order.indexOf(bar) < console, "pooled bar is behind console");
            if (top >= 0) check(order.indexOf(bar) < top, "pooled bar is behind top menu");
        }
        check(order.indexOf(fresh) < console, "newly allocated bar cannot cover existing HUD");
        fresh.setVisible(false);
    }
    private static void step() throws Exception {
        if ((System.nanoTime() - started) / 1e9 > 180) throw new AssertionError("Timeout at stage " + stage);
        Game game = (Game) Gdx.app.getApplicationListener();
        Screen screen = game.getScreen();
        if (stage <= 4) {
            if (!(screen instanceof WarsmashGdxMenuScreen)) return;
            menu = (MenuUI) get(screen, "menuUI");
            if (menu == null) return;
        }
        switch (stage) {
        case 0: click("singlePlayerButton"); stage++; break;
        case 1:
            if (!((UIFrame) get(menu, "skirmishButton")).isVisibleOnScreen()) return;
            click("skirmishButton"); stage++; break;
        case 2:
            if (!((UIFrame) get(menu, "skirmish")).isVisibleOnScreen()) return;
            selectMap(); stage++; break;
        case 3: checkPreview(); shot("map-preview"); chooseVisibility(); stage++; break;
        case 4:
            shot("advanced-options");
            ((GlueButtonFrame) findFrame((UIFrame) get(menu, "skirmish"), "PlayGameButton")).onClick(0);
            stage++; break;
        case 5:
            if (!(screen instanceof WarsmashGdxMapScreen)) return;
            War3MapViewer viewer = ((WarsmashGdxMapScreen) screen).getViewer();
            CSimulation simulation = viewer.simulation;
            if (firstTick < 0) { firstTick = simulation.getGameTurnTick(); firstFrame = Gdx.graphics.getFrameId(); WarsmashConstants.ALWAYS_SHOW_HEALTH_BARS = true; shot("game-entry"); }
            Gdx.files.local("progress.txt").writeString("stage=" + stage + " tick=" + simulation.getGameTurnTick() + " first=" + firstTick + " frames=" + Gdx.graphics.getFrameId() + "\n", false);
            if (simulation.getGameTurnTick() - firstTick < 60 || Gdx.graphics.getFrameId() - firstFrame < 10) return;
            checkFog(simulation); checkBars((WarsmashGdxMapScreen) screen); shot("game-visible");
            Gdx.files.local("result.txt").writeString("PASS " + map + " visibility=" + visibility + " checks=" + checks
                    + " ticks=" + simulation.getGameTurnTick() + "\n", false, "UTF-8");
            stage++; Gdx.app.exit(); break;
        }
    }
    public static void main(String[] args) throws Exception {
        map = args[0]; visibility = Integer.parseInt(args[1]);
        DesktopLauncher.main(new String[] {"-window", "-ini", args[2]});
        Gdx.app.postRunnable(() -> com.badlogic.gdx.utils.Timer.schedule(new com.badlogic.gdx.utils.Timer.Task() {
            @Override public void run() {
                try { step(); }
                catch (Throwable failure) {
                    failure.printStackTrace();
                    Gdx.files.local("result.txt").writeString("FAIL stage=" + stage + " " + failure + "\n", false);
                    cancel(); Gdx.app.exit();
                }
            }
        }, 1f, 1f));
    }
}
