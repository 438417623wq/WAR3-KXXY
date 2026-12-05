import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.badlogic.gdx.utils.Json;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameClass;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.parsers.fdf.datamodel.fields.StringFrameDefinitionField;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.save.SaveGameManager;
import com.etheller.warsmash.save.SaveSnapshot;
import com.etheller.warsmash.save.WorldSnapshotCapture;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MenuUI;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.OptionsPanelController;

/** Exercises difficulty controls and save/restart state without a game window or game assets. */
public final class CampaignDifficultyTest {
    private static int checks;
    private static final CMapDifficulty[] CHOICES = { CMapDifficulty.EASY, CMapDifficulty.NORMAL, CMapDifficulty.HARD };

    public static void main(String[] args) throws Exception {
        installNoContextGraphics();
        equal(CMapDifficulty.NORMAL, config().getGameDifficulty(), "new maps default to normal");
        popupSelection(true, true);
        popupSelection(false, false);
        restartAndSaveRoundTrip(Path.of(args[1]));
        optionsDisplay();
        launchWiring(Path.of(args[0]));
        System.out.println("PASS CampaignDifficultyTest: " + checks
                + " assertions (popup clicks/title/closure, restart, save capture/load, legacy saves, options, launch wiring)");
    }

    private static void popupSelection(boolean nestedTitle, boolean localized) throws Exception {
        MenuUI menu = allocate(MenuUI.class);
        GameUI root = root(localized);
        set(menu, "rootFrame", root);
        // Unsafe bypasses Java field initializers; the real default is separately checked below.
        set(menu, "selectedCampaignDifficulty", CMapDifficulty.NORMAL);
        PopupMenuFrame popup = new PopupMenuFrame("DifficultySelect", root);
        MenuFrame items = new MenuFrame("CampaignPopupMenuMenu", root);
        popup.setPopupMenuFrame(items);
        items.setOnClick(popup::onClickItem); // The POPUPMENU inflater supplies this bridge.
        StringFrame title;
        if (nestedTitle) {
            // This matches CampaignPopupMenuTitleTemplate: TEXTBUTTON with a named TEXT child.
            // Execute GameUI's real TEXTBUTTON inflater so a missing ButtonText cannot be hidden by the fixture.
            FrameDefinition definition = new FrameDefinition(FrameClass.Frame, "TEXTBUTTON", "CampaignPopupMenuTitle");
            definition.set("ButtonText", new StringFrameDefinitionField("CampaignPopupMenuTitleTextTemplate"));
            definition.add(new FrameDefinition(FrameClass.Frame, "TEXT", "CampaignPopupMenuTitleTextTemplate"));
            UIFrame inflated = root.inflate(definition, popup, null, false);
            equal(TextButtonFrame.class, inflated.getClass(), "FDF TEXTBUTTON inflates to actual TextButtonFrame");
            UIFrame text = ((TextButtonFrame) inflated).getButtonText();
            check(text instanceof StringFrame, "TEXTBUTTON inflater must create and assign its ButtonText child");
            title = (StringFrame) text;
            popup.setButtonText(inflated);
        }
        else {
            title = new NoLayoutText("caption");
            popup.setButtonText(title);
        }
        frames(root).put("DifficultySelect", popup);
        NoLayoutText description = new NoLayoutText("DifficultyDescriptionText");
        description.setText("Template description", root, null);
        frames(root).put(description.getName(), description);
        War3MapConfig unrelated = config();
        unrelated.setGameDifficulty(CMapDifficulty.INSANE);
        unrelated.getPlayer(0).setAIDifficulty(AIDifficulty.NEWBIE);
        set(menu, "currentMapConfig", unrelated);
        call(menu, "bindCampaignDifficulty");
        equal(3, items.getMenuItemCount(), "empty FDF receives exactly three entries");
        String[] labels = localized ? new String[] { "Easy localized", "Normal localized", "Hard localized" }
                : new String[] { "容易", "普通", "困难" };
        equal(labels[1], title.getText(), "default title is normal for both supported frame shapes");
        equal(false, items.isVisible(), "binding keeps root-level popup closed");
        equal("Template description", description.getText(), "binding preserves the existing FDF description");
        List<GlueTextButtonFrame> rows = new ArrayList<>();
        java.util.ListIterator<UIFrame> iterator = items.getChildIterator();
        while (iterator.hasPrevious()) rows.add(0, (GlueTextButtonFrame) iterator.previous());
        equal(3, rows.size(), "setItems creates clickable rows");
        for (int i = 0; i < CHOICES.length; i++) {
            equal(labels[i], items.getMenuItem(i).getText(), "entry uses localized label or fallback");
            popup.onClick(Input.Buttons.LEFT);
            equal(true, items.isVisible(), "click opens menu");
            rows.get(i).onClick(Input.Buttons.LEFT);
            equal(CHOICES[i], get(menu, "selectedCampaignDifficulty"), "row selects the corresponding game difficulty");
            equal(labels[i], title.getText(), "row updates actual title text");
            equal(false, items.isVisible(), "selection closes root-level popup");
            equal(CMapDifficulty.INSANE, unrelated.getGameDifficulty(), "campaign selection does not mutate another map");
            equal(AIDifficulty.NEWBIE, unrelated.getPlayer(0).getAIDifficulty(), "campaign difficulty is separate from AI difficulty");
        }
        items.doClick(Input.Buttons.LEFT, -1);
        items.doClick(Input.Buttons.LEFT, 3);
        equal(CMapDifficulty.HARD, get(menu, "selectedCampaignDifficulty"), "invalid indexes cannot select INSANE");
        popup.onClick(Input.Buttons.LEFT);
        call(menu, "closeCampaignDifficultyMenu");
        call(menu, "closeCampaignDifficultyMenu");
        equal(false, items.isVisible(), "transition cleanup closes popup idempotently");
        popup.onClick(Input.Buttons.LEFT);
        menu.startMap((String) null);
        equal(false, items.isVisible(), "rejected startMap also closes root-level popup");
        equal(null, get(menu, "beginGameInformation"), "rejected start never queues a map");
    }

