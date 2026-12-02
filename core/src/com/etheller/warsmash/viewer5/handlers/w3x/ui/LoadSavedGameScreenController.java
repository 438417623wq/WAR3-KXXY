package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.ListBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.save.SaveGameManager;
import com.etheller.warsmash.save.SaveHeader;

/**
 * The retail "Single Player &rarr; Load Saved Game" screen, built from
 * {@code UI\FrameDef\Glue\LoadSavedGameScreen.fdf}: a scrollable catalog on the left and a
 * metadata pane on the right.
 */
public final class LoadSavedGameScreenController {
    private final GameUI root;
    private final Viewport viewport;
    private final UIFrame screen;
    private final ListBoxFrame listBox;
    private final StringFrame info;
    private final GlueTextButtonFrame okButton;
    private final List<SaveGameManager.Entry> entries = new ArrayList<>();
    private final SaveGameManager manager;
    private final Consumer<String> load;
    private final Runnable close;
    private boolean visible;

    public LoadSavedGameScreenController(GameUI root, Viewport viewport, String profileName,
            Consumer<String> load, Runnable close) {
        this.root = root;
        this.viewport = viewport;
        this.load = load;
        this.close = close;
        this.manager = SaveGameManager.forProfile(Gdx.files.local("Save"), profileName);

        this.screen = root.createFrameScoped("LoadSavedGameScreen", root);
        // createFrameScoped inflates the definition but leaves it unsized; anchor it to the whole UI
        // explicitly or every percentage-based child (list, info pane, buttons) collapses to 0.
        ((AbstractUIFrame) this.screen).clearFramePointAssignments();
        this.screen.setWidth(viewport.getWorldWidth());
        this.screen.setHeight(viewport.getWorldHeight());
        this.screen.addSetPoint(new SetPoint(FramePoint.TOPLEFT, root, FramePoint.TOPLEFT, 0, 0));
        root.add(this.screen);
        this.screen.positionBounds(root, viewport);

        final StringFrame title = (StringFrame) QuestDialogController.find(this.screen, "LoadSavedGameTitle");
        final BitmapFont font = title.getFrameFont();
        final UIFrame listFrame = QuestDialogController.find(this.screen, "FileListFrame");
        this.listBox = (ListBoxFrame) root.createFrameByType("LISTBOX", "LoadSavedGameListBox", listFrame,
                "WITHCHILDREN", 0);
        this.listBox.setSetAllPoints(true);
        this.listBox.setFrameFont(font);
        ((AbstractUIFrame) listFrame).add(this.listBox);
        this.okButton = (GlueTextButtonFrame) QuestDialogController.find(this.screen, "OKButton");
        this.okButton.setOnClick(this::activate);
        this.okButton.setEnabled(false);
        ((GlueTextButtonFrame) QuestDialogController.find(this.screen, "CancelButton")).setOnClick(close);

        this.listBox.setSelectionListener((index, item) -> {
            this.okButton.setEnabled(item != null);
            showInfo(index);
        });

        final UIFrame infoPane = QuestDialogController.find(this.screen, "MapInfoPaneContainer");
        this.info = (StringFrame) root.createFrameScoped("StandardInfoTextTemplate", infoPane);
        ((AbstractUIFrame) infoPane).add(this.info);
        // StandardInfoTextTemplate carries no anchor of its own (only a font and a justification), so
        // without this the frame falls back to "parent left / parent bottom" and the block escapes the
        // pane. Pin it to all four pane corners and keep the template's own CENTER/MIDDLE justification
        // so the text lands on the map-info art exactly as the retail screen does.
        ((AbstractRenderableFrame) this.info).clearFramePointAssignments();
        this.info.setSetAllPoints(true);
        this.screen.setVisible(false);
    }

    public void show() {
        this.visible = true;
        this.screen.positionBounds(this.root, this.viewport);
        this.screen.setVisible(true);
        refresh();
    }

    public void hide() {
        this.visible = false;
        this.screen.setVisible(false);
    }

    public boolean isVisible() {
        return this.visible;
    }

    public void resize() {
        this.screen.setWidth(this.viewport.getWorldWidth());
        this.screen.setHeight(this.viewport.getWorldHeight());
        this.screen.positionBounds(this.root, this.viewport);
    }

    private void refresh() {
        this.entries.clear();
        try {
            this.entries.addAll(this.manager.list());
        }
        catch (Exception failure) {
            Gdx.app.error("War3Save", "Cannot list saves", failure);
        }
        this.listBox.removeAllItems();
        for (SaveGameManager.Entry entry : this.entries) {
            this.listBox.addItem(entryLabel(entry), this.root, this.viewport);
        }
        final boolean any = !this.entries.isEmpty();
        this.okButton.setEnabled(any);
        if (any) {
            this.listBox.setSelectedIndex(0);
            showInfo(0);
        }
        else {
            this.root.setText(this.info, "暂无存档。\n在游戏中按 F10 保存游戏后，存档会显示在这里。");
        }
        // Items are materialised lazily inside innerPositionBounds, so lay the list out again
        // after the entries exist or the box stays blank.
        this.listBox.positionBounds(this.root, this.viewport);
    }

