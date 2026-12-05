import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Objects;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MenuUI;

/** Exercises the launch guard and rejected startMap paths without constructing/rendering a game UI. */
public final class MenuSinglePlayerLaunchTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        selectionGuard();
        Application previousApp = Gdx.app;
        String previousBackend = System.getProperty("warsmash.mpq.backend");
        try {
            System.clearProperty("warsmash.mpq.backend");
            Gdx.app = (Application) Proxy.newProxyInstance(Application.class.getClassLoader(),
                    new Class<?>[] {Application.class}, (proxy, method, values) -> {
                        if (method.getName().equals("error")) {
                            return null; // Error reporting is expected; no desktop backend is started.
                        }
                        throw new AssertionError("Unexpected application call: " + method.getName());
                    });
            failedDirectStart(new IOException("injected archive read failure"));
            failedDirectStart(new IllegalArgumentException("injected invalid archive"));
        }
        finally {
            Gdx.app = previousApp;
            if (previousBackend == null) {
                System.clearProperty("warsmash.mpq.backend");
            }
            else {
                System.setProperty("warsmash.mpq.backend", previousBackend);
            }
        }
        System.out.println("PASS MenuSinglePlayerLaunchTest: " + checks
                + " assertions (missing/stale selection, edited local slot, rejected direct starts)");
    }

    private static void selectionGuard() throws Exception {
        MenuUI menu = newMenuWithoutRenderer();
        String selected = "Maps/Scenario/Selected.w3x";
        String failed = "Maps/Scenario/Failed.w3x";
        Method guard = MenuUI.class.getDeclaredMethod("getSkirmishLocalPlayer", String.class);
        guard.setAccessible(true);
        equal(-1, guard.invoke(menu, selected), "initial/unconfigured selection cannot launch");
        War3MapConfig config = configWithHuman(4);
        set(menu, "currentMapConfig", config);
        set(menu, "selectedSkirmishMapConfig", config);
        set(menu, "selectedSkirmishMapPath", selected);
        equal(4, guard.invoke(menu, selected), "loaded selection uses nonzero local slot");
        equal(-1, guard.invoke(menu, new Object[] {null}), "deselected map cannot launch");
        equal(-1, guard.invoke(menu, failed), "changed/failed path cannot reuse prior config");

        set(menu, "currentMapConfig", null);
        equal(-1, guard.invoke(menu, selected), "runtime selection failure cannot launch null config");
        set(menu, "currentMapConfig", configWithHuman(2));
        equal(-1, guard.invoke(menu, selected), "unrelated campaign/network config cannot start selected map");
        set(menu, "currentMapConfig", config);
        set(menu, "selectedSkirmishMapConfig", null);
        equal(-1, guard.invoke(menu, selected), "cleared successful selection cannot launch stale current config");
        set(menu, "selectedSkirmishMapConfig", config);
        set(menu, "selectedSkirmishMapPath", null);
        equal(-1, guard.invoke(menu, selected), "failed selection has no accepted path");

        set(menu, "selectedSkirmishMapPath", selected);
        config.getPlayer(4).setSlotState(CPlayerSlotState.EMPTY);
        config.getPlayer(7).setController(CMapControl.USER);
        config.getPlayer(7).setSlotState(CPlayerSlotState.PLAYING);
        equal(7, guard.invoke(menu, selected), "launch follows current lobby's local user");
        equal(CPlayerSlotState.EMPTY, config.getPlayer(4).getSlotState(), "launch does not reapply defaults");
        config.getPlayer(7).setSlotState(CPlayerSlotState.LEFT);
        equal(-1, guard.invoke(menu, selected), "lobby without active humans cannot launch as player zero");
        equal(null, get(menu, "beginGameInformation"), "rejected guard never starts loading");
    }

    private static void failedDirectStart(Exception failure) throws Exception {
        MenuUI menu = newMenuWithoutRenderer();
        int[] archiveReads = {0};
        DataSource failingSource = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
                new Class<?>[] {DataSource.class}, (proxy, method, values) -> {
                    if (method.getName().equals("has")) {
                        return true;
                    }
                    if (method.getName().equals("read")) {
                        archiveReads[0]++;
                        throw failure;
                    }
                    throw new AssertionError("Unexpected data-source call: " + method.getName());
                });
        War3MapConfig oldConfig = configWithHuman(3);
        set(menu, "dataSource", failingSource);
        set(menu, "currentMapConfig", oldConfig);
        set(menu, "selectedSkirmishMapConfig", oldConfig);
        set(menu, "selectedSkirmishMapPath", "Maps/Old.w3x");
        set(menu, "lastLoadedMapPath", "Maps/Old.w3x");
        menu.startMap("Maps/Broken.w3x");
        equal(1, archiveReads[0], "direct start attempted the requested archive");
        equal(null, get(menu, "currentMapConfig"), "failed direct start clears old lobby config");
        equal(null, get(menu, "beginGameInformation"), "failed direct start never queues loading");
        equal(null, get(menu, "loadingMap"), "failed direct start has no pending viewer");
        equal("Maps/Old.w3x", menu.getLastLoadedMapPath(), "failure does not replace last successfully started path");
        equal("GOING_TO_MAIN_MENU", get(menu, "menuState").toString(), "failure returns to the menu");
        equal(true, ((String) get(menu, "lastSaveError")).contains("Maps/Broken.w3x"), "failure reports requested path");
        equal(CPlayerSlotState.PLAYING, oldConfig.getPlayer(3).getSlotState(), "failure does not mutate old config");
        menu.startMap("Maps/Broken.w3x");
        equal(2, archiveReads[0], "same failed path can be retried");
        equal(null, get(menu, "beginGameInformation"), "failed retry also stays out of loading");
    }

    private static War3MapConfig configWithHuman(int index) {
        War3MapConfig config = new War3MapConfig(WarsmashConstants.MAX_PLAYERS);
        config.getPlayer(index).setController(CMapControl.USER);
        config.getPlayer(index).setSlotState(CPlayerSlotState.PLAYING);
        return config;
    }

    private static MenuUI newMenuWithoutRenderer() throws Exception {
        // MenuUI's normal constructor requires game assets and preferences. Only its
        // config/guard fields are needed here; never call main(), update() or render().
        Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
        Field instance = unsafeClass.getDeclaredField("theUnsafe");
        instance.setAccessible(true);
        return (MenuUI) unsafeClass.getMethod("allocateInstance", Class.class)
                .invoke(instance.get(null), MenuUI.class);
    }

    private static void set(MenuUI menu, String name, Object value) throws Exception {
        Field field = MenuUI.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(menu, value);
    }

    private static Object get(MenuUI menu, String name) throws Exception {
        Field field = MenuUI.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(menu);
    }

    private static void equal(Object expected, Object actual, String message) {
        checks++;
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(message + ": expected=" + expected + ", actual=" + actual);
        }
    }
}
