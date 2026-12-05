package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame.MenuClickListener;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame.ScrollBarChangeListener;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.util.GameSettings;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;

/**
 * Drives a vanilla Warcraft III options panel so that the in-game F10 menu and the main
 * menu share one implementation of the settings themselves.
 *
 * <p>
 * Two FDF layouts exist in the game data and they are structured differently, so this class
 * takes a {@link Schema} describing where each widget lives:
 * <ul>
 * <li>{@link Schema#ESC} — {@code EscMenuOptionsPanel} used by the in-game esc menu. The tab
 * strip and a page are mutually exclusive and there is a "previous" button.</li>
 * <li>{@link Schema#GLUE} — {@code OptionsMenu} used by the main menu. The tab buttons stay
 * on screen next to a page, and OK/Cancel live in their own bottom-right panel.</li>
 * </ul>
 *
 * <p>
 * Frames are resolved inside the panel's own subtree (never through the global name map):
 * both FDFs define frames with identical names such as {@code GameplayPanel}, and the global
 * lookup keeps only the most recently inflated one.
 *
 * <p>
 * Only widgets that are genuinely wired are left usable; anything the engine cannot honour is
 * disabled or hidden so the UI never lies about what it does. Values are edited on the live
 * {@link GameSettings} object and only pushed to the engine / persisted on OK; Cancel restores
 * the snapshot taken when the panel was opened.
 */
public class OptionsPanelController {
	/** Plain-text labels for the quality popup menus. */
	private static final String[] QUALITY_LABELS = { "低", "中", "高" };
	private static final String ON_LABEL = "开";
	private static final String OFF_LABEL = "关";

	/**
	 * Describes one concrete options panel layout: which FDF frame to inflate and the names
	 * of the widgets inside it. Names that a layout does not have are simply {@code null}.
	 */
	public static final class Schema {
		final String rootFrameName;
		/** Tab strip frame; {@code null} when the tab buttons are permanently on screen. */
		final String tabStripName;
		final String gameplayPageName;
		final String videoPageName;
		final String soundPageName;
		/** Optional "previous" button; {@code null} when the layout has none. */
		final String previousButtonName;
		final String okButtonName;
		final String cancelButtonName;

		final String soundCheckBoxName;
		final String musicCheckBoxName;
		final String ambientCheckBoxName;
		final String unitSpeechCheckBoxName;
		final String healthBarsCheckBoxName;
		final String soundVolumeSliderName;
		final String musicVolumeSliderName;
		final String mouseScrollSliderName;
		final String keyScrollSliderName;

		String particlesMenuName;
		String lightsMenuName;
		String shadowsMenuName;
		String occlusionMenuName;
		/** Read-only text frames that echo the popup values, when the layout has them. */
		String particlesValueName;
		String lightsValueName;
		String shadowsValueName;

		/** Frames that stay hidden for good (unwired rows, multiplayer-only panels). */
		String[] hiddenFrameNames = new String[0];
		/** Read-only text frames the FDF leaves blank; frame name to display value. */
		String[] staticLabelNames = new String[0];
		String[] staticLabelTexts = new String[0];

		Schema(final String rootFrameName, final String tabStripName, final String gameplayPageName,
				final String videoPageName, final String soundPageName, final String previousButtonName,
				final String okButtonName, final String cancelButtonName, final String soundCheckBoxName,
				final String musicCheckBoxName, final String ambientCheckBoxName,
				final String unitSpeechCheckBoxName, final String healthBarsCheckBoxName,
				final String soundVolumeSliderName, final String musicVolumeSliderName,
				final String mouseScrollSliderName, final String keyScrollSliderName) {
			this.rootFrameName = rootFrameName;
			this.tabStripName = tabStripName;
			this.gameplayPageName = gameplayPageName;
			this.videoPageName = videoPageName;
			this.soundPageName = soundPageName;
			this.previousButtonName = previousButtonName;
			this.okButtonName = okButtonName;
			this.cancelButtonName = cancelButtonName;
			this.soundCheckBoxName = soundCheckBoxName;
			this.musicCheckBoxName = musicCheckBoxName;
			this.ambientCheckBoxName = ambientCheckBoxName;
			this.unitSpeechCheckBoxName = unitSpeechCheckBoxName;
			this.healthBarsCheckBoxName = healthBarsCheckBoxName;
			this.soundVolumeSliderName = soundVolumeSliderName;
			this.musicVolumeSliderName = musicVolumeSliderName;
			this.mouseScrollSliderName = mouseScrollSliderName;
			this.keyScrollSliderName = keyScrollSliderName;
		}
	}

	/** In-game esc menu layout ({@code UI\FrameDef\UI\EscMenuOptionsPanel.fdf}). */
	public static final Schema ESC;
	/** Main menu layout ({@code UI\FrameDef\Glue\OptionsMenu.fdf}), matching the retail screen. */
	public static final Schema GLUE;

