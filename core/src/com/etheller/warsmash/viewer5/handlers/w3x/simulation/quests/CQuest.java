package com.etheller.warsmash.viewer5.handlers.w3x.simulation.quests;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import com.etheller.interpreter.ast.util.CHandle;

/** Script-owned quest state; presentation is driven by the simulation revision. */
public final class CQuest implements CHandle {
    private final int handleId;
    private final Runnable changed;
    private String title = "", description = "", iconPath = "";
    private boolean required, completed, discovered, failed, enabled = true, destroyed;
    private final List<CQuestItem> items = new ArrayList<>();
    public CQuest(int handleId, Runnable changed) { this.handleId = handleId; this.changed = changed; }
    @Override public int getHandleId() { return this.handleId; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getIconPath() { return iconPath; }
    public boolean isRequired() { return required; }
    public boolean isCompleted() { return completed; }
    public boolean isDiscovered() { return discovered; }
    public boolean isFailed() { return failed; }
    public boolean isEnabled() { return enabled; }
    public boolean isDestroyed() { return destroyed; }
    public List<CQuestItem> getItems() { return Collections.unmodifiableList(items); }
    private String text(String value) { return value == null ? "" : value; }
    public void setTitle(String value) { if (!destroyed) { title = text(value); changed.run(); } }
    public void setDescription(String value) { if (!destroyed) { description = text(value); changed.run(); } }
    public void setIconPath(String value) { if (!destroyed) { iconPath = text(value); changed.run(); } }
    public void setRequired(boolean value) { if (!destroyed) { required = value; changed.run(); } }
    public void setCompleted(boolean value) { if (!destroyed) { completed = value; changed.run(); } }
    public void setDiscovered(boolean value) { if (!destroyed) { discovered = value; changed.run(); } }
    public void setFailed(boolean value) { if (!destroyed) { failed = value; changed.run(); } }
    public void setEnabled(boolean value) { if (!destroyed) { enabled = value; changed.run(); } }
    public CQuestItem createItem(int id) {
        if (destroyed) return null;
        CQuestItem item = new CQuestItem(id, this, changed); items.add(item); changed.run(); return item;
    }
    public void destroy() { if (!destroyed) { destroyed = true; items.clear(); changed.run(); } }
}
