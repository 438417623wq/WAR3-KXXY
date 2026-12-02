package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame.MenuClickListener;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame.ScrollBarChangeListener;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.util.GameSettings;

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
				// Renderer always applies lighting/shadows/occlusion: controls would be lies.
				"EscOptionsLightsMenu", "LightsLabel", "EscOptionsShadowsMenu", "ShadowsLabel",
				"EscOptionsOcclusionMenu", "OcclusionLabel",
				// No engine backing yet.
				"MovementCheckBox", "MovementLabel", "SubtitlesCheckBox", "SubtitlesLabel", "PositionalCheckBox",
				"PositionalLabel", "EnviroCheckBox", "EnviroLabel", "TooltipsCheckBox", "TooltipsLabel",
				"InputSprocketCheckBox", "InputSprocketLabel", "GameSpeedSlider", "GameSpeedLabel", "GameSpeedValue",
				"GammaSlider", "GammaDarkLabel", "GammaBrightLabel", "GammaNotch" };
		esc.staticLabelNames = new String[] { "ResolutionValue", "ModelDetailValue", "AnimQualityValue",
				"TextureQualityValue", "SpellFilterValue", "DifficultyValue", "CustomKeysValue", "ProviderValue" };
		esc.staticLabelTexts = new String[] { null /* filled with the real screen size */, "高", "高", "高", "高",
				"普通", "关", "默认" };
		ESC = esc;

		final Schema glue = new Schema("OptionsMenu", null, "GameplayPanel", "VideoPanel", "SoundPanel", null,
				"OKButton", "CancelButton", "SoundCheckBox", "MusicCheckBox", "AmbientCheckBox", "UnitCheckBox",
				"HealthBarsCheckBox", "SoundVolumeSlider", "MusicVolumeSlider", "MouseScrollSlider",
				"KeyScrollSlider");
		glue.particlesMenuName = "ParticlesMenu";
		glue.particlesValueName = null;
		glue.hiddenFrameNames = new String[] {
				// Read-outs the renderer does not implement; their rows are hidden as a whole so
				// no label is left dangling next to a missing control. The 1.27 patch adds the
				// SpellFilter (魔法效果) row on top of what the extracted FDF contained.
				"ResolutionBackdrop", "ResolutionLabel", "ModelDetailBackdrop", "ModelDetailLabel",
				"AnimQualityBackdrop", "AnimQualityLabel", "TextureQualityBackdrop", "TextureQualityLabel",
				"LightsBackdrop", "LightsLabel", "ShadowsBackdrop", "ShadowsLabel", "OcclusionBackdrop",
				"OcclusionLabel", "SpellFilterBackdrop", "SpellFilterLabel", "GammaSlider", "GammaDarkLabel",
				"GammaBrightLabel", "GammaNotch", "GammaNotchLabel", "GammaLabel",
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

	private StringFrame particlesValue;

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
	}

	private CheckBoxFrame gridHotkeysCheckBox;
	private CheckBoxFrame touchToolbarCheckBox;

	private CheckBoxFrame addGameplayCheckBox(final UIFrame anchor, final String labelText, final float offsetY) {
		final CheckBoxFrame checkbox = (CheckBoxFrame) this.rootFrame.createFrameScoped("EscMenuCheckBoxTemplate", this.gameplayPanel);
		((AbstractUIFrame) this.gameplayPanel).add(checkbox);
		checkbox.addSetPoint(new com.etheller.warsmash.parsers.fdf.frames.SetPoint(
				com.etheller.warsmash.parsers.fdf.datamodel.FramePoint.TOPLEFT, anchor,
				com.etheller.warsmash.parsers.fdf.datamodel.FramePoint.BOTTOMLEFT, 0, GameUI.convertY(this.uiViewport, offsetY)));
		final StringFrame label = (StringFrame) this.rootFrame.createFrameScoped("EscMenuInfoTextTemplate", this.gameplayPanel);
		((AbstractUIFrame) this.gameplayPanel).add(label);
		label.addSetPoint(new com.etheller.warsmash.parsers.fdf.frames.SetPoint(
				com.etheller.warsmash.parsers.fdf.datamodel.FramePoint.LEFT, checkbox,
				com.etheller.warsmash.parsers.fdf.datamodel.FramePoint.RIGHT, GameUI.convertX(this.uiViewport, 0.01f), 0));
		this.rootFrame.setText(label, labelText);
		return checkbox;
	}

	private void bindGameplayPage() {
		this.mouseScrollSlider = (ScrollBarFrame) find(this.schema.mouseScrollSliderName);
		this.keyScrollSlider = (ScrollBarFrame) find(this.schema.keyScrollSliderName);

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

		final UIFrame extraAnchor = this.healthBarsCheckBox != null ? this.healthBarsCheckBox
				: this.keyScrollSlider != null ? this.keyScrollSlider : this.gameplayPanel;
		this.gridHotkeysCheckBox = addGameplayCheckBox(extraAnchor, "格状热键（QWER / ASDF / ZXCV）", -0.015f);
		this.gridHotkeysCheckBox.setOnClick(() -> {
			if (!this.syncing) GameSettings.get().hotkeyMode = this.gridHotkeysCheckBox.isChecked() ? 1 : 0;
		});
		if (com.badlogic.gdx.Gdx.app.getType() == com.badlogic.gdx.Application.ApplicationType.Android) {
			this.touchToolbarCheckBox = addGameplayCheckBox(this.gridHotkeysCheckBox, "显示触控工具栏", -0.012f);
			this.touchToolbarCheckBox.setOnClick(() -> {
				if (!this.syncing) GameSettings.get().showTouchToolbar = this.touchToolbarCheckBox.isChecked();
			});
		}

		if (Boolean.getBoolean("warsmash.diag.dumpOptionsFrames")) {
			dumpChildren(this.schema.gameplayPageName, this.gameplayPanel);
			dumpChildren(this.schema.soundPageName, this.soundPanel);
			dumpChildren(this.schema.videoPageName, this.videoPanel);
		}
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
			sb.append(child.getName()).append('(').append(child.getClass().getSimpleName()).append(") ");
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
	}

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
			if (this.gridHotkeysCheckBox != null) this.gridHotkeysCheckBox.setChecked(settings.hotkeyMode == 1);
			if (this.touchToolbarCheckBox != null) this.touchToolbarCheckBox.setChecked(settings.showTouchToolbar);
			final int scrollPercent = Math.round(((settings.cameraScrollSpeed - 0.25f) / 2.25f) * 100f);
			if (this.mouseScrollSlider != null) {
				this.mouseScrollSlider.setValue(this.rootFrame, this.uiViewport, scrollPercent);
			}
			if (this.keyScrollSlider != null) {
				this.keyScrollSlider.setValue(this.rootFrame, this.uiViewport, scrollPercent);
			}
			refreshQualityLabels();
		}
		finally {
			this.syncing = false;
		}
	}

	private void refreshQualityLabels() {
		final int particleIndex = Math.max(0, Math.min(2, GameSettings.get().particleDetail));
		setPopupTitle(this.particlesMenu, QUALITY_LABELS[particleIndex]);
		setLabel(this.particlesValue, QUALITY_LABELS[particleIndex]);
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
	}
}