	static {
		final Schema esc = new Schema("EscMenuOptionsPanel", "OptionsPanel", "GameplayPanel", "VideoPanel",
				"SoundPanel", "OptionsPreviousButton", "OptionsOKButton", "OptionsCancelButton", "SoundCheckBox",
				"MusicCheckBox", "AmbientCheckBox", "UnitCheckBox", "HealthBarsCheckBox", "SoundVolumeSlider",
				"MusicVolumeSlider", "MouseScrollSlider", "KeyScrollSlider");
		esc.particlesMenuName = "EscOptionsParticlesMenu";
		esc.lightsMenuName = "EscOptionsLightsMenu";
		esc.shadowsMenuName = "EscOptionsShadowsMenu";
		esc.occlusionMenuName = "EscOptionsOcclusionMenu";
		esc.particlesValueName = "ParticlesValue";
		esc.lightsValueName = "LightsValue";
		esc.shadowsValueName = "ShadowsValue";
		esc.hiddenFrameNames = new String[] {
				// Multiplayer-only panel the 1.27 patch adds; it overlaps every page.
				"NetworkPanel", "NetworkLabel", "LatencyInfo1", "LatencyInfo2",
				"EscOptionsOcclusionMenu", "OcclusionLabel",
				// No engine backing yet.
				"MovementCheckBox", "MovementLabel", "SubtitlesCheckBox", "SubtitlesLabel", "PositionalCheckBox",
				"PositionalLabel", "EnviroCheckBox", "EnviroLabel", "TooltipsCheckBox", "TooltipsLabel",
				"InputSprocketCheckBox", "InputSprocketLabel", "GameSpeedSlider", "GameSpeedLabel", "GameSpeedValue",
				"GammaSlider", "GammaDarkLabel", "GammaBrightLabel", "GammaNotch" };
		esc.staticLabelNames = new String[] { "ResolutionValue", "ModelDetailValue", "AnimQualityValue",
				"TextureQualityValue", "SpellFilterValue", "CustomKeysValue", "ProviderValue" };
		esc.staticLabelTexts = new String[] { null /* filled with the real screen size */, "高", "高", "高", "高",
				"关", "默认" };
		ESC = esc;

		final Schema glue = new Schema("OptionsMenu", null, "GameplayPanel", "VideoPanel", "SoundPanel", null,
				"OKButton", "CancelButton", "SoundCheckBox", "MusicCheckBox", "AmbientCheckBox", "UnitCheckBox",
				"HealthBarsCheckBox", "SoundVolumeSlider", "MusicVolumeSlider", "MouseScrollSlider",
				"KeyScrollSlider");
		glue.particlesMenuName = "ParticlesMenu";
		glue.particlesValueName = null;
		// The glue video page has the same popup rows as the esc page but different frame names.
		// Leaving these null is what made 光线 / 单位阴影 render the template name instead of 开/关.
		glue.lightsMenuName = "LightsMenu";
		glue.shadowsMenuName = "ShadowsMenu";
		glue.hiddenFrameNames = new String[] {
				// Read-outs the renderer does not implement; their rows are hidden as a whole so
				// no label is left dangling next to a missing control. The 1.27 patch adds the
				// SpellFilter (魔法效果) row on top of what the extracted FDF contained.
				"ResolutionBackdrop", "ResolutionLabel", "ModelDetailBackdrop", "ModelDetailLabel",
				"AnimQualityBackdrop", "AnimQualityLabel", "TextureQualityBackdrop", "TextureQualityLabel",
				"OcclusionBackdrop", "OcclusionLabel", "SpellFilterBackdrop", "SpellFilterLabel", "GammaSlider",
				"GammaDarkLabel", "GammaBrightLabel", "GammaNotch", "GammaNotchLabel", "GammaLabel",
				// No engine backing yet.
				"MouseScrollDisableCheckBox", "MouseScrollDisableLabel", "TooltipsCheckBox", "TooltipsLabel",
				"GamePortLabel", "AutosaveReplayLabel", "AutosaveReplayCheckBox", "CustomKeysLabel",
				"CustomKeysCheckBox", "FormationToggleLabel", "FormationToggleCheckBox", "SubgroupLabel",
				"SubgroupCheckBox", "ChatSupportInfoText", "ChatSupportLabel", "ChatSupportBackdrop",
				"ProviderLabel", "ProviderBackdrop", "ProviderMenu",
				"MovementCheckBox", "MovementLabel", "SubtitlesCheckBox", "SubtitlesLabel", "PositionalCheckBox",
				"PositionalLabel", "EnviroCheckBox", "EnviroLabel" };
		glue.staticLabelNames = new String[0];
		glue.staticLabelTexts = new String[0];
		GLUE = glue;
	}

	private final GameUI rootFrame;
	private final Viewport uiViewport;
	private final AbstractUIFrame container;
	/** Invoked when the user leaves the options panel (Previous/OK/Cancel). */
	private final Runnable onClose;
	/** Supplies the sizing reference frame; {@code null} for panels that fill the screen. */
	private final UIFrame sizeReference;
	private final Schema schema;

	private boolean created;
	private UIFrame optionsPanel;
	private UIFrame tabPanel;
	private UIFrame gameplayPanel;
	private UIFrame videoPanel;
	private UIFrame soundPanel;

	private CheckBoxFrame soundCheckBox;
	private CheckBoxFrame musicCheckBox;
	private CheckBoxFrame ambientCheckBox;
	private CheckBoxFrame unitCheckBox;
	private CheckBoxFrame healthBarsCheckBox;
	private ScrollBarFrame soundVolumeSlider;
	private ScrollBarFrame musicVolumeSlider;
	private ScrollBarFrame mouseScrollSlider;
	private ScrollBarFrame keyScrollSlider;
	private PopupMenuFrame particlesMenu;
	private PopupMenuFrame lightsMenu;
	private PopupMenuFrame shadowsMenu;

	private StringFrame particlesValue;
	private StringFrame lightsValue;
	private StringFrame shadowsValue;

	// Row labels/accessories the deterministic layout needs by name. Resolved lazily
	// because the two FDF layouts name some of them differently.
	private StringFrame particlesLabel;
	private StringFrame lightsLabel;
	private StringFrame shadowsLabel;
	private StringFrame healthBarsLabel;
	private StringFrame mouseScrollLabel;
	private StringFrame mouseScrollSlowLabel;
	private StringFrame mouseScrollFastLabel;
	private StringFrame keyScrollLabel;
	private StringFrame keyScrollSlowLabel;
	private StringFrame keyScrollFastLabel;
	private StringFrame soundVolumeLabel;
	private StringFrame soundVolumeLowLabel;
	private StringFrame soundVolumeHighLabel;
	private StringFrame musicVolumeLabel;
	private StringFrame musicVolumeLowLabel;
	private StringFrame musicVolumeHighLabel;
	private StringFrame ambientLabel;
	private StringFrame unitLabel;
	private StringFrame gridHotkeysLabel;
	private StringFrame touchToolbarLabel;
	private StringFrame showFpsLabel;

	private GameSettings.Snapshot editSnapshot;
	/** Frames explicitly hidden by the schema; never shown again. */
	private final java.util.Set<UIFrame> forceHidden = new java.util.HashSet<>();
	/** Guards against control callbacks firing while we programmatically set values. */
	private boolean syncing;
	/** Page currently displayed; {@link Page#TABS} means "just the tab list". */
	private Page currentPage = Page.TABS;

	public OptionsPanelController(final GameUI rootFrame, final Viewport uiViewport,
			final AbstractUIFrame container, final UIFrame sizeReference, final Schema schema,
			final Runnable onClose) {
		this.rootFrame = rootFrame;
		this.uiViewport = uiViewport;
		this.container = container;
		this.sizeReference = sizeReference;
		this.schema = schema;
		this.onClose = onClose;
	}

	public UIFrame getPanel() {
		return this.optionsPanel;
	}

	public boolean isVisible() {
		return this.created && this.optionsPanel.isVisible();
	}

	/** True while the panel shows the tab list instead of a page. */
	public boolean isOnTabList() {
		return this.currentPage == Page.TABS;
	}

	/** Builds the frames once; cheap no-op afterwards. */
	public void ensureCreated() {
		if (this.created) {
			return;
		}
		this.optionsPanel = this.rootFrame.createFrame(this.schema.rootFrameName, this.container, 0, 0);
		this.optionsPanel.setVisible(false);
		// createFrame only instantiates and names the frame; it must be added to the parent's
		// child list explicitly or it will never render. GameUI.createFrame already does this
		// when the owner is the root, so only add it when it is still missing.
		addIfAbsent(this.container, this.optionsPanel);

		this.tabPanel = this.schema.tabStripName == null ? null : find(this.schema.tabStripName);
		this.gameplayPanel = find(this.schema.gameplayPageName);
		this.videoPanel = find(this.schema.videoPageName);
		this.soundPanel = find(this.schema.soundPageName);
		hideAllPages();

		bindTabs();
		bindButtons();
		bindSoundPage();
		bindVideoPage();
		bindGameplayPage();

		final java.util.List<String> missing = new java.util.ArrayList<>();
		for (final String name : this.schema.hiddenFrameNames) {
			if (!hidePermanently(name)) {
				missing.add(name);
			}
		}
		if (!missing.isEmpty()) {
			// Reported rather than silently ignored: a renamed/missing frame means a widget the
			// schema expects to suppress may still be on screen.
			com.badlogic.gdx.Gdx.app.log("War3UI", "OPTIONS_HIDDEN_NOT_FOUND " + missing);
		}
		fillStaticValueLabels();
		composePages();

		this.created = true;
	}