    private static void restartAndSaveRoundTrip(Path saveDirectory) throws Exception {
        MenuUI menu = allocate(MenuUI.class);
        CRaceManager previousRaces = WarsmashConstants.RACE_MANAGER;
        WarsmashConstants.RACE_MANAGER = new CRaceManager();
        WarsmashConstants.RACE_MANAGER.build();
        SaveGameManager saves = new SaveGameManager(saveDirectory);
        Method capture = WorldSnapshotCapture.class.getDeclaredMethod("captureMapConfig", War3MapViewer.class,
                SaveSnapshot.MapConfigState.class);
        capture.setAccessible(true);
        try {
            for (CMapDifficulty difficulty : CHOICES) {
                War3MapConfig active = config();
                active.setGameDifficulty(difficulty);
                set(menu, "currentMapConfig", active);
                call(menu, "rememberStartedMap", String.class, "Maps/Campaign/Test.w3x");
                equal(difficulty, get(menu, "lastGameDifficulty"), "launch remembers actual config difficulty");
                set(menu, "selectedCampaignDifficulty", CMapDifficulty.INSANE);
                War3MapConfig restart = config();
                set(menu, "currentMapConfig", restart);
                call(menu, "restoreRestartDifficulty", String.class, "Maps/Campaign/Test.w3x");
                equal(difficulty, restart.getGameDifficulty(), "same-map restart keeps launched difficulty, independent of selector");
                War3MapConfig other = config();
                set(menu, "currentMapConfig", other);
                call(menu, "restoreRestartDifficulty", String.class, "Maps/Other.w3x");
                equal(CMapDifficulty.NORMAL, other.getGameDifficulty(), "another map does not inherit campaign difficulty");

                War3MapViewer viewer = allocate(War3MapViewer.class);
                set(viewer, "mapConfig", active);
                set(viewer, "localPlayerIndex", 2);
                SaveSnapshot snapshot = new SaveSnapshot();
                snapshot.header.mapPath = "Maps/Campaign/Test.w3x";
                snapshot.header.mapSha256 = "a".repeat(64);
                capture.invoke(null, viewer, snapshot.mapConfig);
                equal(true, snapshot.mapConfig.valid, "capture marks map setup valid");
                equal(difficulty.ordinal(), snapshot.mapConfig.gameDifficulty, "capture stores actual game difficulty");
                saves.save(difficulty.name(), snapshot);
                SaveSnapshot restored = saves.load(difficulty.name());
                equal(difficulty.ordinal(), restored.mapConfig.gameDifficulty, "difficulty survives WSM container round trip");
                set(menu, "currentMapConfig", config());
                call(menu, "applySavedMapConfig", SaveSnapshot.MapConfigState.class, restored.mapConfig);
                War3MapConfig loaded = (War3MapConfig) get(menu, "currentMapConfig");
                equal(difficulty, loaded.getGameDifficulty(), "saved difficulty overrides map defaults and selector");
                call(menu, "rememberStartedMap", String.class, snapshot.header.mapPath);
                set(menu, "currentMapConfig", config());
                call(menu, "restoreRestartDifficulty", String.class, snapshot.header.mapPath);
                equal(difficulty, ((War3MapConfig) get(menu, "currentMapConfig")).getGameDifficulty(),
                        "restart after loading a save retains saved difficulty");
            }
            // Use the production JSON reader, including constructor defaults for missing fields.
            Method jsonFactory = SaveGameManager.class.getDeclaredMethod("json");
            jsonFactory.setAccessible(true);
            Json json = (Json) jsonFactory.invoke(null);
            SaveSnapshot old = json.fromJson(SaveSnapshot.class, "{\"mapConfig\":{\"valid\":true}}");
            equal(CMapDifficulty.NORMAL.ordinal(), old.mapConfig.gameDifficulty, "legacy lobby JSON defaults to NORMAL, not EASY (zero)");
            War3MapConfig loaded = config();
            loaded.setGameDifficulty(CMapDifficulty.HARD);
            set(menu, "currentMapConfig", loaded);
            call(menu, "applySavedMapConfig", SaveSnapshot.MapConfigState.class, old.mapConfig);
            equal(CMapDifficulty.NORMAL, loaded.getGameDifficulty(), "old save overrides previous hard session");
            equal(CMapDifficulty.NORMAL.ordinal(), json.fromJson(SaveSnapshot.class, "{}").mapConfig.gameDifficulty,
                    "old saves without mapConfig also default to normal");
            for (int invalid : new int[] { -1, 99 }) {
                old.mapConfig.gameDifficulty = invalid;
                call(menu, "applySavedMapConfig", SaveSnapshot.MapConfigState.class, old.mapConfig);
                equal(CMapDifficulty.NORMAL, loaded.getGameDifficulty(), "invalid stored difficulty safely falls back to normal");
            }
            War3MapViewer viewer = allocate(War3MapViewer.class);
            loaded.setGameDifficulty(null);
            set(viewer, "mapConfig", loaded);
            capture.invoke(null, viewer, old.mapConfig);
            equal(CMapDifficulty.NORMAL.ordinal(), old.mapConfig.gameDifficulty, "nullable old config captures normal difficulty");
        }
        finally { WarsmashConstants.RACE_MANAGER = previousRaces; }
    }