    private String entryLabel(SaveGameManager.Entry entry) {
        if (entry.error != null) {
            return entry.name + "  (损坏)";
        }
        final SaveHeader header = entry.header;
        final String date = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT)
                .format(new Date(header.savedAtEpochMillis));
        return entry.name + "   " + date;
    }

    private void showInfo(int index) {
        if ((index < 0) || (index >= this.entries.size())) {
            return;
        }
        final SaveGameManager.Entry entry = this.entries.get(index);
        if (entry.error != null) {
            this.root.setText(this.info, entry.name + "\n\n" + entry.error);
            return;
        }
        final SaveHeader header = entry.header;
        final StringBuilder text = new StringBuilder();
        text.append("存档：").append(entry.name).append('\n');
        text.append("地图：").append(mapLabel(header)).append('\n');
        text.append("模式：").append(header.gameMode == null || header.gameMode.isEmpty() ? "未知" : header.gameMode).append('\n');
        text.append("玩家：").append(header.playerName == null || header.playerName.isEmpty() ? "-" : header.playerName).append('\n');
        text.append("种族：").append(header.playerRace == null || header.playerRace.isEmpty() ? "-" : header.playerRace).append('\n');
        text.append("时间：").append(new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT)
                .format(new Date(header.savedAtEpochMillis))).append('\n');
        text.append("时长：").append(formatDuration(header.gameSeconds)).append('\n');
        text.append("单位：").append(header.units).append("  物品：").append(header.items);
        this.root.setText(this.info, text.toString());
    }

    private String mapLabel(SaveHeader header) {
        String name = header.mapName;
        if ((name != null) && name.startsWith("TRIGSTR_")) {
            try {
                name = this.root.getTrigStr(name);
            }
            catch (RuntimeException ignored) {
                name = null;
            }
        }
        if ((name == null) || name.isEmpty()) {
            return shortMap(header.mapPath);
        }
        return name;
    }

    private static String shortMap(String path) {
        if (path == null) {
            return "-";
        }
        final int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    private static String formatDuration(float seconds) {
        final int total = Math.max(0, (int) seconds);
        return String.format(Locale.ROOT, "%02d:%02d", total / 60, total % 60);
    }

    private void activate() {
        final int index = this.listBox.getSelectedIndex();
        if ((index < 0) || (index >= this.entries.size())) {
            return;
        }
        final SaveGameManager.Entry entry = this.entries.get(index);
        if (entry.error != null) {
            return;
        }
        hide();
        try {
            this.load.accept(entry.name);
        }
        catch (RuntimeException failure) {
            Gdx.app.error("War3Save", "Load failed", failure);
            show();
        }
    }

    public boolean keyDown(int key) {
        if (!this.visible) {
            return false;
        }
        if (key == Input.Keys.ESCAPE) {
            close.run();
            return true;
        }
        if ((key == Input.Keys.ENTER) || (key == Input.Keys.NUMPAD_ENTER)) {
            activate();
            return true;
        }
        if (key == Input.Keys.DEL) {
            final int index = this.listBox.getSelectedIndex();
            if ((index >= 0) && (index < this.entries.size())) {
                try {
                    this.manager.delete(this.entries.get(index).name);
                }
                catch (Exception failure) {
                    Gdx.app.error("War3Save", "Delete failed", failure);
                }
                refresh();
            }
            return true;
        }
        if ((key == Input.Keys.UP) || (key == Input.Keys.DOWN)) {
            final int size = this.entries.size();
            if (size > 0) {
                int index = this.listBox.getSelectedIndex() + (key == Input.Keys.UP ? -1 : 1);
                index = Math.max(0, Math.min(size - 1, index));
                this.listBox.setSelectedIndex(index);
                showInfo(index);
            }
            return true;
        }
        return true;
    }

    public boolean touchDown(float x, float y, int button) {
        final UIFrame hit = this.screen.touchDown(x, y, button);
        return hit != null;
    }

    public boolean touchUp(float x, float y, int button) {
        final UIFrame hit = this.screen.touchUp(x, y, button);
        if (hit instanceof com.etheller.warsmash.viewer5.handlers.w3x.ui.command.ClickableFrame) {
            ((com.etheller.warsmash.viewer5.handlers.w3x.ui.command.ClickableFrame) hit).onClick(button);
        }
        return hit != null;
    }
}
