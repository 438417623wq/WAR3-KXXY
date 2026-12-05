package com.etheller.warsmash;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.etheller.warsmash.datasources.CascDataSourceDescriptor;
import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.CompoundDataSourceDescriptor;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.DataSourceDescriptor;
import com.etheller.warsmash.datasources.FolderDataSourceDescriptor;
import com.etheller.warsmash.datasources.MpqDataSourceDescriptor;
import com.etheller.warsmash.datasources.SubdirDataSource;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.jass.Jass2;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.parsers.jass.Jass2.RootFrameListener;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.util.WarsmashUtils;
import com.etheller.warsmash.viewer5.Model;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.RenderBatch;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.TextureMapper;
import com.etheller.warsmash.viewer5.handlers.ModelHandler;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraPreset;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraRates;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MeleeUI;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.toggle.MeleeToggleUI;
import com.etheller.warsmash.input.touch.TouchTarget;

public class WarsmashGdxMapScreen implements InputProcessor, Screen, TouchTarget {
	public static final boolean ENABLE_AUDIO = true;
	private final War3MapViewer viewer;
	private final Rectangle tempRect = new Rectangle();
	/** Scratch for the touch scheme's world/screen conversions, which never run inside another conversion. */
	private final com.badlogic.gdx.math.Vector3 tempWorld = new com.badlogic.gdx.math.Vector3();
	private final com.badlogic.gdx.math.Vector2 tempScreen = new com.badlogic.gdx.math.Vector2();

	// libGDX stuff
	private OrthographicCamera uiCamera;
	private SpriteBatch batch;
	private ExtendViewport uiViewport;
	private GlyphLayout glyphLayout;

	private Texture solidGreenTexture;

	private ShapeRenderer shapeRenderer;

	private MdxModel timeIndicator;

	private Scene uiScene;
	private WarsmashUI meleeUI;
	/** Concrete base UI, kept for diagnostics and for menu wiring that the interface hides. */
	private MeleeUI meleeUIBase;
	private boolean diagEscMenuOpened;
	private int diagFramesSinceEscMenu;
	private boolean diagQuestOpened;
	private boolean diagDestructableDestroyed;
	private boolean diagSaveRoundTrip;
	private boolean diagSavePanel;
	private static final int DIAG_SAVE_PANEL_TICK=Integer.getInteger("warsmash.diag.openSavePanelAtTick",-1);
	private static final int DIAG_SAVE_TICK=Integer.getInteger("warsmash.diag.saveRoundTripAtTick",-1);
	private static final int DIAG_DESTROY_TICK = Integer.getInteger("warsmash.diag.destroyAtTick", -1);
	private static final int DIAG_QUEST_TICK = Integer.getInteger("warsmash.diag.openQuestDialogAtTick", -1);
	private static final int DIAG_ESC_MENU_TICK = Integer.getInteger("warsmash.diag.openEscMenuAtTick", -1);

	private Music currentMusic;
	private final WarsmashGdxMultiScreenGame screenManager;
	private final WarsmashGdxMenuScreen menuScreen;
	private final CPlayerUnitOrderListener uiOrderListener;
	private CommonEnvironment commonEnv;
	private com.etheller.warsmash.util.ScenarioProbe scenarioProbe;

	public WarsmashGdxMapScreen(final War3MapViewer mapViewer, final WarsmashGdxMultiScreenGame screenManager,
			final WarsmashGdxMenuScreen menuScreen, final CPlayerUnitOrderListener uiOrderListener) {
		this.viewer = mapViewer;
		this.screenManager = screenManager;
		this.menuScreen = menuScreen;
		this.uiOrderListener = uiOrderListener;
	}

	/** Diagnostic accessor used by the runtime state probe. */
	public War3MapViewer getViewer() {
		return this.viewer;
	}