    private static void optionsDisplay() throws Exception {
        GameUI root = root(true);
        SimpleFrame panel = new SimpleFrame("OptionsPanel", null);
        NoLayoutText value = new NoLayoutText("DifficultyValue");
        panel.add(value);
        OptionsPanelController options = new OptionsPanelController(root, null, panel, null,
                OptionsPanelController.ESC, null);
        set(options, "optionsPanel", panel);
        War3MapViewer viewer = allocate(War3MapViewer.class);
        SimpleScene scene = allocate(SimpleScene.class);
        set(scene, "viewer", viewer);
        set(root, "uiScene", scene);
        War3MapConfig config = config();
        set(viewer, "mapConfig", config);
        for (CMapDifficulty difficulty : CHOICES) {
            config.setGameDifficulty(difficulty);
            call(options, "refreshDifficultyLabel");
            equal(root.getTemplates().getDecoratedString(difficulty.name()), value.getText(),
                    "options show actual map difficulty, including on subsequent opens");
        }
        set(root, "uiScene", null);
        call(options, "refreshDifficultyLabel");
        equal("Normal localized", value.getText(), "no active map falls back to normal");
    }

    private static void launchWiring(Path root) throws Exception {
        // Asset-free tests cannot run main() or open an MPQ; guard the real callback's ordering as well.
        String source = Files.readString(root.resolve("core/src/com/etheller/warsmash/viewer5/handlers/w3x/ui/MenuUI.java"));
        String mission = source.substring(source.indexOf("missionSelectMenuUI.addButton(mission.getHeader()"),
                source.indexOf("this.campaignRootMenuUI.addButton(campaign.getHeader()"));
        int load = mission.indexOf("loadAndCacheMapConfigs(mission.getMapFilename())");
        int injection = mission.indexOf("currentMapConfig.setGameDifficulty(MenuUI.this.selectedCampaignDifficulty)");
        int launch = mission.indexOf("beginGameInformation = new BeginGameInformation()");
        check(load >= 0 && injection > load && launch > injection, "mission injects selection after config load and before launch");
        check(mission.substring(load, injection).contains("return;"), "failed mission config load exits before injecting or launching");
        check(source.contains("selectedCampaignDifficulty = CMapDifficulty.NORMAL;"), "real menu starts with NORMAL");
        String start = source.substring(source.indexOf("public void startMap(final String mapFilename, final"),
                source.indexOf("private boolean isMapPathResolvable"));
        check(start.contains("applySavedMapConfig(savedConfig)") && start.contains("restoreRestartDifficulty(mapFilename)"),
                "public startMap wires saved configuration and restart preservation");
        check(start.contains("this.currentMapConfig.setGameDifficulty(CMapDifficulty.NORMAL)"),
                "legacy saves without valid lobby data do not inherit last-session difficulty");
        String internal = source.substring(source.indexOf("private void internalStartMap("), source.indexOf("private static String getStringWithWTS"));
        check(internal.indexOf("rememberStartedMap(mapFilename)") < internal.indexOf("new War3MapViewer"),
                "all map entry points remember difficulty before creating viewer");
        String back = source.substring(source.indexOf("this.campaignBackButton.setOnClick"), source.indexOf("final Element campaignIndex"));
        String choose = source.substring(source.indexOf("this.campaignRootMenuUI.addButton(campaign.getHeader()"), source.indexOf("this.confirmDialog ="));
        check(back.contains("closeCampaignDifficultyMenu()") && choose.contains("closeCampaignDifficultyMenu()"),
                "campaign back and mission-page transitions close root popup");
    }

