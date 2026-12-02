package com.etheller.warsmash.viewer5.handlers.w3x.simulation.quests;

import com.etheller.interpreter.ast.util.CHandle;

public final class CQuestItem implements CHandle {
    private final int handleId;
    private final CQuest owner;
    private final Runnable changed;
    private String description = "";
    private boolean completed;
    public CQuestItem(int handleId, CQuest owner, Runnable changed) {
        this.handleId = handleId; this.owner = owner; this.changed = changed;
    }
    @Override public int getHandleId() { return handleId; }
    public CQuest getOwner() { return owner; }
    public String getDescription() { return description; }
    public boolean isCompleted() { return completed; }
    public void setDescription(String value) {
        if (!owner.isDestroyed()) { description = value == null ? "" : value; changed.run(); }
    }
    public void setCompleted(boolean value) {
        if (!owner.isDestroyed()) { completed = value; changed.run(); }
    }
}
