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
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.ListBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.save.SaveGameManager;
import com.etheller.warsmash.save.SaveHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.ClickableFrame;

/**
 * The in-game Esc &rarr; Save/Load panel, built from the retail
 * {@code UI\FrameDef\UI\EscMenuSaveGamePanel.fdf} structure: scrollable catalog, file name edit box,
 * save/delete/cancel, plus the stock overwrite and delete confirmation containers and the
 * "saving game..." splash.
 */
public final class SaveLoadDialogController {
    private final GameUI root;
    private final Viewport viewport;
    private final SimpleFrame host;
    private final UIFrame panel;
    private final UIFrame saveLoadContainer;
    private final UIFrame overwriteContainer;
    private final UIFrame deleteContainer;
    private final UIFrame splash;
    private final ListBoxFrame listBox;
    private final EditBoxFrame edit;
    private final StringFrame status;
    private final GlueTextButtonFrame saveButton;
    private final GlueTextButtonFrame deleteButton;
    private final GlueTextButtonFrame loadButton;
    private final StringFrame overwriteMessage;
    private final StringFrame deleteMessage;
    private final List<SaveGameManager.Entry> entries = new ArrayList<>();
    private final SaveGameManager manager;
    private final Consumer<String> save, load;
    private final Runnable close;
    private ClickableFrame pressed;
    private boolean saving, focused, busy;
    private String selected;
    private String pendingOverwrite;

    public SaveLoadDialogController(GameUI root, Viewport viewport, SaveGameManager manager,
            Consumer<String> save, Consumer<String> load, Runnable close) {
        this.root = root;
        this.viewport = viewport;
        this.manager = manager;
        this.save = save;
        this.load = load;
        this.close = close;

        this.host = new SimpleFrame(null, root);
        root.add(this.host);
        this.host.setWidth(GameUI.convertX(viewport, 0.432f));
        this.host.setHeight(GameUI.convertY(viewport, 0.31f));
        this.host.addSetPoint(new SetPoint(FramePoint.CENTER, root, FramePoint.CENTER, 0, GameUI.convertY(viewport, 0.02f)));

        final UIFrame backdrop = root.createFrameScoped("EscMenuBackdrop", this.host);
        ((AbstractUIFrame) backdrop).clearFramePointAssignments();
        backdrop.setWidth(this.host.getAssignedWidth());
        backdrop.setHeight(this.host.getAssignedHeight());
        backdrop.setSetAllPoints(true);
        this.host.add(backdrop);

        this.panel = root.createFrameScoped("EscMenuSaveGamePanel", this.host);
        this.host.add(this.panel);
        ((AbstractUIFrame) this.panel).clearFramePointAssignments();
        this.panel.setSetAllPoints(true);

        this.saveLoadContainer = find("EscMenuSaveLoadContainer");
        ((AbstractUIFrame) this.saveLoadContainer).clearFramePointAssignments();
        this.saveLoadContainer.setSetAllPoints(true);

        final StringFrame title = (StringFrame) find("SaveGameTitleText");
        final BitmapFont listFont = title.getFrameFont();
        final UIFrame listFrame = find("FileListFrame");
        this.listBox = (ListBoxFrame) root.createFrameByType("LISTBOX", "SaveGameListBox", listFrame, "WITHCHILDREN", 0);
        this.listBox.setSetAllPoints(true);
        this.listBox.setFrameFont(listFont);
        ((AbstractUIFrame) listFrame).add(this.listBox);
        this.listBox.setSelectionListener((index, item) -> {
            select(index);
        });

        this.edit = (EditBoxFrame) find("SaveGameFileEditBox");
        this.edit.setFilter(character -> (character >= 32) && ("<>:\"/\\|?*".indexOf(character) < 0) && (this.edit.getText().length() < 64));
        this.edit.setOnEnter(this::requestSave);
        this.edit.setOnChange(() -> {
            if (this.selected != null) {
                this.selected = null;
                this.listBox.setSelectedIndex(-1);
                updateDeleteButton();
            }
        });

        this.saveButton = (GlueTextButtonFrame) find("SaveGameSaveButton");
        this.saveButton.setOnClick(this::requestSave);
        this.deleteButton = (GlueTextButtonFrame) find("SaveGameDeleteButton");
        this.deleteButton.setOnClick(this::requestDelete);
        this.deleteButton.setEnabled(false);
        ((GlueTextButtonFrame) find("SaveGameCancelButton")).setOnClick(close);
        this.loadButton = (GlueTextButtonFrame) find("LoadGameLoadButton");
        this.loadButton.setOnClick(this::requestLoad);
        this.loadButton.setEnabled(false);
        ((GlueTextButtonFrame) find("LoadGameCancelButton")).setOnClick(close);

        this.status = (StringFrame) root.createFrameScoped("EscMenuInfoTextTemplate", this.host);
        this.host.add(this.status);
        this.status.setWidth(GameUI.convertX(viewport, 0.40f));
        this.status.setHeight(GameUI.convertY(viewport, 0.018f));
        this.status.addSetPoint(new SetPoint(FramePoint.TOP, this.host, FramePoint.TOP, 0, GameUI.convertY(viewport, -0.004f)));

        this.overwriteContainer = find("EscMenuOverwriteContainer");
        this.overwriteMessage = (StringFrame) QuestDialogController.find(this.overwriteContainer, "OverwriteMessageText");
        ((GlueTextButtonFrame) QuestDialogController.find(this.overwriteContainer, "OverwriteOverwriteButton"))
                .setOnClick(this::confirmOverwrite);
        ((GlueTextButtonFrame) QuestDialogController.find(this.overwriteContainer, "OverwriteCancelButton"))
                .setOnClick(this::backToCatalog);

        this.deleteContainer = find("EscMenuDeleteContainer");
        this.deleteMessage = (StringFrame) QuestDialogController.find(this.deleteContainer, "DeleteMessageText");
        ((GlueTextButtonFrame) QuestDialogController.find(this.deleteContainer, "DeleteDeleteButton"))
                .setOnClick(this::confirmDelete);
        ((GlueTextButtonFrame) QuestDialogController.find(this.deleteContainer, "DeleteCancelButton"))
                .setOnClick(this::backToCatalog);

        this.splash = root.createFrameScoped("GameSaveSplashDialog", this.host);
        this.host.add(this.splash);
        ((AbstractUIFrame) this.splash).clearFramePointAssignments();
        this.splash.addSetPoint(new SetPoint(FramePoint.CENTER, this.host, FramePoint.CENTER, 0, 0));

        hide();
    }