	/*
	 * (non-Javadoc)
	 *
	 * @see com.badlogic.gdx.ApplicationAdapter#create()
	 */
	@Override
	public void show() {

		final ByteBuffer tempByteBuffer = ByteBuffer.allocateDirect(4);
		tempByteBuffer.order(ByteOrder.LITTLE_ENDIAN);
		final IntBuffer temp = tempByteBuffer.asIntBuffer();

		Gdx.gl30.glGenVertexArrays(1, temp);
		WarsmashGdxGame.VAO = temp.get(0);

		Gdx.gl30.glBindVertexArray(WarsmashGdxGame.VAO);

		final String renderer = Gdx.gl.glGetString(GL20.GL_RENDERER);
		System.err.println("Renderer: " + renderer);

		final Element cameraData = this.viewer.miscData.get("Camera");
		Element cameraListenerData = this.viewer.miscData.get("Listener");
		if (cameraListenerData == null) {
			cameraListenerData = new Element("Listener", new DataTable(null));
		}
		final CameraPreset[] cameraPresets = new CameraPreset[6];
		for (int i = 0; i < cameraPresets.length; i++) {
			cameraPresets[i] = new CameraPreset(cameraData.getFieldFloatValue("AOA", i),
					cameraData.getFieldFloatValue("FOV", i), cameraData.getFieldFloatValue("Rotation", i),
					cameraData.getFieldFloatValue("Rotation", i + cameraPresets.length),
					cameraData.getFieldFloatValue("Rotation", i + (cameraPresets.length * 2)),
					cameraData.getFieldFloatValue("Distance", i), cameraData.getFieldFloatValue("FarZ", i),
					cameraData.getFieldFloatValue("NearZ", i), cameraData.getFieldFloatValue("Height", i),
					cameraListenerData.getFieldFloatValue("ListenerDistance", i),
					cameraListenerData.getFieldFloatValue("ListenerAOA", i));
		}

		System.out.println("Loaded");
		Gdx.gl30.glClearColor(0.0f, 0.0f, 0.0f, 1); // TODO remove white background
		Gdx.gl30.glEnable(GL30.GL_SCISSOR_TEST);

		final Scene portraitScene = this.viewer.addSimpleScene();
		this.uiScene = this.viewer.addSimpleScene();
		this.uiScene.alpha = true;
		if (ENABLE_AUDIO) {
			this.uiScene.enableAudio();
		}

//		this.mainModel = (MdxModel) this.viewer.load("UI\\Glues\\MainMenu\\MainMenu3D_exp\\MainMenu3D_exp.mdx",

		// libGDX stuff
		final int width = Gdx.graphics.getWidth();
		final int height = Gdx.graphics.getHeight();

		this.glyphLayout = new GlyphLayout();

		// Constructs a new OrthographicCamera, using the given viewport width and
		// height
		// Height is multiplied by aspect ratio.
		this.uiCamera = new OrthographicCamera();
		int aspect3By4Width;
		int aspect3By4Height;
		if (width < ((height * 4) / 3)) {
			aspect3By4Width = width;
			aspect3By4Height = (width * 3) / 4;
		}
		else {
			aspect3By4Width = (height * 4) / 3;
			aspect3By4Height = height;
		}
		this.uiViewport = new ExtendViewport(aspect3By4Width, aspect3By4Height, this.uiCamera);
		this.uiViewport.update(width, height);

		this.uiCamera.position.set(this.uiViewport.getMinWorldWidth() / 2, this.uiViewport.getMinWorldHeight() / 2, 0);
		this.uiCamera.update();

		this.batch = new SpriteBatch();

//		this.consoleUITexture = new Texture(new DataSourceFileHandle(this.viewer.dataSource, "AlphaUi.png"));

		this.solidGreenTexture = ImageUtils.getAnyExtensionTexture(this.viewer.dataSource,
				"ReplaceableTextures\\TeamColor\\TeamColor06.blp");

		Gdx.input.setInputProcessor(this);

		this.shapeRenderer = new ShapeRenderer();

		final Element cameraRatesElement = this.viewer.miscData.get("CameraRates");
		final CameraRates cameraRates = new CameraRates(cameraRatesElement.getFieldFloatValue("AOA"),
				cameraRatesElement.getFieldFloatValue("FOV"), cameraRatesElement.getFieldFloatValue("Rotation"),
				cameraRatesElement.getFieldFloatValue("Distance"), cameraRatesElement.getFieldFloatValue("Forward"),
				cameraRatesElement.getFieldFloatValue("Strafe"));
		final MeleeUI baseMeleeUI = new MeleeUI(this.viewer.mapMpq, this.uiViewport, this.uiScene, portraitScene,
				cameraPresets, cameraRates, this.viewer, new RootFrameListener() {
					@Override
					public void onCreate(final GameUI rootFrame) {
						WarsmashGdxMapScreen.this.viewer.setGameUI(rootFrame);
					}
				}, this.uiOrderListener, new Runnable() {
					@Override
					public void run() {
						WarsmashGdxMapScreen.this.returnToMenu();
					}
				}, new Runnable() {
					@Override
					public void run() {
						WarsmashGdxMapScreen.this.restartMap();
					}
				});
		final MeleeToggleUI toggleUI = new MeleeToggleUI(baseMeleeUI, Arrays.asList(baseMeleeUI));
		this.meleeUI = toggleUI;
		this.meleeUIBase = baseMeleeUI;
		baseMeleeUI.setSaveActions(this::saveGame, this::loadGame, this::createSaveManager);
		this.viewer.getCommandErrorListener().setDelegate(this.meleeUI);
		final ModelInstance libgdxContentInstance = new LibGDXContentLayerModel(null, this.viewer, "",
				this.viewer.mapPathSolver, "").addInstance();
		libgdxContentInstance.setLocation(0f, 0f, -0.5f);
		libgdxContentInstance.setScene(this.uiScene);
		this.meleeUI.main();
		toggleUI.setCurrentUI(0);

		updateUIScene();

		resize(width, height);

		try {
			this.viewer.loadAfterUI();
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
		this.commonEnv = Jass2.loadCommon(this.viewer.mapMpq, this.uiViewport, this.uiScene, this.viewer, this.meleeUI,
				WarsmashConstants.JASS_FILE_LIST);
		// Warcraft III binds the World-Editor generated globals (gg_unit_*, gg_dest_*, gg_item_*) to the preplaced
		// objects after the script's globals block has been evaluated and before main() runs. Campaign scripts
		// reference those variables everywhere, so without this they are all null and the first cinematic crashes.
		this.viewer.bindPreplacedObjectGlobals(this.commonEnv.getGlobalScope());
		this.commonEnv.main();
		this.mapInitialized = true;
		final com.etheller.warsmash.save.SaveSnapshot pendingSave=this.menuScreen.takePendingSave();
		if(pendingSave!=null) {
			// main() only queues its threads; the script has not created the world yet. Restoring right
			// here would clear those threads before they ever ran, which silently drops every trigger
			// registration the map performs during setup and leaves a loaded game inert. Park the
			// snapshot and apply it after the first simulation tick instead.
			this.pendingSaveRestore=pendingSave;
		}
		com.etheller.warsmash.util.MapCompatReport.stage("MAIN_INITIALIZED");
		if (this.scenarioProbe == null) {
			this.scenarioProbe = com.etheller.warsmash.util.ScenarioProbe.loadIfEnabled(this.viewer.simulation,
					this.commonEnv.getGlobalScope(), this.menuScreen.getLastLoadedMapPath());
		}
		Gdx.app.log("War3Native", "MAP_READY");
		if (Gdx.app.getType() == com.badlogic.gdx.Application.ApplicationType.Android
				&& Boolean.getBoolean("warsmash.diag.heap")) {
			try {
				Class<?> debug = Class.forName("android.os.Debug");
				String heap = Gdx.files.local("diag/map-ready.hprof").file().getAbsolutePath();
				Gdx.files.local("diag").mkdirs();
				debug.getMethod("dumpHprofData",String.class).invoke(null,heap);
				Gdx.app.log("War3Native","HEAP_DUMP_READY "+heap);
			} catch (Exception e) { Gdx.app.error("War3Diag","Heap dump failed",e); }
		}
	}

	public static DataSource parseDataSources(final DataTable warsmashIni) {
		final Element dataSourcesConfig = warsmashIni.get("DataSources");
		final List<DataSourceDescriptor> dataSourcesList = new ArrayList<>();
		final List<String> allCascPrefixes = new ArrayList<>();
		for (int i = 0; i < dataSourcesConfig.size(); i++) {
			final String type = dataSourcesConfig.getField("Type" + (i < 10 ? "0" : "") + i);
			final String path = dataSourcesConfig.getField("Path" + (i < 10 ? "0" : "") + i);
			switch (type) {
			case "Folder": {
				dataSourcesList.add(new FolderDataSourceDescriptor(path));
				break;
			}
			case "MPQ": {
				dataSourcesList.add(new MpqDataSourceDescriptor(path));
				break;
			}
			case "CASC": {
				final String prefixes = dataSourcesConfig.getField("Prefixes" + (i < 10 ? "0" : "") + i);
				final List<String> parsedPrefixes = Arrays.asList(prefixes.split(","));
				allCascPrefixes.addAll(parsedPrefixes);
				dataSourcesList.add(new CascDataSourceDescriptor(path, parsedPrefixes));
				break;
			}
			case "":
				continue;
			default:
				throw new RuntimeException("Unknown data source type: " + type);
			}
		}
		final DataSource baseCompoundDataSource = new CompoundDataSourceDescriptor(dataSourcesList).createDataSource();

		final List<DataSource> subdirDataSourcesList = new ArrayList<>();
//		Collections.reverse(allCascPrefixes);
		for (final String prefix : allCascPrefixes) {
			subdirDataSourcesList.add(new SubdirDataSource(baseCompoundDataSource, prefix + "\\"));
		}
		subdirDataSourcesList.add(baseCompoundDataSource);
		return new CompoundDataSource(subdirDataSourcesList);
	}

	private void updateUIScene() {
		this.tempRect.x = this.uiViewport.getScreenX();
		this.tempRect.y = this.uiViewport.getScreenY();
		this.tempRect.width = this.uiViewport.getScreenWidth();
		this.tempRect.height = this.uiViewport.getScreenHeight();
		this.uiScene.camera.viewport(this.tempRect);
		final float worldWidth = this.uiViewport.getWorldWidth();
		final float worldHeight = this.uiViewport.getWorldHeight();
		final float xScale = worldWidth / this.uiViewport.getMinWorldWidth();
		final float yScale = worldHeight / this.uiViewport.getMinWorldHeight();
		final float uiSceneWidth = 0.8f * xScale;
		final float uiSceneHeight = 0.6f * yScale;
		final float uiSceneX = ((0.8f - uiSceneWidth) / 2);
		final float uiSceneY = ((0.6f - uiSceneHeight) / 2);
		this.uiScene.camera.ortho(uiSceneX, uiSceneWidth + uiSceneX, uiSceneY, uiSceneHeight + uiSceneY, -1024f, 1024);
	}

	private final com.etheller.warsmash.util.FrameDiagnostics frameDiagnostics = new com.etheller.warsmash.util.FrameDiagnostics();
	private int androidFrameCount;

	@Override
	public void render(final float delta) {
		this.frameDiagnostics.begin(this.viewer.simulation.getGameTurnTick());
		this.uiCamera.update();
		Gdx.gl30.glEnable(GL30.GL_SCISSOR_TEST);
		final float deltaTime = Gdx.graphics.getDeltaTime();
		Gdx.gl30.glBindVertexArray(WarsmashGdxGame.VAO);
		this.meleeUI.update(deltaTime);
		if ((DIAG_ESC_MENU_TICK >= 0) && !this.diagEscMenuOpened
				&& (this.viewer.simulation.getGameTurnTick() >= DIAG_ESC_MENU_TICK)) {
			this.diagEscMenuOpened = true;
			this.meleeUIBase.openEscMenu();
			if (Boolean.getBoolean("warsmash.diag.openOptionsPanel")) {
				this.meleeUIBase.openOptionsPanel();
			}
			Gdx.app.log("War3Diag", "ESC_MENU_OPENED tick=" + this.viewer.simulation.getGameTurnTick());
		}
		if(DIAG_SAVE_PANEL_TICK>=0&&!this.diagSavePanel&&this.viewer.simulation.getGameTurnTick()>=DIAG_SAVE_PANEL_TICK) {
			this.diagSavePanel=true;this.diagEscMenuOpened=true;this.meleeUIBase.openSaveLoadDialog(true);
		}
		if(DIAG_SAVE_TICK>=0&&!this.diagSaveRoundTrip&&this.viewer.simulation.getGameTurnTick()>=DIAG_SAVE_TICK) {
			this.diagSaveRoundTrip=true;
			saveGame("r3-diagnostic");
			if(Boolean.getBoolean("warsmash.diag.saveReloadViaMenu")) {
				System.clearProperty("warsmash.diag.saveRoundTripAtTick");
				Gdx.app.postRunnable(()->{this.menuScreen.onReturnFromGame();this.screenManager.setScreen(this.menuScreen);dispose();this.menuScreen.loadSavedGame("r3-diagnostic");});
			}else loadGame("r3-diagnostic");
			Gdx.app.log("War3Diag","SAVE_ROUNDTRIP_RETURNED tick="+this.viewer.simulation.getGameTurnTick());
		}
		if (DIAG_DESTROY_TICK >= 0 && !this.diagDestructableDestroyed
				&& this.viewer.simulation.getGameTurnTick() >= DIAG_DESTROY_TICK) {
			this.diagDestructableDestroyed = true;
			final String globalName = System.getProperty("warsmash.diag.destroyGlobal", "");
			final com.etheller.interpreter.ast.value.JassValue handle = this.commonEnv.getGlobalScope().getGlobal(globalName);
			final com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable destructable = handle.visit(
					com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor.<com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable>getInstance());
			if (destructable == null) throw new IllegalArgumentException("Diagnostic destructable global is null: " + globalName);
			destructable.setLife(this.viewer.simulation, 0);
			Gdx.app.log("War3Diag", "DESTRUCTABLE_KILLED tick=" + this.viewer.simulation.getGameTurnTick()
					+ " global=" + globalName + " handle=" + destructable.getHandleId());
		}
		if (DIAG_QUEST_TICK >= 0 && !this.diagQuestOpened
				&& this.viewer.simulation.getGameTurnTick() >= DIAG_QUEST_TICK) {
			this.diagQuestOpened = true;
			this.meleeUIBase.openQuestDialog();
			Gdx.app.log("War3Diag", "QUEST_DIALOG_OPENED tick=" + this.viewer.simulation.getGameTurnTick()
					+ " quests=" + this.viewer.simulation.getQuests().size());
		}
		if (this.scenarioProbe == null) {
			this.viewer.updateAndRender();
		}
		else {
			try {
				this.viewer.updateAndRender();
			}
			catch (final RuntimeException failure) {
				this.scenarioProbe.runtimeFailure(failure);
				throw failure;
			}
			this.scenarioProbe.afterFrame();
		}
		// One tick has now run, so main() has registered its triggers and created the starting world;
		// only here is it safe to replace that world with the saved one.
		applyPendingSaveRestore();
		this.frameDiagnostics.end(this.viewer);
		com.etheller.warsmash.util.MapCompatReport.tick(this.viewer.simulation.getGameTurnTick());
		if (Gdx.app.getType() == com.badlogic.gdx.Application.ApplicationType.Android && ++this.androidFrameCount % 600 == 0) {
			Gdx.app.log("War3Native", "MAP_RUNNING frames=" + this.androidFrameCount
					+ " tick=" + this.viewer.simulation.getGameTurnTick()
					+ " units=" + this.viewer.simulation.getUnits().size()
					+ " fps=" + Gdx.graphics.getFramesPerSecond());
			if (this.androidFrameCount == 600 || this.androidFrameCount % 3600 == 0) {
				for (com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit unit : this.viewer.simulation.getUnits()) {
					if (unit.getPlayerIndex() == this.viewer.getLocalPlayerIndex() && !unit.isBuilding()) {
						com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit peer = this.viewer.getRenderPeer(unit);
						if (peer == null) { continue; }
						com.badlogic.gdx.math.Vector2 point = this.viewer.worldScene.camera.worldToScreen(new com.badlogic.gdx.math.Vector2(), new com.badlogic.gdx.math.Vector3(peer.location));
						Gdx.app.log("War3Native", "LOCAL_UNIT handle="+unit.getHandleId()+" screen="+point.x+","+point.y+" world="+unit.getX()+","+unit.getY());
					}
				}
			}
		}

		Gdx.gl30.glDisable(GL30.GL_SCISSOR_TEST);

		Gdx.gl30.glDisable(GL30.GL_CULL_FACE);

		this.viewer.webGL.useShaderProgram(null);

		Gdx.gl30.glActiveTexture(GL30.GL_TEXTURE0);

		// Diagnostic: capture the esc menu after it has been laid out for a few frames,
		// then exit. Tick-based snapshots cannot be used because the menu pauses the
		// simulation, which freezes the tick counter.
		if ((this.diagEscMenuOpened && Boolean.getBoolean("warsmash.diag.escMenuScreenshot"))
				|| (this.diagQuestOpened && Boolean.getBoolean("warsmash.diag.questScreenshot"))) {
			this.diagFramesSinceEscMenu++;
			if (this.diagFramesSinceEscMenu == 4) {
				try {
					final com.badlogic.gdx.graphics.Pixmap image = com.badlogic.gdx.utils.ScreenUtils
							.getFrameBufferPixmap(0, 0, Gdx.graphics.getBackBufferWidth(),
									Gdx.graphics.getBackBufferHeight());
					try {
						com.badlogic.gdx.graphics.PixmapIO.writePNG(Gdx.files.local(this.diagQuestOpened ? "diag/maps/quests.png" : "diag/maps/escmenu.png"), image, -1, true);
						boolean allBlack=true;
						for(int y=0;y<image.getHeight()&&allBlack;y++)for(int x=0;x<image.getWidth();x++) {
							if((image.getPixel(x,y)>>>8)!=0){allBlack=false;break;}
						}
						if(allBlack)Gdx.app.error("War3Diag","SCREENSHOT_ALL_BLACK");
					}
					finally {
						image.dispose();
					}
					Gdx.app.log("War3Diag", this.diagQuestOpened ? "QUEST_DIALOG_SCREENSHOT_SAVED" : "ESC_MENU_SCREENSHOT_SAVED");
				}
				catch (final Exception e) {
					Gdx.app.error("War3Diag", "Esc menu screenshot failed", e);
				}
				Gdx.app.exit();
			}
		}
	}

	private void renderLibGDXContent() {
		this.frameDiagnostics.mark("beforeUI");

		Gdx.gl30.glClear(GL30.GL_DEPTH_BUFFER_BIT);
		Gdx.gl30.glDisable(GL30.GL_SCISSOR_TEST);

		Gdx.gl30.glDisable(GL30.GL_CULL_FACE);

		this.viewer.webGL.useShaderProgram(null);

		Gdx.gl30.glActiveTexture(GL30.GL_TEXTURE0);

		this.viewer.getCineFilter().render(this.batch, this.viewer.mapMpq, this.viewer.simulation.getGameTurnTick());
		this.frameDiagnostics.mark("afterCineFilter");
		this.uiViewport.apply();
		this.batch.setColor(1, 1, 1, 1);
		this.batch.setProjectionMatrix(this.uiCamera.combined);
		this.batch.begin();
		this.meleeUI.render(this.batch, this.glyphLayout);
		this.batch.end();
		this.frameDiagnostics.mark("afterUI");

		Gdx.gl30.glEnable(GL30.GL_SCISSOR_TEST);
		Gdx.gl30.glBindVertexArray(WarsmashGdxGame.VAO);
	}

	private boolean mapInitialized;
	private String saveMapHash;
	private com.etheller.warsmash.save.SaveSnapshot pendingSaveRestore;

	/**
	 * Applies a snapshot that was waiting for the map script to finish its setup pass.
	 *
	 * <p>{@code main()} only queues threads, so the world a save replaces does not exist until the
	 * simulation has ticked once. Running the restore after that tick keeps everything {@code main()}
	 * registered -- trigger events above all -- while still replacing units, timers and quests with
	 * the saved ones.</p>
	 */
	private void applyPendingSaveRestore() {
		final com.etheller.warsmash.save.SaveSnapshot pendingSave = this.pendingSaveRestore;
		if (pendingSave == null) {
			return;
		}
		this.pendingSaveRestore = null;
		this.diagSaveRoundTrip = true;
		// preRestoreUnits proves main() actually ran: a non-zero count means its setup pass created the
		// starting world (and registered triggers) before the snapshot replaced it.
		Gdx.app.log("War3Save", "LOAD_SEQUENCE preRestoreUnits=" + this.viewer.simulation.getUnits().size()
				+ " preRestoreQuests=" + this.viewer.simulation.getQuests().size()
				+ " tick=" + this.viewer.simulation.getGameTurnTick());
		com.etheller.warsmash.save.WorldSnapshotRestore.restore(pendingSave, this.viewer,
				this.meleeUI.getCameraManager());
		this.meleeUIBase.endCinematicScene();
		this.meleeUIBase.showInterface(true, 0);
		this.meleeUIBase.enableUserControl(true);
		this.viewer.getCineFilter().display(false, this.viewer.simulation.getGameTurnTick());
		Gdx.app.log("War3Save", "LOAD_OK units=" + pendingSave.units.size() + " items=" + pendingSave.items.size()
				+ " quests=" + pendingSave.quests.size() + " warning=" + pendingSave.header.warning);
	}

	public void saveGame(final String name) {
		if(!this.mapInitialized)throw new IllegalStateException("地图尚未初始化完成，无法保存");
		if(this.meleeUIBase.isCinematicActive() || this.viewer.getCineFilter().isDisplaying()
				&& this.viewer.getCineFilter().colorAt(this.viewer.simulation.getGameTurnTick())[3]>0f)
			throw new IllegalStateException("过场动画中无法保存");
		// A map always declares several USER slots even for single player, so the slot controllers say
		// nothing about multiplayer. Only a real network session (session token / remote host) blocks saves.
		if(this.menuScreen.isMultiplayerSession())throw new IllegalStateException("多人模式无法保存");
		try {
			final String path=this.menuScreen.getLastLoadedMapPath();
			if(path==null)throw new IllegalStateException("无法确定当前地图路径");
			if(this.saveMapHash==null)this.saveMapHash=com.etheller.warsmash.save.WorldSnapshotCapture.mapHash(this.viewer.dataSource,path);
			final com.etheller.warsmash.save.SaveSnapshot snapshot=com.etheller.warsmash.save.WorldSnapshotCapture.capture(this.viewer,this.meleeUI.getCameraManager(),path,this.saveMapHash);
			snapshot.header.gameMode=this.menuScreen.getLastGameMode();
			final long bytes=this.menuScreen.createSaveManager().save(name,snapshot);
			Gdx.app.log("War3Save","SAVE_OK name="+name+" bytes="+bytes+" units="+snapshot.units.size()+" items="+snapshot.items.size()+" quests="+snapshot.quests.size()+" globals="+snapshot.globals.size());
		}catch(java.io.IOException failure){throw new IllegalStateException("保存失败："+failure.getMessage(),failure);}
	}
	/**
	 * In-game load. Validates the save first, then rebuilds the map through the same clean pipeline the
	 * restart button uses, which also makes loading a save from a different map work in-game.
	 */
	public void loadGame(final String name) {
		final com.etheller.warsmash.save.SaveSnapshot snapshot;
		try {
			snapshot=this.menuScreen.createSaveManager().load(name);
			final String hash=com.etheller.warsmash.save.WorldSnapshotCapture.mapHash(this.viewer.dataSource,snapshot.header.mapPath);
			if(!hash.equalsIgnoreCase(snapshot.header.mapSha256))throw new IllegalStateException("地图 SHA-256 与存档不一致");
		}catch(java.io.IOException failure){throw new IllegalStateException("读取失败："+failure.getMessage(),failure);}
		this.meleeUIBase.closeSaveLoadDialog();
		Gdx.app.postRunnable(() -> {
			if(this.disposed)return;
			this.menuScreen.onReturnFromGame();
			this.screenManager.setScreen(this.menuScreen);
			dispose();
			Gdx.app.log("War3Save","LOAD_REBUILD name="+name+" map="+snapshot.header.mapPath);
			this.menuScreen.loadSavedGame(name);
		});
	}

	public com.etheller.warsmash.save.SaveGameManager createSaveManager() {
		return this.menuScreen.createSaveManager();
	}

	public void returnToMenu() {
		Gdx.app.postRunnable(() -> {
			if (this.disposed) return;
			this.menuScreen.onReturnFromGame();
			this.screenManager.setScreen(this.menuScreen);
			dispose();
			Gdx.app.log("War3Lifecycle","MAP_DISPOSED_RETURNED_TO_MENU");
			com.etheller.warsmash.util.LifecycleProbe.returnedToMenu();
		});
	}

	/**
	 * Full restart: dispose this screen (textures, audio, JASS instances) and reload the
	 * same map through the menu's loading pipeline so all state starts from scratch.
	 */
	public void restartMap() {
		final String path = this.menuScreen.getLastLoadedMapPath();
		if (path == null) {
			Gdx.app.log("War3Lifecycle", "MAP_RESTART_SKIPPED_NO_PATH");
			return;
		}
		Gdx.app.postRunnable(() -> {
			if (this.disposed) return;
			this.menuScreen.onReturnFromGame();
			this.screenManager.setScreen(this.menuScreen);
			dispose();
			Gdx.app.log("War3Lifecycle", "MAP_DISPOSED_FOR_RESTART " + path);
			this.menuScreen.startMap(path);
		});
	}

	private boolean disposed;
	@Override
	public void dispose() {
		if (this.disposed) return;
		this.disposed = true;
		if (this.scenarioProbe != null) this.scenarioProbe.dispose();
		this.frameDiagnostics.dispose();
		this.meleeUI.dispose(); // Owns the GameUI; do not release shared font pool twice.
		this.batch.dispose();
		this.viewer.dispose();
	}

	@Override
	public void resize(final int width, final int height) {
//		super.resize(width, height);

		this.uiViewport.update(width, height);
		this.uiCamera.position.set(this.uiViewport.getMinWorldWidth() / 2, this.uiViewport.getMinWorldHeight() / 2, 0);

		this.meleeUI.resize(width, height);
		updateUIScene();

	}

	@Override
	public boolean keyDown(final int keycode) {
		if ((keycode == Input.Keys.B) && Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT)) {
			Gdx.input.setCursorCatched(!Gdx.input.isCursorCatched());
		}
		if (keycode == Input.Keys.ENTER) {
			if (Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT)) {
				WarsmashUtils.toggleFullScreen();
				return true;
			}
		}
		this.meleeUI.keyDown(keycode);
		return true;
	}

	@Override
	public boolean keyUp(final int keycode) {
		this.meleeUI.keyUp(keycode);
		return true;
	}

	@Override
	public boolean keyTyped(final char character) {
		return this.meleeUIBase.saveLoadKeyTyped(character);
	}

	@Override
	public boolean touchDown(final int screenX, final int screenY, final int pointer, final int button) {
		final float worldScreenY = this.viewer.canvas.getHeight() - screenY;
		if (System.getProperty("warsmash.diag.touch") != null) {
			com.badlogic.gdx.Gdx.app.log("War3RtsOverlay", "ENGINE down " + screenX + "," + screenY + " button="
					+ button + " ui=" + this.uiViewport.getWorldWidth() + "x" + this.uiViewport.getWorldHeight()
					+ " screen=" + this.uiViewport.getScreenWidth() + "x" + this.uiViewport.getScreenHeight()
					+ " at " + this.uiViewport.getScreenX() + "," + this.uiViewport.getScreenY());
		}

		if (this.meleeUI.touchDown(screenX, screenY, worldScreenY, button)) {
			return false;
		}
		return false;
	}

	@Override
	public boolean touchUp(final int screenX, final int screenY, final int pointer, final int button) {
		final float worldScreenY = this.viewer.canvas.getHeight() - screenY;

		if (this.meleeUI.touchUp(screenX, screenY, worldScreenY, button)) {
			return false;
		}
		return false;
	}

	@Override
	public boolean touchDragged(final int screenX, final int screenY, final int pointer) {
		final float worldScreenY = this.viewer.canvas.getHeight() - screenY;
		if (this.meleeUI.touchDragged(screenX, screenY, worldScreenY, pointer)) {
			return false;
		}
		return false;
	}

	@Override
	public boolean mouseMoved(final int screenX, final int screenY) {
		final float worldScreenY = this.viewer.canvas.getHeight() - screenY;
		if (this.meleeUI.mouseMoved(screenX, screenY, worldScreenY)) {
			return false;
		}
		return false;
	}

	@Override
	public boolean scrolled(final float amountX, final float amountY) {
		this.meleeUI.scrolled(amountX, amountY);
		return false;
	}

	@Override
	public boolean touchCancelled(final int screenX, final int screenY, final int pointer, final int button) {
		this.meleeUIBase.cancelPointerInteraction();
		return true;
	}

	// ------------------------------------------------------------------
	// TouchTarget: what the RTS touch scheme asks about this screen
	// ------------------------------------------------------------------

	@Override
	public boolean isOverClickableUi(final int screenX, final int screenY) {
		return this.meleeUI.isOverClickableUi(screenX, screenY);
	}

	@Override
	public boolean isOverInventorySlot(final int screenX, final int screenY) {
		// The inventory is handled by its own frames; the touch scheme has nothing extra to do over them.
		return false;
	}

	@Override
	public boolean isOverAutocastButton(final int screenX, final int screenY) {
		return false;
	}

	@Override
	public boolean hasActiveCommand() {
		return this.meleeUI.hasActiveCommand();
	}

	@Override
	public boolean isPlacingBuilding() {
		// The building ghost belongs to the interface's own click handling, so a tap is left to place it as before.
		return false;
	}

	@Override
	public void screenToWorld(final int screenX, final int screenY, final float[] out) {
		final float worldScreenY = this.viewer.canvas.getHeight() - screenY;
		this.viewer.getClickLocation(this.tempWorld, screenX, (int) worldScreenY, false, true);
		out[0] = this.tempWorld.x;
		out[1] = this.tempWorld.y;
		out[2] = this.tempWorld.z;
	}

	@Override
	public void worldToScreen(final float[] world, final float[] out) {
		this.tempWorld.set(world[0], world[1], world[2]);
		final com.badlogic.gdx.math.Vector2 point = this.viewer.worldScene.camera.worldToScreen(
				this.tempScreen, this.tempWorld);
		out[0] = point.x;
		out[1] = point.y;
	}

	@Override
	public int touchOverlaySlotAt(final int screenX, final int screenY) {
		// This port has no native control group bar to hand a slot to.
		return -1;
	}

	@Override
	public void selectControlGroupSlot(final int slot) {
	}

	@Override
	public void assignControlGroupSlot(final int slot, final boolean add) {
	}

	@Override
	public void cancelPointerDrag() {
		this.meleeUIBase.cancelPointerInteraction();
	}

	@Override
	public void endTouchHover() {
	}

	@Override
	public boolean skipCinematic() {
		return this.meleeUIBase.skipCinematic();
	}

	private static class Message {
		private final float time;
		private final String text;

		public Message(final float time, final String text) {
			this.time = time;
			this.text = text;
		}
	}

	private class LibGDXContentLayerModelInstance extends ModelInstance {

		public LibGDXContentLayerModelInstance(final Model model) {
			super(model);
		}

		@Override
		public void updateAnimations(final float dt) {

		}

		@Override
		public void clearEmittedObjects() {

		}

		@Override
		protected void updateLights(final Scene scene2) {

		}

		@Override
		public void renderOpaque(final Matrix4 mvp) {

		}

		@Override
		public void renderTranslucent() {
			renderLibGDXContent();
		}

		@Override
		public void load() {
		}

		@Override
		protected RenderBatch getBatch(final TextureMapper textureMapper2) {
			throw new UnsupportedOperationException("NOT API");
		}

		@Override
		public void setReplaceableTexture(final int replaceableTextureId, final String replaceableTextureFile) {

		}

		@Override
		public boolean isBatched() {
			return super.isBatched();
		}

		@Override
		protected void removeLights(final Scene scene2) {
			// TODO Auto-generated method stub

		}

		@Override
		public void setReplaceableTextureHD(final int replaceableTextureId, final String replaceableTextureFile) {
			// TODO Auto-generated method stub

		}

	}

	private class LibGDXContentLayerModel extends Model {

		public LibGDXContentLayerModel(final ModelHandler handler, final ModelViewer viewer, final String extension,
				final PathSolver pathSolver, final String fetchUrl) {
			super(handler, viewer, extension, pathSolver, fetchUrl);
			this.ok = true;
		}

		@Override
		protected ModelInstance createInstance(final int type) {
			return new LibGDXContentLayerModelInstance(this);
		}

		@Override
		protected void lateLoad() {
		}

		@Override
		protected void load(final InputStream src, final Object options) {
		}

		@Override
		protected void error(final Exception e) {
		}

	}

	@Override
	public void pause() {
	}

	@Override
	public void resume() {
	}

	@Override
	public void hide() {
		this.meleeUI.gameClosed();
	}
}