    private static GameUI root(boolean localized) throws Exception {
        GameUI root = allocate(GameUI.class);
        Viewport viewport = new Viewport() {
            @Override public void update(int width, int height, boolean centerCamera) { }
        };
        viewport.setWorldSize(800, 600);
        set(root, "viewport", viewport);
        set(root, "renderBounds", new Rectangle(0, 0, 800, 600));
        set(root, "glyphLayout", new GlyphLayout());
        set(root, "fontParam", new FreeTypeFontParameter());
        set(root, "font", font());
        FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
        if (localized) {
            templates.addDecoratedString("EASY", "Easy localized");
            templates.addDecoratedString("NORMAL", "Normal localized");
            templates.addDecoratedString("HARD", "Hard localized");
            templates.addDecoratedString("DIFFICULTY_TEXT", "Choose campaign difficulty");
        }
        set(root, "templates", templates);
        set(root, "nameToFrame", new HashMap<String, UIFrame>());
        return root;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, UIFrame> frames(GameUI root) throws Exception {
        return (Map<String, UIFrame>) get(root, "nameToFrame");
    }

    private static War3MapConfig config() { return new War3MapConfig(WarsmashConstants.MAX_PLAYERS); }

    private static BitmapFont font() {
        BitmapFont.BitmapFontData data = new BitmapFont.BitmapFontData() {
            @Override public void setGlyphRegion(BitmapFont.Glyph glyph, TextureRegion region) { }
        };
        data.lineHeight = 14;
        data.capHeight = 10;
        data.down = -14;
        data.spaceXadvance = 5;
        for (int c = 32; c < 127; c++) {
            BitmapFont.Glyph glyph = new BitmapFont.Glyph();
            glyph.id = c;
            glyph.width = c == 32 ? 0 : 6;
            glyph.height = c == 32 ? 0 : 10;
            glyph.xadvance = c == 32 ? 5 : 7;
            data.setGlyph(c, glyph);
        }
        return new BitmapFont(data, new TextureRegion(), false);
    }

    private static final class NoLayoutText extends StringFrame {
        NoLayoutText(String name) { super(name, null, Color.WHITE, TextJustify.LEFT, TextJustify.TOP, null, "", null, null); }
        @Override public void positionBounds(GameUI root, Viewport viewport) { }
    }

    private static void installNoContextGraphics() {
        // StringFrame eagerly creates an unused debug ShapeRenderer. No window/context is opened.
        GdxNativesLoader.load();
        Gdx.app = (Application) Proxy.newProxyInstance(Application.class.getClassLoader(), new Class<?>[] { Application.class },
                (p, m, a) -> m.getName().equals("getType") ? Application.ApplicationType.Desktop : defaultValue(m.getReturnType()));
        Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(), new Class<?>[] { Graphics.class },
                (p, m, a) -> defaultValue(m.getReturnType()));
        GL20 gl = (GL20) Proxy.newProxyInstance(GL20.class.getClassLoader(), new Class<?>[] { GL20.class }, (p, m, a) -> {
            String name = m.getName();
            if (name.startsWith("glDraw")) throw new AssertionError("Regression tests must not draw");
            if (name.equals("glGetShaderiv")) ((IntBuffer) a[2]).put(0, 1);
            if (name.equals("glGetProgramiv")) ((IntBuffer) a[2]).put(0, ((Integer) a[1]) == GL20.GL_LINK_STATUS ? 1 : 0);
            if (name.startsWith("glCreate") || name.equals("glGenBuffer")) return 1;
            return defaultValue(m.getReturnType());
        });
        Gdx.gl = gl;
        Gdx.gl20 = gl;
    }