	/**
	 * Resolves a frame by name inside this panel's subtree only.
	 *
	 * <p>
	 * The global {@code GameUI} name map cannot be used here: the esc-menu and glue-menu FDFs
	 * both define frames named {@code GameplayPanel}, {@code SoundCheckBox} and so on, so a
	 * global lookup would silently return the other layout's widget.
	 */
	private UIFrame find(final String name) {
		if (name == null) {
			return null;
		}
		if (this.optionsPanel != null) {
			return findInTree(this.optionsPanel, name);
		}
		return this.rootFrame.getFrameByName(name, 0);
	}

	private static UIFrame findInTree(final UIFrame frame, final String name) {
		if (name.equals(frame.getName())) {
			return frame;
		}
		if (frame instanceof AbstractUIFrame) {
			final java.util.ListIterator<UIFrame> iterator = ((AbstractUIFrame) frame).getChildIterator();
			while (iterator.hasPrevious()) {
				final UIFrame found = findInTree(iterator.previous(), name);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}

	private static void addIfAbsent(final AbstractUIFrame parent, final UIFrame child) {
		final java.util.ListIterator<UIFrame> iterator = parent.getChildIterator();
		while (iterator.hasPrevious()) {
			if (iterator.previous() == child) {
				return;
			}
		}
		parent.add(child);
	}

	private void bindTabs() {
		final GlueTextButtonFrame gameplayButton = (GlueTextButtonFrame) find("GameplayButton");
		final GlueTextButtonFrame videoButton = (GlueTextButtonFrame) find("VideoButton");
		final GlueTextButtonFrame soundButton = (GlueTextButtonFrame) find("SoundButton");

		if (gameplayButton != null) {
			gameplayButton.setOnClick(new Runnable() {
				@Override
				public void run() {
					showPage(Page.GAMEPLAY);
				}
			});
		}
		if (videoButton != null) {
			videoButton.setOnClick(new Runnable() {
				@Override
				public void run() {
					showPage(Page.VIDEO);
				}
			});
		}
		if (soundButton != null) {
			soundButton.setOnClick(new Runnable() {
				@Override
				public void run() {
					showPage(Page.SOUND);
				}
			});
		}
	}

	private void bindButtons() {
		final GlueTextButtonFrame okButton = (GlueTextButtonFrame) find(this.schema.okButtonName);
		final GlueTextButtonFrame cancelButton = (GlueTextButtonFrame) find(this.schema.cancelButtonName);
		if (okButton != null) {
			okButton.setOnClick(new Runnable() {
				@Override
				public void run() {
					commit();
				}
			});
		}
		if (cancelButton != null) {
			cancelButton.setOnClick(new Runnable() {
				@Override
				public void run() {
					cancel();
				}
			});
		}
		if (this.schema.previousButtonName != null) {
			final GlueTextButtonFrame previousButton = (GlueTextButtonFrame) find(this.schema.previousButtonName);
			if (previousButton != null) {
				previousButton.setOnClick(new Runnable() {
					@Override
					public void run() {
						// Leaving via Previous behaves like Cancel in the original game.
						cancel();
					}
				});
			}
		}
	}

	private void bindSoundPage() {
		this.soundCheckBox = (CheckBoxFrame) find(this.schema.soundCheckBoxName);
		this.musicCheckBox = (CheckBoxFrame) find(this.schema.musicCheckBoxName);
		this.ambientCheckBox = (CheckBoxFrame) find(this.schema.ambientCheckBoxName);
		this.unitCheckBox = (CheckBoxFrame) find(this.schema.unitSpeechCheckBoxName);
		this.soundVolumeSlider = (ScrollBarFrame) find(this.schema.soundVolumeSliderName);
		this.musicVolumeSlider = (ScrollBarFrame) find(this.schema.musicVolumeSliderName);
		this.soundVolumeLabel = stringFrame("SoundVolumeLabel");
		this.soundVolumeLowLabel = stringFrame("SoundVolumeLowLabel");
		this.soundVolumeHighLabel = stringFrame("SoundVolumeHighLabel");
		this.musicVolumeLabel = stringFrame("MusicVolumeLabel");
		this.musicVolumeLowLabel = stringFrame("MusicVolumeLowLabel");
		this.musicVolumeHighLabel = stringFrame("MusicVolumeHighLabel");
		this.ambientLabel = stringFrame("AmbientLabel");
		this.unitLabel = stringFrame("UnitLabel");

		if (this.soundCheckBox != null) {
			this.soundCheckBox.setOnClick(new Runnable() {
				@Override
				public void run() {
					if (!OptionsPanelController.this.syncing) {
						GameSettings.get().enableSound = OptionsPanelController.this.soundCheckBox.isChecked();
					}
				}
			});
		}
		if (this.musicCheckBox != null) {
			this.musicCheckBox.setOnClick(new Runnable() {
				@Override
				public void run() {
					if (!OptionsPanelController.this.syncing) {
						GameSettings.get().enableMusic = OptionsPanelController.this.musicCheckBox.isChecked();
					}
				}
			});
		}
		if (this.ambientCheckBox != null) {
			this.ambientCheckBox.setOnClick(new Runnable() {
				@Override
				public void run() {
					if (!OptionsPanelController.this.syncing) {
						// "环境音效" toggles the ambient soundscape.
						GameSettings.get().enableAmbientSound = OptionsPanelController.this.ambientCheckBox
								.isChecked();
					}
				}
			});
		}
		if (this.unitCheckBox != null) {
			this.unitCheckBox.setOnClick(new Runnable() {
				@Override
				public void run() {
					if (!OptionsPanelController.this.syncing) {
						GameSettings.get().enableUnitSpeech = OptionsPanelController.this.unitCheckBox.isChecked();
					}
				}
			});
		}
		if (this.soundVolumeSlider != null) {
			this.soundVolumeSlider.setChangeListener(new ScrollBarChangeListener() {
				@Override
				public void onChange(final GameUI gameUI, final Viewport viewport, final int percent) {
					if (!OptionsPanelController.this.syncing) {
						GameSettings.get().sfxVolume = percent / 100f;
					}
				}
			});
		}
		if (this.musicVolumeSlider != null) {
			this.musicVolumeSlider.setChangeListener(new ScrollBarChangeListener() {
				@Override
				public void onChange(final GameUI gameUI, final Viewport viewport, final int percent) {
					if (!OptionsPanelController.this.syncing) {
						GameSettings.get().musicVolume = percent / 100f;
					}
				}
			});
		}
	}

	private void bindVideoPage() {
		this.particlesMenu = (PopupMenuFrame) find(this.schema.particlesMenuName);
		this.particlesValue = (StringFrame) find(this.schema.particlesValueName);
		this.lightsMenu = (PopupMenuFrame) find(this.schema.lightsMenuName);
		this.shadowsMenu = (PopupMenuFrame) find(this.schema.shadowsMenuName);
		this.lightsValue = (StringFrame) find(this.schema.lightsValueName);
		this.shadowsValue = (StringFrame) find(this.schema.shadowsValueName);
		this.particlesLabel = stringFrame("ParticlesLabel");
		this.lightsLabel = stringFrame("LightsLabel");
		this.shadowsLabel = stringFrame("ShadowsLabel");

		if (this.particlesMenu != null) {
			this.particlesMenu.setMenuClickListener(new MenuClickListener() {
				@Override
				public void onClick(final int button, final int menuItemIndex) {
					if (OptionsPanelController.this.syncing) {
						return;
					}
					GameSettings.get().particleDetail = menuItemIndex;
					refreshQualityLabels();
				}
			});
		}
		// 光线 is a three-item list in both FDFs (LOW/MEDIUM/HIGH). It used to be read as a
		// two-state switch, so picking 低 switched lighting on and picking 中/高 switched it
		// off: the popup and the engine disagreed with each other.
		if (this.lightsMenu != null) {
			this.lightsMenu.setMenuClickListener(new MenuClickListener() {
				@Override
				public void onClick(final int button, final int menuItemIndex) {
					if (OptionsPanelController.this.syncing) {
						return;
					}
					final GameSettings settings = GameSettings.get();
					settings.lightQuality = Math.max(0, Math.min(2, menuItemIndex));
					settings.enableLighting = settings.lightQuality > 0;
					refreshQualityLabels();
				}
			});
		}
		// 单位阴影 is OFF/ON in that order, so item 1 means on. The old mapping was inverted.
		if (this.shadowsMenu != null) {
			this.shadowsMenu.setMenuClickListener(new MenuClickListener() {
				@Override
				public void onClick(final int button, final int menuItemIndex) {
					if (OptionsPanelController.this.syncing) {
						return;
					}
					GameSettings.get().enableDynamicShadows = menuItemIndex == 1;
					refreshQualityLabels();
				}
			});
		}
		// "显示 FPS": the 1.27 video page has no such row, so one is built from the page's own
		// checkbox template. The deterministic layout places it, so no anchor is needed here.
		this.showFpsRow = addPanelCheckBox(this.videoPanel, "显示 FPS（帧率）");
		this.showFpsRow.checkBox.setOnClick(() -> {
			if (!this.syncing) {
				GameSettings.get().showFps = this.showFpsRow.checkBox.isChecked();
			}
		});
	}

	private CustomRow gridHotkeysRow;
	private CustomRow touchToolbarRow;
	private CustomRow showFpsRow;

	/** A checkbox row this class creates itself, with the label that belongs to it. */
	private static final class CustomRow {
		final CheckBoxFrame checkBox;
		final StringFrame label;

		CustomRow(final CheckBoxFrame checkBox, final StringFrame label) {
			this.checkBox = checkBox;
			this.label = label;
		}
	}

	private CustomRow addGameplayCheckBox(final String labelText) {
		return addPanelCheckBox(this.gameplayPanel, labelText);
	}

	/**
	 * Adds a checkbox row to one of the three pages.
	 *
	 * <p>
	 * The 1.27 FDFs do not contain a row for every option the engine can honour (FPS overlay and
	 * the touch toolbar are the examples), so the extra rows are built from the template the
	 * current layout already uses. Position is assigned by {@link #layoutPageRows()}, never from
	 * the FDF anchor chain, so a hidden neighbour cannot drag the row out of place.
	 */
	private CustomRow addPanelCheckBox(final UIFrame page, final String labelText) {
		final CheckBoxFrame checkbox = (CheckBoxFrame) this.rootFrame.createFrameScoped(checkBoxTemplate(), page);
		((AbstractUIFrame) page).add(checkbox);
		final StringFrame label = (StringFrame) this.rootFrame.createFrameScoped(infoTextTemplate(), page);
		((AbstractUIFrame) page).add(label);
		this.rootFrame.setText(label, labelText);
		return new CustomRow(checkbox, label);
	}

	private String checkBoxTemplate() {
		return this.schema == ESC ? "EscMenuCheckBoxTemplate" : "StandardCheckBoxTemplate";
	}

	private String infoTextTemplate() {
		return this.schema == ESC ? "EscMenuInfoTextTemplate" : "StandardInfoTextTemplate";
	}

	private StringFrame stringFrame(final String name) {
		final UIFrame frame = find(name);
		return frame instanceof StringFrame ? (StringFrame) frame : null;
	}

	private void bindGameplayPage() {
		this.mouseScrollSlider = (ScrollBarFrame) find(this.schema.mouseScrollSliderName);
		this.keyScrollSlider = (ScrollBarFrame) find(this.schema.keyScrollSliderName);
		this.mouseScrollLabel = stringFrame("MouseScrollLabel");
		this.mouseScrollSlowLabel = stringFrame("MouseScrollSlowLabel");
		this.mouseScrollFastLabel = stringFrame("MouseScrollFastLabel");
		this.keyScrollLabel = stringFrame("KeyScrollLabel");
		this.keyScrollSlowLabel = stringFrame("KeyScrollSlowLabel");
		this.keyScrollFastLabel = stringFrame("KeyScrollFastLabel");
		this.healthBarsLabel = stringFrame("HealthBarsLabel");

		final ScrollBarChangeListener scrollListener = new ScrollBarChangeListener() {
			@Override
			public void onChange(final GameUI gameUI, final Viewport viewport, final int percent) {
				if (!OptionsPanelController.this.syncing) {
					// 0..100 UI units -> 0.25x .. 2.5x camera pan speed.
					GameSettings.get().cameraScrollSpeed = 0.25f + ((percent / 100f) * 2.25f);
				}
			}
		};
		if (this.mouseScrollSlider != null) {
			this.mouseScrollSlider.setChangeListener(scrollListener);
		}
		if (this.keyScrollSlider != null) {
			this.keyScrollSlider.setChangeListener(scrollListener);
		}

		final UIFrame healthBarsFrame = find(this.schema.healthBarsCheckBoxName);
		if (healthBarsFrame instanceof CheckBoxFrame) {
			this.healthBarsCheckBox = (CheckBoxFrame) healthBarsFrame;
			this.healthBarsCheckBox.setOnClick(new Runnable() {
				@Override
				public void run() {
					if (!OptionsPanelController.this.syncing) {
						GameSettings.get().alwaysShowHealthBars = OptionsPanelController.this.healthBarsCheckBox
								.isChecked();
					}
				}
			});
		}

		this.gridHotkeysRow = addGameplayCheckBox("格状热键（QWER / ASDF / ZXCV）");
		this.gridHotkeysRow.checkBox.setOnClick(() -> {
			if (!this.syncing) {
				GameSettings.get().hotkeyMode = this.gridHotkeysRow.checkBox.isChecked() ? 1 : 0;
			}
		});
		if (com.badlogic.gdx.Gdx.app.getType() == com.badlogic.gdx.Application.ApplicationType.Android) {
			this.touchToolbarRow = addGameplayCheckBox("显示触控工具栏");
			this.touchToolbarRow.checkBox.setOnClick(() -> {
				if (!this.syncing) {
					GameSettings.get().showTouchToolbar = this.touchToolbarRow.checkBox.isChecked();
				}
			});
		}

		if (Boolean.getBoolean("warsmash.diag.dumpOptionsFrames")) {
			dumpChildren(this.schema.gameplayPageName, this.gameplayPanel);
			dumpChildren(this.schema.soundPageName, this.soundPanel);
			dumpChildren(this.schema.videoPageName, this.videoPanel);
		}
	}

	// ------------------------------------------------------------------
	// deterministic page layout
	// ------------------------------------------------------------------

	/**
	 * Composes and lays out all three pages.
	 *
	 * <p>
	 * The 1.27 FDFs chain every row to the row above it. Rows this port cannot honour (read-only
	 * values, the multiplayer panel, toggles without an engine backing) are hidden — and a hidden
	 * row leaves its gap behind, so the remaining controls drift apart and the page looks broken.
	 * Instead of patching each layout, every visible row is re-anchored to the panel's top-left at
	 * an explicit offset computed here. Sizes are derived from the panel so the same code works
	 * for the small in-game esc panel and the full-screen main-menu panel.
	 */
	private void layoutPageRows() {
		if (this.optionsPanel == null) {
			return;
		}
		layoutGameplayRows();
		layoutVideoRows();
		layoutSoundRows();
	}

	private float panelLeft() {
		return this.optionsPanel.getFramePointX(FramePoint.LEFT);
	}

	private float panelTop() {
		return this.optionsPanel.getFramePointY(FramePoint.TOP);
	}

	private float panelWidth() {
		return this.optionsPanel.getFramePointX(FramePoint.RIGHT) - panelLeft();
	}

	private float panelHeight() {
		return panelTop() - this.optionsPanel.getFramePointY(FramePoint.BOTTOM);
	}

	private float contentLeft() {
		// The 1.27 FDFs indent page rows by 0.025-0.035 (normalised to the 1440x1080 viewport),
		// which lands right on the backdrop's border and clips the first glyph. 0.045 of the
		// panel width clears the art in both layouts.
		return panelWidth() * 0.045f;
	}

	/**
	 * First row's offset below the panel top: measured from the page title, so the two layouts
	 * (title at 0.03 in the esc menu, 0.085 in the main menu) both get their own correct start.
	 */
	private float contentTop(final UIFrame title) {
		if (title instanceof AbstractRenderableFrame) {
			final com.badlogic.gdx.math.Rectangle bounds = ((AbstractRenderableFrame) title).getRenderBounds();
			if (bounds.height > 0) {
				return (panelTop() - bounds.y) + (panelHeight() * 0.045f);
			}
		}
		return panelHeight() * 0.14f;
	}

	private float rowGap() {
		return panelHeight() * 0.028f;
	}

	private float labelGap() {
		return panelHeight() * 0.007f;
	}

	/** Places a frame's top-left at an offset from the panel's top-left; returns its height. */
	private float place(final UIFrame frame, final float x, final float y) {
		if (frame == null) {
			return 0;
		}
		final AbstractRenderableFrame renderable = (AbstractRenderableFrame) frame;
		renderable.clearFramePointAssignments();
		renderable.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.optionsPanel, FramePoint.TOPLEFT, x, -y));
		renderable.positionBounds(this.rootFrame, this.uiViewport);
		return renderable.getRenderBounds().height;
	}