    private UIFrame find(String name) {
        return QuestDialogController.find(this.panel, name);
    }

    public void show(boolean saving) {
        this.saving = saving;
        this.busy = false;
        this.selected = null;
        this.pendingOverwrite = null;
        this.listBox.setSelectedIndex(-1);
        QuestDialogController.setVisible(this.host, true);
        QuestDialogController.setVisible(this.saveLoadContainer, true);
        QuestDialogController.setVisible(this.overwriteContainer, false);
        QuestDialogController.setVisible(this.deleteContainer, false);
        QuestDialogController.setVisible(this.splash, false);
        QuestDialogController.setVisible(find("SaveOnly"), saving);
        QuestDialogController.setVisible(find("LoadOnly"), !saving);
        this.edit.setVisible(saving);
        this.status.setVisible(false);
        updateDeleteButton();
        this.loadButton.setEnabled(false);
        if (saving) {
            this.edit.setText(defaultName(), this.root, this.viewport);
        }
        refresh();
        this.host.positionBounds(this.root, this.viewport);
        focus(saving);
    }

    private String defaultName() {
        return "存档-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date());
    }

    private void refresh() {
        this.entries.clear();
        try {
            this.entries.addAll(this.manager.list());
        }
        catch (Exception failure) {
            message(failure.getMessage());
        }
        this.listBox.removeAllItems();
        for (SaveGameManager.Entry entry : this.entries) {
            this.listBox.addItem(label(entry), this.root, this.viewport);
        }
        this.listBox.setSelectedIndex(-1);
        this.host.positionBounds(this.root, this.viewport);
    }