    private static Object defaultValue(Class<?> type) {
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0f;
        return null;
    }

    private static <T> T allocate(Class<T> type) throws Exception {
        Class<?> unsafe = Class.forName("sun.misc.Unsafe");
        Field instance = unsafe.getDeclaredField("theUnsafe");
        instance.setAccessible(true);
        return type.cast(unsafe.getMethod("allocateInstance", Class.class).invoke(instance.get(null), type));
    }

    private static Field field(Object target, String name) throws Exception {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try { Field field = type.getDeclaredField(name); field.setAccessible(true); return field; }
            catch (NoSuchFieldException next) { }
        }
        throw new NoSuchFieldException(name);
    }

    private static void set(Object target, String name, Object value) throws Exception { field(target, name).set(target, value); }
    private static Object get(Object target, String name) throws Exception { return field(target, name).get(target); }
    private static void call(Object target, String name) throws Exception {
        Method method = target.getClass().getDeclaredMethod(name);
        method.setAccessible(true);
        method.invoke(target);
    }
    private static void call(Object target, String name, Class<?> argumentType, Object value) throws Exception {
        Method method = target.getClass().getDeclaredMethod(name, argumentType);
        method.setAccessible(true);
        method.invoke(target, value);
    }
    private static void check(boolean condition, String message) { equal(true, condition, message); }
    private static void equal(Object expected, Object actual, String message) {
        checks++;
        if (!Objects.equals(expected, actual)) throw new AssertionError(message + ": expected=" + expected + ", actual=" + actual);
    }
}