	private float frameWidth(final UIFrame frame) {
		return frame == null ? 0 : ((AbstractRenderableFrame) frame).getRenderBounds().width;
	}

	private float frameHeight(final UIFrame frame) {
		return frame == null ? 0 : ((AbstractRenderableFrame) frame).getRenderBounds().height;
	}

	/** Walks up until the frame is a direct child of {@code page}, so wrappers move with the row. */
	private UIFrame rowContainer(final UIFrame page, final UIFrame frame) {
		if ((page == null) || (frame == null)) {
			return frame;
		}
		UIFrame current = frame;
		while ((current.getParent() != null) && (current.getParent() != page)) {
			current = current.getParent();
		}
		return current;
	}

	/**
	 * Hides every direct child of the page that is not part of the composed layout. Kept frames are
	 * the row controls plus their labels and the page title.
	 */
	private void composePage(final UIFrame page, final UIFrame... keep) {
		if (page == null) {
			return;
		}
		final java.util.Set<UIFrame> keepSet = new java.util.HashSet<>();
		for (final UIFrame frame : keep) {
			if (frame != null) {
				// Rows are sometimes wrapped in a backdrop container in the glue layout; hiding
				// the wrapper would hide the row we just kept.
				keepSet.add(rowContainer(page, frame));
			}
		}
		final java.util.ListIterator<UIFrame> iterator = ((AbstractUIFrame) page).getChildIterator();
		while (iterator.hasPrevious()) {
			final UIFrame child = iterator.previous();
			if (!keepSet.contains(child)) {
				this.forceHidden.add(child);
			}
		}
	}