    private String label(SaveGameManager.Entry entry) {
        if (entry.error != null) {
            return entry.name + "  (损坏)";
        }
        return entry.name + "   " + new SimpleDateFormat("MM-dd HH:mm", Locale.ROOT)
                .format(new Date(entry.header.savedAtEpochMillis));
    }

    private void select(int index) {
        if ((index < 0) || (index >= this.entries.size())) {
            this.selected = null;
            updateDeleteButton();
            return;
        }
        final SaveGameManager.Entry entry = this.entries.get(index);
        this.selected = entry.name;
        this.listBox.setSelectedIndex(index);
        if (this.saving) {
            this.edit.setText(entry.name, this.root, this.viewport);
        }
        updateDeleteButton();
        if (!this.saving) {
            this.loadButton.setEnabled(entry.error == null);
        }
        if (entry.error != null) {
            message(entry.error);
        }
        else {
            message(describe(entry.header));
        }
    }

    private static String describe(SaveHeader header) {
        final int total = Math.max(0, (int) header.gameSeconds);
        return (header.mapName == null || header.mapName.isEmpty() ? "-" : header.mapName)
                + "  " + String.format(Locale.ROOT, "%02d:%02d", total / 60, total % 60)
                + "  " + (header.playerName == null ? "" : header.playerName);
    }

    private void updateDeleteButton() {
        this.deleteButton.setEnabled(this.saving && (this.selected != null));
    }

    private void requestSave() {
        if (this.busy || !this.saving) {
            return;
        }
        final String name;
        try {
            name = SaveGameManager.sanitizeName(this.edit.getText());
        }
        catch (IllegalArgumentException invalid) {
            message(invalid.getMessage());
            return;
        }
        if (this.manager.exists(name) && !name.equals(this.pendingOverwrite)) {
            this.pendingOverwrite = name;
            this.root.setText(this.overwriteMessage, "确定要覆盖存档 \"" + name + "\" 吗？");
            QuestDialogController.setVisible(this.saveLoadContainer, false);
            QuestDialogController.setVisible(this.overwriteContainer, true);
            this.host.positionBounds(this.root, this.viewport);
            return;
        }
        this.pendingOverwrite = null;
        performSave(name);
    }

    private void performSave(String name) {
        if (this.busy) {
            return;
        }
        this.busy = true;
        focus(false);
        QuestDialogController.setVisible(this.overwriteContainer, false);
        QuestDialogController.setVisible(this.saveLoadContainer, false);
        QuestDialogController.setVisible(this.splash, true);
        this.host.positionBounds(this.root, this.viewport);
        // Give the splash one real frame before the (synchronous) snapshot serialisation starts.
        Gdx.app.postRunnable(() -> {
            String failureMessage = null;
            try {
                this.save.accept(name);
            }
            catch (RuntimeException failure) {
                failureMessage = failure.getMessage() == null ? "存档失败" : failure.getMessage();
                Gdx.app.error("War3Save", "Save failed", failure);
            }
            this.busy = false;
            QuestDialogController.setVisible(this.splash, false);
            if (failureMessage == null) {
                // Retail closes the panel as soon as the save finishes.
                this.close.run();
            }
            else {
                QuestDialogController.setVisible(this.saveLoadContainer, true);
                message(failureMessage);
                this.host.positionBounds(this.root, this.viewport);
            }
        });
    }

    private void confirmOverwrite() {
        final String name = this.pendingOverwrite;
        if (name == null) {
            backToCatalog();
            return;
        }
        this.pendingOverwrite = null;
        performSave(name);
    }

    private void requestLoad() {
        if (this.saving || this.busy) {
            return;
        }
        if (this.selected == null) {
            message("请选择一个存档");
            return;
        }
        focus(false);
        this.load.accept(this.selected);
    }

    private void requestDelete() {
        if (this.busy || !this.saving) {
            return;
        }
        if (this.selected == null) {
            return;
        }
        this.root.setText(this.deleteMessage, "确定要删除存档 \"" + this.selected + "\" 吗？");
        QuestDialogController.setVisible(this.saveLoadContainer, false);
        QuestDialogController.setVisible(this.deleteContainer, true);
        this.host.positionBounds(this.root, this.viewport);
    }

