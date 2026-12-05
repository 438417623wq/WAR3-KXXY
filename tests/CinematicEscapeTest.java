import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.input.touch.RtsTouchAdapter;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MeleeUI;

/** Input routing without loading a renderer or game assets. */
public final class CinematicEscapeTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        cinematicEscape(true, true);
        cinematicEscape(false, false);
        cinematicEscape(true, false);
        normalEscape();
        menuDuringCinematic();
        touchSkip();
        System.out.println("PASS CinematicEscapeTest: " + checks
                + " assertions (visible/hidden cinematic UI, control lock, menus, F10, touch long press)");
    }

    private static void cinematicEscape(boolean panelVisible, boolean userControl) throws Exception {
        Fixture f = new Fixture(panelVisible, userControl);
        equal(true, f.ui.isCinematicActive(), "scene detected regardless of panel visibility");
        equal(true, f.ui.keyDown(Input.Keys.ESCAPE), "cinematic consumes Escape");
        equal(List.of(JassGameEventsWar3.EVENT_PLAYER_END_CINEMATIC.getEventId()), f.events,
                "Escape delivers the map's skip event exactly once");
        equal(false, f.ui.isEscMenuVisible(), "skip must not open a menu");
        equal(false, f.viewer.isSimulationPaused(), "skip must not pause queued script execution");
        equal(panelVisible, f.cinematic.isVisible(), "the map script owns cinematic cleanup");
    }

    private static void normalEscape() throws Exception {
        Fixture f = new Fixture(false, true);
        equal(false, f.ui.isCinematicActive(), "normal gameplay is not a cinematic");
        equal(false, f.ui.skipCinematic(), "normal gameplay does not send a skip");
        equal(true, f.ui.keyDown(Input.Keys.ESCAPE), "normal Escape opens menu");
        equal(true, f.ui.isEscMenuVisible(), "menu shown");
        equal(true, f.viewer.isMenuAutoPaused(), "menu pauses game");
        equal(List.of(), f.events, "opening menu emits no skip event");
        f.ui.showEscMenuPanel(f.confirmQuit);
        f.ui.keyDown(Input.Keys.ESCAPE);
        equal(true, f.endGame.isVisible(), "Escape backs out of quit confirmation");
        f.ui.keyDown(Input.Keys.ESCAPE);
        equal(true, f.mainMenu.isVisible(), "Escape backs out to menu root");
        f.ui.keyDown(Input.Keys.ESCAPE);
        equal(false, f.ui.isEscMenuVisible(), "Escape closes root menu");
        equal(false, f.viewer.isMenuAutoPaused(), "closing menu resumes simulation");
    }

    private static void menuDuringCinematic() throws Exception {
        Fixture f = new Fixture(false, false);
        f.ui.keyDown(Input.Keys.F10);
        equal(true, f.ui.isEscMenuVisible(), "F10 can explicitly open menu during a scene");
        equal(false, f.ui.skipCinematic(), "touch skip cannot run behind an open menu");
        f.ui.keyDown(Input.Keys.ESCAPE);
        equal(false, f.ui.isEscMenuVisible(), "Escape first closes the open menu");
        equal(List.of(), f.events, "closing menu does not skip underlying scene");
        f.ui.keyDown(Input.Keys.ESCAPE);
        equal(1, f.events.size(), "next Escape skips the scene");
        equal(false, f.viewer.isSimulationPaused(), "skip remains unpaused");
    }

    private static void touchSkip() throws Exception {
        Fixture f = new Fixture(false, false);
        WarsmashGdxMapScreen screen = allocate(WarsmashGdxMapScreen.class);
        set(screen, "meleeUIBase", f.ui);
        Input previousInput = Gdx.input;
        try {
            Gdx.input = (Input) Proxy.newProxyInstance(Input.class.getClassLoader(),
                    new Class<?>[] {Input.class}, (proxy, method, values) -> {
                        if (method.getName().equals("getInputProcessor")) return screen;
                        throw new AssertionError("Unexpected input call: " + method.getName());
                    });
            new RtsTouchAdapter(null, false).longPress(200, 200);
            equal(List.of(JassGameEventsWar3.EVENT_PLAYER_END_CINEMATIC.getEventId()), f.events,
                    "touch long press reaches the same map event");
            equal(false, f.ui.isEscMenuVisible(), "long press does not open menu");
            set(f.ui, "userControlEnabled", true);
            equal(false, screen.skipCinematic(), "touch target returns to normal input after scene ends");
            equal(1, f.events.size(), "normal touch target emits no additional skip");
        }
        finally {
            Gdx.input = previousInput;
        }
    }

    private static final class Fixture {
        final MeleeUI ui = allocate(MeleeUI.class);
        final War3MapViewer viewer = allocate(War3MapViewer.class);
        final SimpleFrame cinematic = new SimpleFrame("CinematicPanel", null);
        final SimpleFrame mainMenu;
        final SimpleFrame endGame;
        final SimpleFrame confirmQuit;
        final List<Integer> events = new ArrayList<>();

        Fixture(boolean panelVisible, boolean userControl) throws Exception {
            set(ui, "war3MapViewer", viewer);
            set(ui, "userControlEnabled", userControl);
            cinematic.setVisible(panelVisible);
            set(ui, "cinematicPanel", cinematic);
            frame("smashEscMenu");
            frame("escMenuBackdrop");
            frame("escMenuMainPanel");
            mainMenu = frame("escMenuInnerMainPanel");
            endGame = frame("escMenuInnerEndGamePanel");
            confirmQuit = frame("escMenuInnerConfirmQuitPanel");
            frame("escMenuInnerHelpPanel");
            frame("escMenuInnerTipsPanel");
            set(ui, "unitOrderListener", Proxy.newProxyInstance(CPlayerUnitOrderListener.class.getClassLoader(),
                    new Class<?>[] {CPlayerUnitOrderListener.class}, (proxy, method, values) -> {
                        if (method.getName().equals("issueGuiPlayerEvent")) {
                            events.add((Integer) values[0]);
                            return null;
                        }
                        throw new AssertionError("Unexpected unit order: " + method.getName());
                    }));
        }

        private SimpleFrame frame(String field) throws Exception {
            SimpleFrame frame = new SimpleFrame(field, null);
            frame.setVisible(false);
            set(ui, field, frame);
            return frame;
        }
    }

    private static <T> T allocate(Class<T> type) throws Exception {
        // As in MenuSinglePlayerLaunchTest, bypass constructors that require OpenGL/assets.
        Class<?> unsafe = Class.forName("sun.misc.Unsafe");
        Field instance = unsafe.getDeclaredField("theUnsafe");
        instance.setAccessible(true);
        return type.cast(unsafe.getMethod("allocateInstance", Class.class).invoke(instance.get(null), type));
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static void equal(Object expected, Object actual, String message) {
        checks++;
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(message + ": expected=" + expected + ", actual=" + actual);
        }
    }
}