	private float maxWidth(final UIFrame... frames) {
		float max = 0;
		for (final UIFrame frame : frames) {
			max = Math.max(max, frameWidth(frame));
		}
		return max;
	}

	/**
	 * Sets a row control's width, clamped to the space the panel actually has.
	 *
	 * <p>
	 * The FDF gives each backdrop of the same column a slightly different width (the three
	 * dropdowns on the video page differ by up to 0.02), so a page looks ragged when every row
	 * keeps its own size. Every control in a column is widened to the widest one instead.
	 */
	private float setControlWidth(final UIFrame frame, final float width) {
		if ((frame == null) || (width <= 0)) {
			return 0;
		}
		final float clamped = Math.min(width, panelWidth() - contentLeft() - (panelWidth() * 0.06f));
		frame.setWidth(clamped);
		return clamped;
	}

	/** 标签 + 滑条：标签一行，滑条与“慢/快”端点一行。 */
	private float rowSlider(final float x, final float y, final float sliderLeft, final float sliderWidth,
			final StringFrame label, final ScrollBarFrame slider, final StringFrame low, final StringFrame high) {
		float cursor = y;
		if (label != null) {
			cursor += place(label, x, cursor) + labelGap();
		}
		if (slider == null) {
			return cursor + rowGap();
		}
		setControlWidth(slider, sliderWidth);
		final float lowHeight = place(low, x, cursor);
		final float sliderHeight = place(slider, x + sliderLeft, cursor);
		if (low != null) {
			place(low, x, cursor + Math.max(0f, (sliderHeight - lowHeight) * 0.5f));
		}
		if (high != null) {
			final float highHeight = frameHeight(high);
			place(high, x + sliderLeft + frameWidth(slider) + labelGap(),
					cursor + Math.max(0f, (sliderHeight - highHeight) * 0.5f));
		}
		return cursor + sliderHeight + rowGap();
	}

	/** 勾选框 + 右侧标签，二者垂直居中对齐。 */
	private float rowCheckBox(final float x, final float y, final CheckBoxFrame box, final StringFrame label) {
		if (box == null) {
			return y;
		}
		final float boxHeight = place(box, x, y);
		if (label != null) {
			final float labelHeight = place(label, x + frameWidth(box) + labelGap() * 1.5f, y);
			place(label, x + frameWidth(box) + labelGap() * 1.5f,
					y + Math.max(0f, (boxHeight - labelHeight) * 0.5f));
		}
		return y + Math.max(boxHeight, 26f) + rowGap() * 0.7f;
	}