    private void confirmDelete() {
        final String name = this.selected;
        this.selected = null;
        QuestDialogController.setVisible(this.deleteContainer, false);
        if (name != null) {
            try {
                this.manager.delete(name);
            }
            catch (Exception failure) {
                message(failure.getMessage() == null ? "删除失败" : failure.getMessage());
            }
        }
        this.pendingOverwrite = null;
        QuestDialogController.setVisible(this.saveLoadContainer, true);
        this.edit.setText(defaultName(), this.root, this.viewport);
        refresh();
        updateDeleteButton();
        this.host.positionBounds(this.root, this.viewport);
        focus(true);
    }

    private void backToCatalog() {
        this.pendingOverwrite = null;
        this.selected = null;
        QuestDialogController.setVisible(this.overwriteContainer, false);
        QuestDialogController.setVisible(this.deleteContainer, false);
        QuestDialogController.setVisible(this.saveLoadContainer, true);
        this.host.positionBounds(this.root, this.viewport);
        focus(this.saving);
    }

    public void message(String text) {
        this.root.setText(this.status, text == null ? "" : text);
        this.status.setVisible((text != null) && !text.isEmpty());
    }

    public void hide() {
        focus(false);
        this.busy = false;
        QuestDialogController.setVisible(this.host, false);
        this.pressed = null;
    }

    public boolean isVisible() {
        return this.host.isVisible();
    }

    public void resize() {
        this.host.positionBounds(this.root, this.viewport);
    }

    private void focus(boolean value) {
        if (this.focused == value) {
            return;
        }
        this.focused = value;
        if (value) {
            this.edit.onFocusGained();
        }
        else {
            this.edit.onFocusLost();
        }
        Gdx.input.setOnscreenKeyboardVisible(value);
    }

    public boolean keyDown(int key) {
        if (key == Input.Keys.ESCAPE) {
            if (this.overwriteContainer.isVisible() || this.deleteContainer.isVisible()) {
                backToCatalog();
            }
            else if (!this.busy) {
                this.close.run();
            }
            return true;
        }
        if (this.busy) {
            return true;
        }
        if (this.overwriteContainer.isVisible() || this.deleteContainer.isVisible()) {
            return true;
        }
        if (key == Input.Keys.DEL && this.saving) {
            requestDelete();
            return true;
        }
        if ((key == Input.Keys.UP) || (key == Input.Keys.DOWN)) {
            final int size = this.entries.size();
            if (size > 0) {
                int index = this.listBox.getSelectedIndex() + (key == Input.Keys.UP ? -1 : 1);
                index = Math.max(0, Math.min(size - 1, index));
                select(index);
            }
            return true;
        }
        if (this.focused) {
            this.edit.keyDown(key);
        }
        return true;
    }

    public boolean keyTyped(char character) {
        if (this.focused) {
            this.edit.keyTyped(character);
        }
        return true;
    }

    public void touchDown(float x, float y, int button) {
        if (this.busy) {
            return;
        }
        final UIFrame hit = this.host.touchDown(x, y, button);
        if (this.saving && (hit == this.edit) && Gdx.app.getType() == com.badlogic.gdx.Application.ApplicationType.Android
                && com.etheller.warsmash.util.NativeTextInput.isAvailable()) {
            // Native dialog: the FDF edit box cannot host an Android IME composition session.
            com.etheller.warsmash.util.NativeTextInput.prompt("保存游戏", "输入存档名称", this.edit.getText(), value -> {
                Gdx.app.postRunnable(() -> this.edit.setText(value, this.root, this.viewport));
            });
        }
        this.focus(this.saving && (hit == this.edit));
        this.pressed = hit instanceof ClickableFrame ? (ClickableFrame) hit : null;
        if (this.pressed != null) {
            this.pressed.mouseDown(this.root, this.viewport);
        }
    }

    public void touchUp(float x, float y, int button) {
        if (this.busy) {
            return;
        }
        final UIFrame hit = this.host.touchUp(x, y, button);
        final ClickableFrame previous = this.pressed;
        this.pressed = null;
        if (previous != null) {
            if (hit == previous) {
                previous.onClick(button);
            }
            previous.mouseUp(this.root, this.viewport);
        }
    }
}
