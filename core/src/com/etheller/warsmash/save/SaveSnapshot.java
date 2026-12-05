package com.etheller.warsmash.save;

import java.util.ArrayList;
import java.util.List;

/** Explicit portable DTOs, never a reflective dump of renderer/interpreter objects. */
public final class SaveSnapshot {
    public SaveHeader header = new SaveHeader();
    public long randomState;
    public float timeOfDay;
    public String terrainDncPath="",unitDncPath="";
    public int terrainFogStyle;
    public float terrainFogStart,terrainFogEnd,terrainFogDensity;
    public float[] terrainFogColor=new float[]{0,0,0,0};
    public SettingsState settings = new SettingsState();
    public float[] camera = new float[0];
    public boolean fogEnabled, fogMaskEnabled;
    public List<PlayerState> players = new ArrayList<>();
    public List<UnitState> units = new ArrayList<>();
    public List<ItemState> items = new ArrayList<>();
    public List<DestructableState> destructables = new ArrayList<>();
    public List<QuestState> quests = new ArrayList<>();
    public List<FogModifierState> fogModifiers = new ArrayList<>();
    /** Campaign/game configuration needed to re-create the same lobby before injecting the world. */
    public MapConfigState mapConfig = new MapConfigState();
    public static final class FogModifierState {
        public int player,state;
        public boolean afterUnits,enabled;
        public String shape;
        public float x,y,radius,width,height;
    }
    public List<FogState> fog = new ArrayList<>();
    public List<GlobalState> globals = new ArrayList<>();
    public List<String> globalArrays = new ArrayList<>();
    public static final class GlobalState {
        public String name,type,stringValue;
        public int index=-1,integerValue,handleId;
        public double realValue;
        public boolean booleanValue;
    }
    public int unsupportedJassHandles;
    public List<String> unsupportedJassHandleTypes = new ArrayList<>();
    /** Highest handle id handed out when the save was taken; lets a restore keep ids stable. */
    public int handleIdNext;
    /**
     * Aggregate JASS handles (group/force/rect/location/timer/hashtable) reachable from globals or
     * from another aggregate. Scalars live in {@link #globals}; these need their own records because
     * one record can be referenced many times and must therefore be rebuilt exactly once.
     */
    public List<JassHandleState> jassHandles = new ArrayList<>();

    public static final class JassHandleState {
        public int handleId;
        /** group, force, rect, location, timer, hashtable. */
        public String type;
        /** Group members (saved unit handles) or force members (player indexes). */
        public int[] members = new int[0];
        public float x, y, width, height;
        public float timeoutTime, remainingTime;
        public boolean repeats, running;
        public List<HashEntryState> hashEntries = new ArrayList<>();
    }

    /** One (parentKey, childKey) cell of a {@code hashtable}, typed so the value survives the trip. */
    public static final class HashEntryState {
        public int parentKey, childKey;
        /** handle, integer, real, boolean, string, null. */
        public String type = "null";
        public int handleId, integerValue;
        public double realValue;
        public boolean booleanValue;
        public String stringValue;
    }

    public static final class SettingsState {
        public boolean enableMusic,enableSound,enableUnitSpeech,enableAmbientSound,alwaysShowHealthBars,showFps;
        public boolean enableLighting,enableDynamicShadows,showTouchToolbar;
        public float musicVolume,sfxVolume,cameraScrollSpeed;
        public int hotkeyMode,particleDetail;
    }
    public static final class PlayerState {
        public int index,gold,lumber,foodCap,foodUsed,race,team;
        public int heroTokens,goldUpkeepRate,lumberUpkeepRate,goldGathered,lumberGathered;
        public float handicap;
        public boolean givesBounty,alliedVictory;
        public String name;
        public boolean[] alliances;
        /** Flattened rawcode/count pairs so the upgrade tree survives a reload. */
        public int[] techtreeUnlocked=new int[0],techtreeInProgress=new int[0],techtreeMaxAllowed=new int[0];
        public int[] disabledAbilities=new int[0];
    }
    public static final class MapConfigState {
        public boolean valid;
        public int localPlayerIndex=-1;
        /** Missing in older saves; those sessions use normal difficulty. */
        public int gameDifficulty=com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty.NORMAL.ordinal();
        public String gameMode="",mapName="";
        public int[] controller=new int[0],slotState=new int[0],color=new int[0],teamSlot=new int[0];
        public int[] racePref=new int[0],handicap=new int[0],aiDifficulty=new int[0];
        public String[] playerName=new String[0];
    }
    public static final class AbilityState { public int alias,level; }
    public static final class OrderState {
        public int abilityAlias,orderId,targetHandle;
        public float x,y;
        public boolean queued,point;
    }
    public static final class CooldownState {
        public int rawcode,startTick,expireTick;
    }
    public static final class UnitState {
        public int handle,typeId,playerIndex,teamColor,heroLevel,heroXp,skillPoints,userData;
        public float x,y,facing,life,mana;
        public boolean hidden,paused,invulnerable;
        public boolean dead,corpse,boneCorpse;
        public int deathTurnTick;
        public boolean constructing,constructingPaused,upgrading;
        public float constructionProgress;
        public int upgradeTypeId,workerHandle;
        public int[] buildQueue=new int[0],buildQueueTypes=new int[0];
        public boolean hasRally;
        public int rallyTargetHandle;
        public float rallyX,rallyY;
        public int carriedResourceType=-1,carriedResourceAmount;
        public int goldMineGold=-1;
        public List<AbilityState> abilities=new ArrayList<>();
        public List<OrderState> orders=new ArrayList<>();
        public List<CooldownState> cooldowns=new ArrayList<>();
        public int[] inventory=new int[0];
    }
    public static final class ItemState {
        public int handle,typeId,charges,userData;
        public float x,y,life;
        public boolean hidden,invulnerable,droppable,pawnable,dropOnDeath;
    }
    public static final class DestructableState {
        public int handle,typeId,variation,animation;
        public float x,y,z,facing,scale,life;
        public boolean hidden,invulnerable,blighted;
    }
    public static final class QuestState {
        public int handle;
        public String title,description,iconPath;
        public boolean required,completed,discovered,failed,enabled;
        public List<QuestItemState> items=new ArrayList<>();
    }
    public static final class QuestItemState { public int handle;public String description;public boolean completed; }
    public static final class FogState { public int player,width,height;public String bytes; }
}