	/**
	 * 标签 + 下拉框。下拉框在 Glue 版里包在 backdrop 里，所以移动的是整行容器。
	 *
	 * <p>
	 * {@code labelColumn}/{@code controlWidth} come from the page-wide column measurement, so all
	 * dropdowns on a page share one left edge and one width.
	 */
	private float rowPopup(final float x, final float y, final float labelColumn, final float controlWidth,
			final StringFrame label, final UIFrame container) {
		float controlHeight = frameHeight(container);
		if (container != null) {
			setControlWidth(container, controlWidth);
			controlHeight = place(container, x + labelColumn, y);
		}
		float labelHeight = 0;
		if (label != null) {
			labelHeight = place(label, x, y + Math.max(0f, (controlHeight - frameHeight(label)) * 0.5f));
		}
		return y + Math.max(controlHeight, labelHeight) + rowGap();
	}

	private void layoutGameplayRows() {
		final float x = contentLeft();
		float y = contentTop(pageTitle("GameplayOptionsTitle", "GameplayTitleText"));
		final float labelColumn = Math.max(frameWidth(this.mouseScrollSlowLabel), frameWidth(this.keyScrollSlowLabel))
				+ labelGap();
		final float sliderWidth = maxWidth(this.mouseScrollSlider, this.keyScrollSlider);
		y = rowSlider(x, y, labelColumn, sliderWidth, this.mouseScrollLabel, this.mouseScrollSlider,
				this.mouseScrollSlowLabel, this.mouseScrollFastLabel);
		y = rowSlider(x, y, labelColumn, sliderWidth, this.keyScrollLabel, this.keyScrollSlider,
				this.keyScrollSlowLabel, this.keyScrollFastLabel);
		y = rowCheckBox(x, y, this.healthBarsCheckBox, this.healthBarsLabel);
		if (this.gridHotkeysRow != null) {
			y = rowCheckBox(x, y, this.gridHotkeysRow.checkBox, this.gridHotkeysRow.label);
		}
		if (this.touchToolbarRow != null) {
			rowCheckBox(x, y, this.touchToolbarRow.checkBox, this.touchToolbarRow.label);
		}
	}

	private void layoutVideoRows() {
		final float x = contentLeft();
		float y = contentTop(pageTitle("VideoOptionsTitle", "VideoTitleText"));
		final UIFrame particlesBox = rowContainer(this.videoPanel, this.particlesMenu);
		final UIFrame lightsBox = rowContainer(this.videoPanel, this.lightsMenu);
		final UIFrame shadowsBox = rowContainer(this.videoPanel, this.shadowsMenu);
		final float labelColumn = maxWidth(this.particlesLabel, this.lightsLabel, this.shadowsLabel)
				+ (labelGap() * 2f);
		final float controlWidth = maxWidth(particlesBox, lightsBox, shadowsBox);
		y = rowPopup(x, y, labelColumn, controlWidth, this.particlesLabel, particlesBox);
		y = rowPopup(x, y, labelColumn, controlWidth, this.lightsLabel, lightsBox);
		y = rowPopup(x, y, labelColumn, controlWidth, this.shadowsLabel, shadowsBox);
		if (this.showFpsRow != null) {
			rowCheckBox(x, y, this.showFpsRow.checkBox, this.showFpsRow.label);
		}
	}

	private void layoutSoundRows() {
		final float x = contentLeft();
		float y = contentTop(pageTitle("SoundOptionsTitle", "SoundTitleText"));
		final float labelColumn = Math.max(frameWidth(this.soundVolumeLowLabel),
				frameWidth(this.musicVolumeLowLabel)) + labelGap();
		final float sliderWidth = maxWidth(this.soundVolumeSlider, this.musicVolumeSlider);
		y = rowCheckSlider(x, y, labelColumn, sliderWidth, this.soundCheckBox, this.soundVolumeLabel,
				this.soundVolumeSlider, this.soundVolumeLowLabel, this.soundVolumeHighLabel);
		y = rowCheckSlider(x, y, labelColumn, sliderWidth, this.musicCheckBox, this.musicVolumeLabel,
				this.musicVolumeSlider, this.musicVolumeLowLabel, this.musicVolumeHighLabel);
		y = rowCheckBox(x, y, this.ambientCheckBox, this.ambientLabel);
		rowCheckBox(x, y, this.unitCheckBox, this.unitLabel);
	}

	/** 声音页的一行：勾选框 + 标签，下一行是滑条与端点。 */
	private float rowCheckSlider(final float x, final float y, final float sliderLeft, final float sliderWidth,
			final CheckBoxFrame box, final StringFrame label, final ScrollBarFrame slider, final StringFrame low,
			final StringFrame high) {
		if (box == null) {
			return y;
		}
		float cursor = y;
		final float boxHeight = place(box, x, cursor);
		if (label != null) {
			final float labelHeight = place(label, x + frameWidth(box) + labelGap() * 1.5f, cursor);
			place(label, x + frameWidth(box) + labelGap() * 1.5f,
					cursor + Math.max(0f, (boxHeight - labelHeight) * 0.5f));
		}
		cursor += Math.max(boxHeight, 26f) + labelGap();
		if (slider != null) {
			setControlWidth(slider, sliderWidth);
			final float lowHeight = place(low, x, cursor);
			final float sliderHeight = place(slider, x + sliderLeft, cursor);
			if (low != null) {
				place(low, x, cursor + Math.max(0f, (sliderHeight - lowHeight) * 0.5f));
			}
			if (high != null) {
				final float highHeight = frameHeight(high);
				place(high, x + sliderLeft + frameWidth(slider) + labelGap(),
						cursor + Math.max(0f, (sliderHeight - highHeight) * 0.5f));
			}
			cursor += sliderHeight;
		}
		return cursor + rowGap();
	}

	/** Picks the page title from whichever layout is active. */
	private UIFrame pageTitle(final String glueName, final String escName) {
		final UIFrame glue = find(glueName);
		return glue != null ? glue : find(escName);
	}

	/** Composes pages once, after every row has been bound. */
	private void composePages() {
		composePage(this.gameplayPanel, pageTitle("GameplayOptionsTitle", "GameplayTitleText"), this.mouseScrollLabel,
				this.mouseScrollSlider, this.mouseScrollSlowLabel, this.mouseScrollFastLabel, this.keyScrollLabel,
				this.keyScrollSlider, this.keyScrollSlowLabel, this.keyScrollFastLabel, this.healthBarsCheckBox,
				this.healthBarsLabel, this.gridHotkeysRow == null ? null : this.gridHotkeysRow.checkBox,
				this.gridHotkeysRow == null ? null : this.gridHotkeysRow.label,
				this.touchToolbarRow == null ? null : this.touchToolbarRow.checkBox,
				this.touchToolbarRow == null ? null : this.touchToolbarRow.label);

		composePage(this.videoPanel, pageTitle("VideoOptionsTitle", "VideoTitleText"), this.particlesLabel,
				rowContainer(this.videoPanel, this.particlesMenu), this.lightsLabel,
				rowContainer(this.videoPanel, this.lightsMenu), this.shadowsLabel,
				rowContainer(this.videoPanel, this.shadowsMenu),
				this.showFpsRow == null ? null : this.showFpsRow.checkBox,
				this.showFpsRow == null ? null : this.showFpsRow.label);

		composePage(this.soundPanel, pageTitle("SoundOptionsTitle", "SoundTitleText"), this.soundCheckBox,
				this.soundVolumeLabel, this.soundVolumeSlider, this.soundVolumeLowLabel, this.soundVolumeHighLabel,
				this.musicCheckBox, this.musicVolumeLabel, this.musicVolumeSlider, this.musicVolumeLowLabel,
				this.musicVolumeHighLabel, this.ambientCheckBox, this.ambientLabel, this.unitCheckBox, this.unitLabel);
	}

