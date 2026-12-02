package com.etheller.warsmash.parsers.jass;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import com.etheller.interpreter.ast.function.JassNativeManager;
import com.etheller.interpreter.ast.value.*;
import com.etheller.interpreter.ast.value.visitor.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quests.CQuest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quests.CQuestItem;

/** Quest natives have null-handle no-op semantics; destroyed owners invalidate item writes. */
public final class QuestNatives {
    private QuestNatives() { }
    public static void register(JassNativeManager natives, CSimulation simulation,
            HandleJassType questType, HandleJassType itemType) {
        natives.createNative("CreateQuest", (a,g,t) -> new HandleJassValue(questType, simulation.createQuest()));
        natives.createNative("DestroyQuest", (a,g,t) -> { simulation.destroyQuest(quest(a)); return null; });
        stringSetter(natives, "QuestSetTitle", CQuest::setTitle);
        stringSetter(natives, "QuestSetDescription", CQuest::setDescription);
        stringSetter(natives, "QuestSetIconPath", CQuest::setIconPath);
        flagSetter(natives, "QuestSetRequired", CQuest::setRequired);
        flagSetter(natives, "QuestSetCompleted", CQuest::setCompleted);
        flagSetter(natives, "QuestSetDiscovered", CQuest::setDiscovered);
        flagSetter(natives, "QuestSetFailed", CQuest::setFailed);
        flagSetter(natives, "QuestSetEnabled", CQuest::setEnabled);
        flagQuery(natives, "IsQuestRequired", CQuest::isRequired);
        flagQuery(natives, "IsQuestCompleted", CQuest::isCompleted);
        flagQuery(natives, "IsQuestDiscovered", CQuest::isDiscovered);
        flagQuery(natives, "IsQuestFailed", CQuest::isFailed);
        flagQuery(natives, "IsQuestEnabled", CQuest::isEnabled);
        natives.createNative("QuestCreateItem", (a,g,t) -> {
            CQuest quest = quest(a);
            return new HandleJassValue(itemType, quest == null ? null
                    : quest.createItem(simulation.getHandleIdAllocator().createId()));
        });
        natives.createNative("QuestItemSetDescription", (a,g,t) -> {
            CQuestItem item = item(a);
            if (item != null) item.setDescription(a.get(1).visit(StringJassValueVisitor.getInstance()));
            return null;
        });
        natives.createNative("QuestItemSetCompleted", (a,g,t) -> {
            CQuestItem item = item(a);
            if (item != null) item.setCompleted(a.get(1).visit(BooleanJassValueVisitor.getInstance()));
            return null;
        });
        natives.createNative("IsQuestItemCompleted", (a,g,t) -> {
            CQuestItem item = item(a);
            return BooleanJassValue.of(item != null && !item.getOwner().isDestroyed() && item.isCompleted());
        });
        natives.createNative("FlashQuestDialogButton", (a,g,t) -> { simulation.flashQuestDialogButton(); return null; });
        natives.createNative("ForceQuestDialogUpdate", (a,g,t) -> { simulation.questDialogChanged(); return null; });
    }
    private static CQuest quest(List<JassValue> a) {
        return a.isEmpty() || a.get(0) == null ? null : a.get(0).visit(ObjectJassValueVisitor.<CQuest>getInstance());
    }
    private static CQuestItem item(List<JassValue> a) {
        return a.isEmpty() || a.get(0) == null ? null : a.get(0).visit(ObjectJassValueVisitor.<CQuestItem>getInstance());
    }
    private static void stringSetter(JassNativeManager natives, String name, BiConsumer<CQuest,String> setter) {
        natives.createNative(name, (a,g,t) -> { CQuest q=quest(a); if(q!=null) setter.accept(q,a.get(1).visit(StringJassValueVisitor.getInstance())); return null; });
    }
    private static void flagSetter(JassNativeManager natives, String name, BiConsumer<CQuest,Boolean> setter) {
        natives.createNative(name, (a,g,t) -> { CQuest q=quest(a); if(q!=null) setter.accept(q,a.get(1).visit(BooleanJassValueVisitor.getInstance())); return null; });
    }
    private static void flagQuery(JassNativeManager natives, String name, Predicate<CQuest> query) {
        natives.createNative(name, (a,g,t) -> { CQuest q=quest(a); return BooleanJassValue.of(q!=null && !q.isDestroyed() && query.test(q)); });
    }
}
