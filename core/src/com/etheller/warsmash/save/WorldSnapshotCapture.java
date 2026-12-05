package com.etheller.warsmash.save;

import java.io.*;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.*;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.util.*;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMinable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quests.*;

/** Snapshot is captured on the simulation thread between updates. */
public final class WorldSnapshotCapture {
    private WorldSnapshotCapture() { }
    public static String mapHash(DataSource source,String path)throws IOException {
        // External maps (Android MapPicker / -loadfile) live outside the MPQ data source and must still hash.
        if((path!=null)&&(path.startsWith("/")||path.matches("^[A-Za-z]:[\\\\/].*"))) {
            java.io.File file=new java.io.File(path);
            if(file.isFile())return hashOf(new FileInputStream(file));
        }
        try(InputStream stream=source.getResourceAsStream(path)) {
            if(stream==null)throw new IOException("找不到存档地图: "+path);
            return hashOf(stream);
        }
    }
    private static String hashOf(InputStream stream)throws IOException {
        try(InputStream input=stream) {
            MessageDigest digest=MessageDigest.getInstance("SHA-256");byte[] block=new byte[65536];int n;
            while((n=input.read(block))!=-1)digest.update(block,0,n);
            StringBuilder result=new StringBuilder();for(byte b:digest.digest())result.append(String.format(Locale.ROOT,"%02x",b&255));return result.toString();
        }catch(java.security.NoSuchAlgorithmException impossible){throw new IOException(impossible);}
    }
    public static SaveSnapshot capture(War3MapViewer viewer,GameCameraManager camera,String mapPath,String hash) {
        CSimulation simulation=viewer.simulation;SaveSnapshot snapshot=new SaveSnapshot();
        snapshot.header.mapPath=mapPath;snapshot.header.mapSha256=hash;
        snapshot.header.playerName=simulation.getPlayer(viewer.getLocalPlayerIndex()).getName();
        snapshot.header.localPlayerIndex=viewer.getLocalPlayerIndex();
        snapshot.header.gameSeconds=simulation.getGameTurnTick()*WarsmashConstants.SIMULATION_STEP_TIME;
        snapshot.header.gameTick=simulation.getGameTurnTick();
        captureMapConfig(viewer,snapshot.mapConfig);
        if(snapshot.mapConfig.mapName!=null&&!snapshot.mapConfig.mapName.isEmpty())snapshot.header.mapName=snapshot.mapConfig.mapName;
        CPlayer localPlayer=simulation.getPlayer(viewer.getLocalPlayerIndex());
        if(localPlayer!=null&&localPlayer.getRace()!=null) {
            com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManagerEntry raceEntry=WarsmashConstants.RACE_MANAGER.get(localPlayer.getRace());
            snapshot.header.playerRace=raceEntry==null?"":raceEntry.getKey();
        }
        snapshot.handleIdNext=simulation.getHandleIdAllocator().peekNextId();
        if(!(simulation.getSeededRandom() instanceof StatefulRandom))throw new IllegalStateException("RNG does not expose a portable state");
        snapshot.randomState=((StatefulRandom)simulation.getSeededRandom()).getState();snapshot.timeOfDay=simulation.getGameTimeOfDay();
        snapshot.terrainDncPath=viewer.getTerrainDncPath();snapshot.unitDncPath=viewer.getUnitDncPath();
        com.etheller.warsmash.viewer5.FogSettings fogSettings=viewer.worldScene.fogSettings;
        snapshot.terrainFogStyle=fogSettings.style.ordinal();snapshot.terrainFogStart=fogSettings.start;snapshot.terrainFogEnd=fogSettings.end;snapshot.terrainFogDensity=fogSettings.density;
        snapshot.terrainFogColor=new float[]{fogSettings.color.r,fogSettings.color.g,fogSettings.color.b,fogSettings.color.a};
        snapshot.camera=new float[]{camera.target.x,camera.target.y,camera.target.z,camera.horizontalAngle,camera.verticalAngle,camera.distance};
        snapshot.fogEnabled=simulation.isFogEnabled();snapshot.fogMaskEnabled=simulation.isFogMaskEnabled();
        copySettings(GameSettings.get(),snapshot.settings);
        for(int i=0;i<WarsmashConstants.MAX_PLAYERS;i++) {
            CPlayer player=simulation.getPlayer(i);SaveSnapshot.PlayerState state=new SaveSnapshot.PlayerState();
            state.index=i;state.name=player.getName();state.gold=player.getGold();state.lumber=player.getLumber();
            state.foodCap=player.getFoodCap();state.foodUsed=player.getFoodUsed();state.race=player.getRace()==null?0:player.getRace().getId();state.team=player.getTeam();
            state.heroTokens=player.getHeroTokens();
            state.goldUpkeepRate=player.getPlayerState(simulation,CPlayerState.GOLD_UPKEEP_RATE);
            state.lumberUpkeepRate=player.getPlayerState(simulation,CPlayerState.LUMBER_UPKEEP_RATE);
            state.goldGathered=player.getPlayerState(simulation,CPlayerState.GOLD_GATHERED);
            state.lumberGathered=player.getPlayerState(simulation,CPlayerState.LUMBER_GATHERED);
            state.givesBounty=player.getPlayerState(simulation,CPlayerState.GIVES_BOUNTY)!=0;
            state.alliedVictory=player.getPlayerState(simulation,CPlayerState.ALLIED_VICTORY)!=0;
            state.handicap=player.getHandicap();
            state.techtreeUnlocked=flatten(player.getTechtreeUnlockedForSave());
            state.techtreeInProgress=flatten(player.getTechtreeInProgressForSave());
            state.techtreeMaxAllowed=flatten(player.getTechtreeMaxAllowedForSave());
            state.disabledAbilities=aliases(player.getDisabledAbilitiesForSave());
            CAllianceType[] types=CAllianceType.values();state.alliances=new boolean[WarsmashConstants.MAX_PLAYERS*types.length];
            for(int j=0;j<WarsmashConstants.MAX_PLAYERS;j++)for(CAllianceType type:types)state.alliances[j*types.length+type.ordinal()]=player.hasAlliance(j,type);
            for(boolean afterUnits:new boolean[]{false,true})for(com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CFogModifier modifier:player.getFogModifiersForSave(afterUnits)) {
                SaveSnapshot.FogModifierState fm=new SaveSnapshot.FogModifierState();fm.player=i;fm.afterUnits=afterUnits;
                if(modifier instanceof com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CCircleFogModifier) {
                    com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CCircleFogModifier circle=(com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CCircleFogModifier)modifier;
                    fm.shape="circle";fm.state=circle.getState().ordinal();fm.enabled=circle.isEnabled();fm.x=circle.getX();fm.y=circle.getY();fm.radius=circle.getRadius();
                }else if(modifier instanceof com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CRectFogModifier) {
                    com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CRectFogModifier rect=(com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CRectFogModifier)modifier;
                    com.badlogic.gdx.math.Rectangle area=rect.getArea();fm.shape="rect";fm.state=rect.getState().ordinal();fm.enabled=rect.isEnabled();fm.x=area.x;fm.y=area.y;fm.width=area.width;fm.height=area.height;
                }else {snapshot.unsupportedJassHandleTypes.add("fogModifier:"+modifier.getClass().getSimpleName());continue;}
                snapshot.fogModifiers.add(fm);
            }
            snapshot.players.add(state);
            CPlayerFogOfWar fog=player.getFogOfWar();SaveSnapshot.FogState fs=new SaveSnapshot.FogState();fs.player=i;fs.width=fog.getWidth();fs.height=fog.getHeight();
            ByteBuffer buffer=fog.getFogOfWarBuffer().duplicate();buffer.clear();byte[] bytes=new byte[buffer.remaining()];buffer.get(bytes);fs.bytes=Base64.getEncoder().encodeToString(bytes);snapshot.fog.add(fs);
        }
        for(CUnit unit:simulation.getUnits()) {
            SaveSnapshot.UnitState state=new SaveSnapshot.UnitState();state.handle=unit.getHandleId();state.typeId=unit.getTypeId().getValue();state.playerIndex=unit.getPlayerIndex();
            state.teamColor=viewer.getRenderPeer(unit)==null?unit.getPlayerIndex():viewer.getRenderPeer(unit).getPlayerColorForSave();
            state.x=unit.getX();state.y=unit.getY();state.facing=unit.getFacing();state.life=unit.getLife();state.mana=unit.getMana();
            state.hidden=unit.isHidden();state.paused=unit.isPaused();state.invulnerable=unit.isInvulnerable();
            state.dead=unit.isDead();state.corpse=unit.isCorpse();state.boneCorpse=unit.isBoneCorpse();state.deathTurnTick=unit.getDeathTurnTickForSave();
            if(unit.isConstructingOrUpgrading()) {
                state.constructing=true;state.constructingPaused=unit.isConstructingPaused();state.constructionProgress=unit.getConstructionProgress();
                state.upgrading=unit.isUpgrading();
                if(unit.isUpgrading()&&unit.getUpgradeIdType()!=null)state.upgradeTypeId=unit.getUpgradeIdType().getValue();
                if(unit.getWorker()!=null)state.workerHandle=unit.getWorker().getHandleId();
            }
            state.buildQueue=buildQueueRawcodes(unit);state.buildQueueTypes=buildQueueTypes(unit);
            AbilityTarget rally=unit.getRallyPoint();
            if(rally instanceof CWidget){state.hasRally=true;state.rallyTargetHandle=((CWidget)rally).getHandleId();}
            else if(rally!=null){state.hasRally=true;state.rallyX=rally.getX();state.rallyY=rally.getY();}
            CAbilityHero hero=unit.getHeroData();if(hero!=null){state.heroLevel=hero.getHeroLevel();state.heroXp=hero.getXp();state.skillPoints=hero.getSkillPoints();}
            for(CAbility ability:unit.getAbilities()) {
                // Alias 0 has no rawcode text and cannot be looked up again; such internal
                // abilities are re-created by the unit type anyway.
                if(ability.getAlias()==null||ability.getAlias().getValue()==0||ability.getItem()!=null)continue;
                SaveSnapshot.AbilityState as=new SaveSnapshot.AbilityState();as.alias=ability.getAlias().getValue();as.level=ability instanceof CLevelingAbility?((CLevelingAbility)ability).getLevel():1;state.abilities.add(as);
                if(ability instanceof CAbilityHarvest) {
                    CAbilityHarvest harvest=(CAbilityHarvest)ability;
                    if(harvest.getCarriedResourceType()!=null){state.carriedResourceType=harvest.getCarriedResourceType().ordinal();state.carriedResourceAmount=harvest.getCarriedResourceAmount();}
                }
                if(ability instanceof CAbilityGoldMinable)state.goldMineGold=((CAbilityGoldMinable)ability).getGold();
                int expire=unit.getCooldownExpireTickForSave(ability.getAlias()),start=unit.getCooldownStartTickForSave(ability.getAlias());
                if(expire>simulation.getGameTurnTick()&&start>=0){SaveSnapshot.CooldownState cooldown=new SaveSnapshot.CooldownState();cooldown.rawcode=ability.getAlias().getValue();cooldown.startTick=start;cooldown.expireTick=expire;state.cooldowns.add(cooldown);}
            }
            CAbilityInventory inventory=unit.getInventoryData();if(inventory!=null){state.inventory=new int[inventory.getItemCapacity()];for(int j=0;j<state.inventory.length;j++){CItem item=inventory.getItemInSlot(j);state.inventory[j]=item==null?0:item.getHandleId();}}
            if(unit.getCurrentOrder()!=null)state.orders.add(order(simulation,unit.getCurrentOrder()));
            for(COrder order:unit.getOrderQueue())state.orders.add(order(simulation,order));snapshot.units.add(state);
        }
        for(CItem item:simulation.getItems()) {
            SaveSnapshot.ItemState state=new SaveSnapshot.ItemState();state.handle=item.getHandleId();state.typeId=item.getTypeId().getValue();state.x=item.getX();state.y=item.getY();state.life=item.getLife();
            state.charges=item.getCharges();state.userData=item.getUserData();state.hidden=item.isHidden();state.invulnerable=item.isInvulnerable();state.droppable=item.isDroppable();state.pawnable=item.isPawnable();state.dropOnDeath=item.isDropOnDeath();snapshot.items.add(state);
        }
        for(CDestructable destructable:simulation.getDestructables()) {
            SaveSnapshot.DestructableState state=new SaveSnapshot.DestructableState();state.handle=destructable.getHandleId();
            if(destructable.getTypeId()==null)throw new IllegalStateException("Destructable missing creation metadata: "+state.handle);
            state.typeId=destructable.getTypeId().getValue();state.x=destructable.getX();state.y=destructable.getY();state.z=destructable.getCreationZ();state.facing=destructable.getCreationFacing();state.scale=destructable.getCreationScale();state.variation=destructable.getCreationVariation();
            state.life=destructable.getLife();state.hidden=destructable.isHidden();state.invulnerable=destructable.isInvulnerable();state.blighted=destructable.isBlighted();
            com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable peer=viewer.getRenderPeer(destructable);state.animation=peer==null?-1:peer.getInstance().sequence;snapshot.destructables.add(state);
        }
        for(CQuest quest:simulation.getQuests()) {
            SaveSnapshot.QuestState state=new SaveSnapshot.QuestState();state.handle=quest.getHandleId();state.title=quest.getTitle();state.description=quest.getDescription();state.iconPath=quest.getIconPath();
            state.required=quest.isRequired();state.completed=quest.isCompleted();state.discovered=quest.isDiscovered();state.failed=quest.isFailed();state.enabled=quest.isEnabled();
            for(CQuestItem item:quest.getItems()){SaveSnapshot.QuestItemState qs=new SaveSnapshot.QuestItemState();qs.handle=item.getHandleId();qs.description=item.getDescription();qs.completed=item.isCompleted();state.items.add(qs);}snapshot.quests.add(state);
        }
        JassGlobalSnapshot.capture(simulation.getGlobalScope(),snapshot,simulation);
        snapshot.header.units=snapshot.units.size();snapshot.header.items=snapshot.items.size();snapshot.header.destructables=snapshot.destructables.size();snapshot.header.quests=snapshot.quests.size();return snapshot;
    }
    private static int[] flatten(Map<War3ID,Integer> values) {
        int[] result=new int[values.size()*2];int index=0;
        for(Map.Entry<War3ID,Integer> entry:values.entrySet()){result[index++]=entry.getKey().getValue();result[index++]=entry.getValue();}
        return result;
    }
    private static int[] aliases(Collection<War3ID> values) {
        int[] result=new int[values.size()];int index=0;
        for(War3ID value:values)result[index++]=value.getValue();
        return result;
    }
    private static int[] buildQueueRawcodes(CUnit unit) {
        War3ID[] queue=unit.getBuildQueue();List<Integer> values=new ArrayList<>();
        for(War3ID rawcode:queue){if(rawcode==null)break;values.add(rawcode.getValue());}
        int[] result=new int[values.size()];for(int i=0;i<result.length;i++)result[i]=values.get(i);return result;
    }
    private static int[] buildQueueTypes(CUnit unit) {
        CUnit.QueueItemType[] queue=unit.getBuildQueueTypes();List<Integer> values=new ArrayList<>();
        for(CUnit.QueueItemType type:queue){if(type==null)break;values.add(type.ordinal());}
        int[] result=new int[values.size()];for(int i=0;i<result.length;i++)result[i]=values.get(i);return result;
    }
    /** Captures the lobby configuration so a load can rebuild the same skirmish/campaign setup. */
    private static void captureMapConfig(War3MapViewer viewer,SaveSnapshot.MapConfigState state) {
        com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig config=viewer.getMapConfig();
        if(config==null)return;
        state.valid=true;state.mapName=config.getMapName();state.localPlayerIndex=viewer.getLocalPlayerIndex();
        state.gameDifficulty=(config.getGameDifficulty()==null
                ? com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty.NORMAL
                : config.getGameDifficulty()).ordinal();
        int players=WarsmashConstants.MAX_PLAYERS;
        state.controller=new int[players];state.slotState=new int[players];state.color=new int[players];state.teamSlot=new int[players];
        state.racePref=new int[players];state.aiDifficulty=new int[players];state.playerName=new String[players];
        for(int i=0;i<players;i++) {
            com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer player=config.getPlayer(i);
            if(player==null)continue;
            state.controller[i]=player.getController()==null?0:player.getController().ordinal();
            state.slotState[i]=player.getSlotState()==null?0:player.getSlotState().ordinal();
            state.color[i]=player.getColor();state.teamSlot[i]=player.getTeam();state.playerName[i]=player.getName();
            state.aiDifficulty[i]=player.getAIDifficulty()==null?-1:player.getAIDifficulty().ordinal();
            state.racePref[i]=-1;
            for(int j=0;j<WarsmashConstants.RACE_MANAGER.getEntryCount();j++) {
                com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManagerEntry entry=WarsmashConstants.RACE_MANAGER.get(j);
                com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRacePreference preference=WarsmashConstants.RACE_MANAGER.getRacePreferenceById(entry.getRacePrefId());
                if(preference!=null&&player.isRacePrefSet(preference)){state.racePref[i]=entry.getRacePrefId();break;}
            }
        }
    }
    private static SaveSnapshot.OrderState order(CSimulation simulation,COrder order) {
        SaveSnapshot.OrderState state=new SaveSnapshot.OrderState();state.orderId=order.getOrderId();state.queued=order.isQueued();CAbility ability=simulation.getAbility(order.getAbilityHandleId());
        state.abilityAlias=ability==null||ability.getAlias()==null?0:ability.getAlias().getValue();AbilityTarget target=order.getTarget(simulation);
        if(target instanceof CWidget)state.targetHandle=((CWidget)target).getHandleId();else if(target!=null){state.point=true;state.x=target.getX();state.y=target.getY();}return state;
    }
    private static void copySettings(GameSettings from,SaveSnapshot.SettingsState to) {
        to.enableMusic=from.enableMusic;to.enableSound=from.enableSound;to.musicVolume=from.musicVolume;to.sfxVolume=from.sfxVolume;
        to.enableUnitSpeech=from.enableUnitSpeech;to.enableAmbientSound=from.enableAmbientSound;to.alwaysShowHealthBars=from.alwaysShowHealthBars;
        to.showFps=from.showFps;to.hotkeyMode=from.hotkeyMode;to.cameraScrollSpeed=from.cameraScrollSpeed;to.enableLighting=from.enableLighting;
        to.enableDynamicShadows=from.enableDynamicShadows;to.particleDetail=from.particleDetail;to.showTouchToolbar=from.showTouchToolbar;
    }
}