	/**
	 * Diagnostic: logs every child of the three pages.
	 *
	 * <p>
	 * The 1.27 MPQ FDFs contain rows that the extracted copies used in development do not, so
	 * the schema's name lists are checked against the real runtime layout with this dump.
	 */
	public void dumpPageChildren() {
		dumpChildren(this.schema.gameplayPageName, this.gameplayPanel);
		dumpChildren(this.schema.soundPageName, this.soundPanel);
		dumpChildren(this.schema.videoPageName, this.videoPanel);
		if (this.tabPanel != null) {
			dumpChildren(this.schema.tabStripName, this.tabPanel);
		}
	}

	private void dumpChildren(final String label, final UIFrame panel) {
		if (panel == null) {
			return;
		}
		final StringBuilder sb = new StringBuilder(label).append(": ");
		final java.util.ListIterator<UIFrame> it = ((AbstractUIFrame) panel).getChildIterator();
		while (it.hasPrevious()) {
			final UIFrame child = it.previous();
			sb.append(child.getName()).append('(').append(child.getClass().getSimpleName()).append(')');
			// Bounds are what the hit test uses, so printing them is the only way to tell a
			// correctly-rendered-but-unaddressable widget from a layout bug.
			if (child instanceof com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame) {
				final com.badlogic.gdx.math.Rectangle bounds = ((com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame) child)
						.getRenderBounds();
				sb.append('@').append(Math.round(bounds.x)).append(',').append(Math.round(bounds.y))
						.append(' ').append(Math.round(bounds.width)).append('x').append(Math.round(bounds.height));
			}
			sb.append(" vis=").append(child.isVisible()).append(' ');
		}
		com.badlogic.gdx.Gdx.app.log("War3Diag", sb.toString());
	}

	/** Hides a frame for good (it is excluded from every later visibility change). */
	private boolean hidePermanently(final String frameName) {
		final UIFrame frame = find(frameName);
		if (frame == null) {
			return false;
		}
		this.forceHidden.add(frame);
		setVisibleRecursive(frame, false);
		return true;
	}

	private void hideAllPages() {
		if (this.tabPanel != null) {
			setVisibleRecursive(this.tabPanel, false);
		}
		setVisibleRecursive(this.gameplayPanel, false);
		setVisibleRecursive(this.videoPanel, false);
		setVisibleRecursive(this.soundPanel, false);
	}

	private enum Page {
		/** The tab strip standing alone: the original game shows it *instead* of a page. */
		TABS,
		GAMEPLAY,
		VIDEO,
		SOUND
	}

	/**
	 * Hides or shows a frame and every descendant.
	 *
	 * <p>
	 * The UI toolkit renders children independently of their parent's visibility, so hiding
	 * only the page container leaves its labels on screen. Frames in {@link #forceHidden}
	 * stay hidden regardless of the requested state.
	 */
	private void setVisibleRecursive(final UIFrame frame, final boolean visible) {
		if (frame == null) {
			return;
		}
		frame.setVisible(visible && !this.forceHidden.contains(frame));
		if (frame instanceof AbstractUIFrame) {
			final java.util.ListIterator<UIFrame> iterator = ((AbstractUIFrame) frame).getChildIterator();
			while (iterator.hasPrevious()) {
				setVisibleRecursive(iterator.previous(), visible);
			}
		}
	}

	/** Shows one of the pages, or the tab list; the two are mutually exclusive. */
	private void showPage(final Page page) {
		this.currentPage = page;
		if (this.tabPanel != null) {
			setVisibleRecursive(this.tabPanel, page == Page.TABS);
		}
		setVisibleRecursive(this.gameplayPanel, page == Page.GAMEPLAY);
		setVisibleRecursive(this.videoPanel, page == Page.VIDEO);
		setVisibleRecursive(this.soundPanel, page == Page.SOUND);
		relayout();
		if (Boolean.getBoolean("warsmash.diag.dumpOptionsFrames")) {
			// Bounds are only meaningful once the page is visible and laid out, so the dump has to
			// happen here rather than in ensureCreated(); that is what makes it answer "where do I
			// tap" and "did this row actually get a size".
			dumpPageChildren();
		}
		applyDiagToggle();
	}

	/**
	 * Diagnostic hook for scripted acceptance: fires the same click handler a user tap would, for
	 * the frame named by {@code -Dwarsmash.diag.toggleOption}. This exercises the real
	 * control -> GameSettings wiring; only the hit test is bypassed.
	 *
	 * <p>
	 * Applied at most once per panel instance: {@link #showPage} runs several times while the panel
	 * is being opened (tab list, then the requested page), and toggling on every pass would flip the
	 * value back to where it started.
	 */
	private void applyDiagToggle() {
		if (this.diagToggleApplied) {
			return;
		}
		final String target = System.getProperty("warsmash.diag.toggleOption", "");
		if (target.isEmpty()) {
			return;
		}
		this.diagToggleApplied = true;
		final UIFrame frame = find(target);
		if (frame instanceof CheckBoxFrame) {
			final CheckBoxFrame checkBox = (CheckBoxFrame) frame;
			// Same entry point a real tap uses: onClick flips the box and then runs the wired
			// listener that writes GameSettings.
			checkBox.onClick(0);
			com.badlogic.gdx.Gdx.app.log("War3Diag", "TOGGLE_OPTION frame=" + target + " checked="
					+ checkBox.isChecked() + " enableMusic=" + GameSettings.get().enableMusic + " enableSound="
					+ GameSettings.get().enableSound + " showFps=" + GameSettings.get().showFps
					+ " healthBars=" + GameSettings.get().alwaysShowHealthBars);
		}
		else {
			com.badlogic.gdx.Gdx.app.log("War3Diag", "TOGGLE_OPTION_NOT_A_CHECKBOX frame=" + target);
		}
	}

	private boolean diagToggleApplied;

	/** ESC inside the options panel steps from a page back to the tab list. */
	public boolean backToTabList() {
		if (this.currentPage == Page.TABS) {
			return false;
		}
		showPage(Page.TABS);
		return true;
	}

	/**
	 * Called by the owner right before the panel becomes visible. Takes the rollback snapshot
	 * and copies current settings into the widgets.
	 */
	public void onShow() {
		ensureCreated();
		this.editSnapshot = GameSettings.get().snapshot();
		syncControlsFromSettings();
		this.optionsPanel.setVisible(true);
		showPage(Page.TABS);
		// Diagnostic: -Dwarsmash.diag.optionsPage=sound|video|gameplay jumps straight to a
		// page so screenshots can verify each layout without a click.
		final String diagPage = System.getProperty("warsmash.diag.optionsPage", "");
		if ("sound".equalsIgnoreCase(diagPage)) {
			showPage(Page.SOUND);
		}
		else if ("video".equalsIgnoreCase(diagPage)) {
			showPage(Page.VIDEO);
		}
		else if ("gameplay".equalsIgnoreCase(diagPage)) {
			showPage(Page.GAMEPLAY);
		}
	}

	public void hide() {
		if (this.created) {
			this.optionsPanel.setVisible(false);
		}
	}

	/** Pushes edited values to the engine and persists them. */
	public void commit() {
		GameSettings.get().apply();
		hide();
		if (this.onClose != null) {
			this.onClose.run();
		}
	}

	/** Discards uncommitted edits. */
	public void cancel() {
		GameSettings.get().revert(this.editSnapshot);
		hide();
		if (this.onClose != null) {
			this.onClose.run();
		}
	}

	private void syncControlsFromSettings() {
		final GameSettings settings = GameSettings.get();
		this.syncing = true;
		try {
			if (this.soundCheckBox != null) {
				this.soundCheckBox.setChecked(settings.enableSound);
			}
			if (this.musicCheckBox != null) {
				this.musicCheckBox.setChecked(settings.enableMusic);
			}
			if (this.ambientCheckBox != null) {
				this.ambientCheckBox.setChecked(settings.enableAmbientSound);
			}
			if (this.unitCheckBox != null) {
				this.unitCheckBox.setChecked(settings.enableUnitSpeech);
			}
			if (this.healthBarsCheckBox != null) {
				this.healthBarsCheckBox.setChecked(settings.alwaysShowHealthBars);
			}
			if (this.soundVolumeSlider != null) {
				this.soundVolumeSlider.setValue(this.rootFrame, this.uiViewport,
						Math.round(settings.sfxVolume * 100f));
			}
			if (this.musicVolumeSlider != null) {
				this.musicVolumeSlider.setValue(this.rootFrame, this.uiViewport,
						Math.round(settings.musicVolume * 100f));
			}
			if (this.gridHotkeysRow != null) this.gridHotkeysRow.checkBox.setChecked(settings.hotkeyMode == 1);
			if (this.touchToolbarRow != null) this.touchToolbarRow.checkBox.setChecked(settings.showTouchToolbar);
			if (this.showFpsRow != null) this.showFpsRow.checkBox.setChecked(settings.showFps);
			final int scrollPercent = Math.round(((settings.cameraScrollSpeed - 0.25f) / 2.25f) * 100f);
			if (this.mouseScrollSlider != null) {
				this.mouseScrollSlider.setValue(this.rootFrame, this.uiViewport, scrollPercent);
			}
			if (this.keyScrollSlider != null) {
				this.keyScrollSlider.setValue(this.rootFrame, this.uiViewport, scrollPercent);
			}
			refreshQualityLabels();
			refreshDifficultyLabel();
		}
		finally {
			this.syncing = false;
		}
	}

	private void refreshDifficultyLabel() {
		final UIFrame frame = find("DifficultyValue");
		if (!(frame instanceof StringFrame)) {
			return;
		}
		CMapDifficulty difficulty = CMapDifficulty.NORMAL;
		final Scene scene = this.rootFrame.getUiScene();
		if ((scene != null) && (scene.viewer instanceof War3MapViewer)) {
			final War3MapConfig config = ((War3MapViewer) scene.viewer).getMapConfig();
			if ((config != null) && (config.getGameDifficulty() != null)) {
				difficulty = config.getGameDifficulty();
			}
		}
		String text = this.rootFrame.getTemplates().getDecoratedString(difficulty.name());
		if (difficulty.name().equals(text)) {
			switch (difficulty) {
			case EASY: text = "容易"; break;
			case HARD: text = "困难"; break;
			case INSANE: text = "疯狂"; break;
			default: text = "普通"; break;
			}
		}
		setLabel((StringFrame) frame, text);
	}

	private void refreshQualityLabels() {
		final GameSettings settings = GameSettings.get();
		final int particleIndex = Math.max(0, Math.min(2, settings.particleDetail));
		setPopupTitle(this.particlesMenu, QUALITY_LABELS[particleIndex]);
		setLabel(this.particlesValue, QUALITY_LABELS[particleIndex]);
		setPopupTitle(this.lightsMenu, settings.enableLighting ? ON_LABEL : OFF_LABEL);
		setPopupTitle(this.shadowsMenu, settings.enableDynamicShadows ? ON_LABEL : OFF_LABEL);
		setLabel(this.lightsValue, settings.enableLighting ? ON_LABEL : OFF_LABEL);
		setLabel(this.shadowsValue, settings.enableDynamicShadows ? ON_LABEL : OFF_LABEL);
	}

	/** Popup menus show a frame/template name until we push a real label into their title. */
	private void setPopupTitle(final PopupMenuFrame menu, final String text) {
		if (menu == null) {
			return;
		}
		// getPopupTitleFrame() already returns the button's inner text frame.
		final UIFrame title = menu.getPopupTitleFrame();
		if (title instanceof StringFrame) {
			this.rootFrame.setText((StringFrame) title, text);
		}
		else if (title instanceof GlueTextButtonFrame) {
			final UIFrame inner = ((GlueTextButtonFrame) title).getButtonText();
			if (inner instanceof StringFrame) {
				this.rootFrame.setText((StringFrame) inner, text);
			}
		}
	}

	/**
	 * Fills the read-only value texts that the FDF leaves blank (they are normally written by
	 * the original runtime). Without this they render their own frame names, which looks broken.
	 */
	private void fillStaticValueLabels() {
		for (int i = 0; i < this.schema.staticLabelNames.length; i++) {
			String text = this.schema.staticLabelTexts[i];
			if (text == null) {
				text = com.badlogic.gdx.Gdx.graphics.getWidth() + "x"
						+ com.badlogic.gdx.Gdx.graphics.getHeight();
			}
			setStaticLabel(this.schema.staticLabelNames[i], text);
		}
	}

	private void setStaticLabel(final String frameName, final String text) {
		final UIFrame frame = find(frameName);
		if (frame instanceof StringFrame) {
			this.rootFrame.setText((StringFrame) frame, text);
		}
	}

	private void setLabel(final StringFrame frame, final String text) {
		if (frame != null) {
			this.rootFrame.setText(frame, text);
		}
	}

	/** Re-runs layout so freshly shown pages get their bounds. */
	private void relayout() {
		if (this.sizeReference != null) {
			this.optionsPanel.setWidth(this.sizeReference.getAssignedWidth());
			this.optionsPanel.setHeight(this.sizeReference.getAssignedHeight());
		}
		this.optionsPanel.positionBounds(this.rootFrame, this.uiViewport);
		layoutPageRows();
	}
}
