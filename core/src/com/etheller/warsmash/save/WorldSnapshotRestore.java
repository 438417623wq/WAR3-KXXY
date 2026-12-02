package com.etheller.warsmash.save;

import java.util.*;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.GlobalScopeAssignable;
import com.etheller.interpreter.ast.value.*;
import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.warsmash.util.*;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMinable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quests.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;

/**
 * Restores a {@link SaveSnapshot} into a freshly loaded map.
 *
 * <p>Ordering matters: player upgrades are restored before units so
 * {@code UnitData.applyPlayerUpgradesToUnit} sees the saved tech tree, and unit economy is
 * re-applied last so queue/food bookkeeping cannot skew the saved values.</p>
 */
public final class WorldSnapshotRestore {
    private WorldSnapshotRestore() { }
    public static void restore(SaveSnapshot snapshot,War3MapViewer viewer,GameCameraManager camera) {
        CSimulation simulation=viewer.simulation;GlobalScope globals=simulation.getGlobalScope();
        validate(snapshot,simulation);
        Map<Integer,Object> handles=new HashMap<>();
        List<String> divergences=new ArrayList<>();
        globals.setStateRestoreInProgress(true);
        try {
            viewer.deselect();simulation.clearWorldForStateRestore();viewer.clearItemRenderPeersForRestore();
            restorePlayerTech(snapshot,simulation);
            final HandleIdAllocator ids=simulation.getHandleIdAllocator();
            int handleDrift=0;
            for(SaveSnapshot.UnitState state:snapshot.units) {
                // Ask for the saved id so script code that compares GetHandleId values still matches.
                ids.forceNextId(state.handle);
                CUnit unit=simulation.createUnitForRestore(new War3ID(state.typeId),state.playerIndex,state.x,state.y,state.facing);
                ids.clearForcedId();
                if(unit==null)throw new IllegalStateException("Cannot restore unit type="+new War3ID(state.typeId));
                if(unit.getHandleId()!=state.handle)handleDrift++;
                handles.put(state.handle,unit);
                if(viewer.getRenderPeer(unit)!=null&&state.teamColor!=state.playerIndex)viewer.getRenderPeer(unit).setPlayerColor(state.teamColor);
                if(unit.getHeroData()!=null&&state.heroLevel>0) {
                    unit.getHeroData().setHeroLevel(simulation,unit,state.heroLevel,false);
                    unit.getHeroData().setXp(state.heroXp);unit.getHeroData().setSkillPoints(state.skillPoints);
                }
                Set<Integer> savedAliases=new HashSet<>();for(SaveSnapshot.AbilityState ability:state.abilities)savedAliases.add(ability.alias);
                for(CAbility ability:new ArrayList<>(unit.getAbilities()))if(ability.getAlias()!=null&&!savedAliases.contains(ability.getAlias().getValue()))unit.remove(simulation,ability);
                for(SaveSnapshot.AbilityState saved:state.abilities) {
                    if(saved.alias==0)continue;
                    CAbility existing=null;for(CAbility ability:unit.getAbilities())if(ability.getAlias()!=null&&ability.getAlias().getValue()==saved.alias){existing=ability;break;}
                    CAbilityType type;
                    try{type=simulation.getAbilityData().getAbilityType(new War3ID(saved.alias));}
                    catch(RuntimeException unsupported){System.err.println("[War3Save] UNRESTORED_ABILITY_ALIAS unit="+state.handle+" alias="+saved.alias+" reason="+unsupported.getMessage());continue;}
                    if(existing==null&&type!=null){existing=(CAbility)type.createAbility(simulation.getHandleIdAllocator().createId());unit.add(simulation,existing);}
                    if(saved.level>1&&existing instanceof CLevelingAbility&&type!=null)type.setLevel(simulation,unit,(CLevelingAbility)existing,saved.level);
                }
                // Death state bypasses the death pipeline: no kill events, no loot, no removal.
                unit.restoreLifeForSave(simulation,state.life);
                unit.setMana(state.mana);unit.setHidden(state.hidden);unit.setPaused(state.paused);unit.setInvulnerable(state.invulnerable);
                if(state.dead||state.corpse||state.boneCorpse)unit.restoreDeathStateForSave(state.corpse||state.dead,state.boneCorpse,state.deathTurnTick);
                restoreConstruction(state,unit,simulation,handles);
                restoreAbilityPayload(state,unit);
                if(state.hasRally)engineRally(unit,state,handles);
                restoreBuildQueue(state,unit,simulation);
            }
            for(SaveSnapshot.ItemState state:snapshot.items) {
                ids.forceNextId(state.handle);
                CItem item=simulation.createItem(new War3ID(state.typeId),state.x,state.y);
                ids.clearForcedId();
                if(item.getHandleId()!=state.handle)handleDrift++;
                handles.put(state.handle,item);
                item.setCharges(state.charges);item.setUserData(state.userData);item.setLife(simulation,state.life);item.setInvulernable(state.invulnerable);
                item.setDroppable(state.droppable);item.setPawnable(state.pawnable);item.setDropOnDeath(state.dropOnDeath);item.setHidden(false);
            }
            for(SaveSnapshot.UnitState state:snapshot.units) {
                CUnit unit=(CUnit)handles.get(state.handle);CAbilityInventory inventory=unit.getInventoryData();
                if(inventory!=null)for(int i=0;i<state.inventory.length;i++)if(state.inventory[i]!=0) {
                    CItem item=(CItem)handles.get(state.inventory[i]);
                    int slot=inventory.giveItem(simulation,unit,item,i,false);
                    if(slot!=i)divergences.add("inventory unit="+state.handle+" slot="+i);
                }
                // Inventory bonuses may change max life/mana; restore values after attaching items.
                unit.restoreLifeForSave(simulation,state.life);unit.setMana(state.mana);
            }
            for(SaveSnapshot.ItemState state:snapshot.items)((CItem)handles.get(state.handle)).setHidden(state.hidden);
            for(SaveSnapshot.DestructableState state:snapshot.destructables) {
                ids.forceNextId(state.handle);
                CDestructable dest=simulation.createDestructableZ(new War3ID(state.typeId),state.x,state.y,state.z,state.facing,state.scale,state.variation);
                ids.clearForcedId();
                if(dest.getHandleId()!=state.handle)handleDrift++;
                handles.put(state.handle,dest);dest.setLife(simulation,state.life);dest.setHidden(state.hidden);dest.setInvulnerable(state.invulnerable);dest.setBlighted(state.blighted);
                if(viewer.getRenderPeer(dest)!=null&&state.animation>=0)viewer.getRenderPeer(dest).getInstance().setSequence(state.animation);
            }
            for(SaveSnapshot.QuestState state:snapshot.quests) {
                ids.forceNextId(state.handle);
                CQuest quest=simulation.createQuest();
                ids.clearForcedId();
                if(quest.getHandleId()!=state.handle)handleDrift++;
                handles.put(state.handle,quest);quest.setTitle(state.title);quest.setDescription(state.description);quest.setIconPath(state.iconPath);
                quest.setRequired(state.required);quest.setCompleted(state.completed);quest.setDiscovered(state.discovered);quest.setFailed(state.failed);quest.setEnabled(state.enabled);
                for(SaveSnapshot.QuestItemState saved:state.items){
                    ids.forceNextId(saved.handle);
                    CQuestItem item=quest.createItem(ids.createId());
                    ids.clearForcedId();
                    if(item.getHandleId()!=saved.handle)handleDrift++;
                    handles.put(saved.handle,item);item.setDescription(saved.description);item.setCompleted(saved.completed);
                }
            }
            restoreAlliancesAndFog(snapshot,simulation);
            for(SaveSnapshot.FogState saved:snapshot.fog) {
                CPlayerFogOfWar fog=simulation.getPlayer(saved.player).getFogOfWar();byte[] bytes=Base64.getDecoder().decode(saved.bytes);java.nio.ByteBuffer target=fog.getFogOfWarBuffer();for(int i=0;i<bytes.length;i++)target.put(i,bytes[i]);
            }
            simulation.setFogEnabled(snapshot.fogEnabled);simulation.setFogMaskEnabled(snapshot.fogMaskEnabled);simulation.setGameTimeOfDay(snapshot.timeOfDay);
            simulation.finishWorldStateRestore(snapshot.header.gameTick);
            viewer.restartFogTimersAfterRestore();
            ((StatefulRandom)simulation.getSeededRandom()).restoreState(snapshot.randomState);
            // Queue bookkeeping (food, hero revive) runs during unit restore, so re-apply exact economy now.
            restorePlayerEconomy(snapshot,simulation);
            for(SaveSnapshot.UnitState state:snapshot.units) {
                CUnit unit=(CUnit)handles.get(state.handle);boolean queued=false;
                for(SaveSnapshot.OrderState saved:state.orders) {
                    CAbility ability=null;for(CAbility candidate:unit.getAbilities())if(candidate.getAlias()!=null&&candidate.getAlias().getValue()==saved.abilityAlias){ability=candidate;break;}
                    if(ability==null){System.err.println("[War3Save] UNRESTORED_ORDER unit="+state.handle+" ability="+saved.abilityAlias);continue;}
                    COrder order;
                    if(saved.targetHandle!=0){CWidget target=(CWidget)handles.get(saved.targetHandle);if(target==null){divergences.add("order target unit="+state.handle);continue;}order=new COrderTargetWidget(ability.getHandleId(),saved.orderId,target.getHandleId(),queued);}
                    else if(saved.point)order=new COrderTargetPoint(ability.getHandleId(),saved.orderId,new AbilityPointTarget(saved.x,saved.y),queued);
                    else order=new COrderNoTarget(ability.getHandleId(),saved.orderId,queued);
                    unit.order(simulation,order,queued);queued=true;
                }
            }
            JassGlobalSnapshot.restore(globals,snapshot,handles,simulation);
            if(snapshot.terrainDncPath!=null&&!snapshot.terrainDncPath.isEmpty())viewer.setDayNightModels(snapshot.terrainDncPath,snapshot.unitDncPath);
            viewer.worldScene.fogSettings.setStyleByIndex(snapshot.terrainFogStyle);
            viewer.worldScene.fogSettings.start=snapshot.terrainFogStart;viewer.worldScene.fogSettings.end=snapshot.terrainFogEnd;viewer.worldScene.fogSettings.density=snapshot.terrainFogDensity;
            if(snapshot.terrainFogColor!=null&&snapshot.terrainFogColor.length==4)viewer.worldScene.fogSettings.color=new com.badlogic.gdx.graphics.Color(snapshot.terrainFogColor[0],snapshot.terrainFogColor[1],snapshot.terrainFogColor[2],snapshot.terrainFogColor[3]);
            camera.restoreSnapshot(snapshot.camera);
            simulation.getHandleIdAllocator().reserveUpTo(snapshot.handleIdNext);
            // Verification is diagnostic only: a small divergence must never destroy a loaded game.
            int unitMismatch=0,heroMismatch=0,inventoryMismatch=0,inventoryItems=0;
            for(SaveSnapshot.UnitState state:snapshot.units) {
                CUnit unit=(CUnit)handles.get(state.handle);
                if(Math.abs(unit.getX()-state.x)>0.5f||Math.abs(unit.getY()-state.y)>0.5f
                        ||Math.abs(unit.getLife()-state.life)>0.5f||Math.abs(unit.getMana()-state.mana)>0.5f)unitMismatch++;
                if(unit.getHeroData()!=null&&(unit.getHeroData().getHeroLevel()!=state.heroLevel||unit.getHeroData().getSkillPoints()!=state.skillPoints))heroMismatch++;
                CAbilityInventory inventory=unit.getInventoryData();
                for(int slot=0;slot<state.inventory.length;slot++) {
                    CItem expected=(CItem)handles.get(state.inventory[slot]);
                    if(inventory==null||inventory.getItemInSlot(slot)!=expected)inventoryMismatch++;
                    if(expected!=null)inventoryItems++;
                }
            }
            int countMismatch=(simulation.getUnits().size()!=snapshot.units.size()?1:0)
                    +(simulation.getItems().size()!=snapshot.items.size()?1:0)
                    +(simulation.getQuests().size()!=snapshot.quests.size()?1:0);
            System.out.println("[War3Save] HANDLE_ID_STABILITY restored="
                    +(snapshot.units.size()+snapshot.items.size()+snapshot.destructables.size()+snapshot.quests.size())
                    +" drift="+handleDrift+" watermark="+ids.peekNextId()+" savedWatermark="+snapshot.handleIdNext);
            System.out.println("[War3Save] RESTORE_COMPARE units="+snapshot.units.size()+" items="+snapshot.items.size()
                    +" quests="+snapshot.quests.size()+" inventoryItems="+inventoryItems+" unitMismatch="+unitMismatch
                    +" heroMismatch="+heroMismatch+" inventoryMismatch="+inventoryMismatch+" countMismatch="+countMismatch
                    +" divergences="+divergences.size()+(divergences.isEmpty()?"":" "+divergences));
        }
        finally {globals.setStateRestoreInProgress(false);}
    }

    private static void restorePlayerTech(SaveSnapshot snapshot,CSimulation simulation) {
        for(SaveSnapshot.PlayerState state:snapshot.players) {
            CPlayer player=simulation.getPlayer(state.index);
            player.clearTechtreeForSaveRestore();player.clearDisabledAbilitiesForSaveRestore();
            for(int i=0;i+1<state.techtreeUnlocked.length;i+=2)player.setTechtreeUnlocked(simulation,new War3ID(state.techtreeUnlocked[i]),state.techtreeUnlocked[i+1]);
            for(int i=0;i+1<state.techtreeInProgress.length;i+=2)player.setTechtreeInProgressForSave(new War3ID(state.techtreeInProgress[i]),state.techtreeInProgress[i+1]);
            for(int i=0;i+1<state.techtreeMaxAllowed.length;i+=2)player.setTechtreeMaxAllowed(new War3ID(state.techtreeMaxAllowed[i]),state.techtreeMaxAllowed[i+1]);
            for(int rawcode:state.disabledAbilities)player.setAbilityDisabledForSaveRestore(new War3ID(rawcode),true);
            if(state.handicap>0)player.setHandicap(state.handicap);
        }
    }

    private static void restorePlayerEconomy(SaveSnapshot snapshot,CSimulation simulation) {
        for(SaveSnapshot.PlayerState state:snapshot.players) {
            CPlayer player=simulation.getPlayer(state.index);
            player.setName(state.name);player.setTeam(state.team);
            player.setGold(state.gold);player.setLumber(state.lumber);player.setFoodCap(state.foodCap);player.setFoodUsed(state.foodUsed);
            player.setHeroTokens(state.heroTokens);
            player.setPlayerState(simulation,CPlayerState.GOLD_UPKEEP_RATE,state.goldUpkeepRate);
            player.setPlayerState(simulation,CPlayerState.LUMBER_UPKEEP_RATE,state.lumberUpkeepRate);
            player.setPlayerState(simulation,CPlayerState.GOLD_GATHERED,state.goldGathered);
            player.setPlayerState(simulation,CPlayerState.LUMBER_GATHERED,state.lumberGathered);
            player.setPlayerState(simulation,CPlayerState.GIVES_BOUNTY,state.givesBounty?1:0);
            player.setPlayerState(simulation,CPlayerState.ALLIED_VICTORY,state.alliedVictory?1:0);
        }
    }

    private static void restoreAlliancesAndFog(SaveSnapshot snapshot,CSimulation simulation) {
        for(SaveSnapshot.PlayerState state:snapshot.players) {
            CPlayer player=simulation.getPlayer(state.index);
            CAllianceType[] types=CAllianceType.values();
            for(int other=0;other<WarsmashConstants.MAX_PLAYERS;other++)for(CAllianceType type:types)player.setAlliance(simulation.getPlayer(other),type,state.alliances[other*types.length+type.ordinal()]);
        }
        for(int i=0;i<WarsmashConstants.MAX_PLAYERS;i++)simulation.getPlayer(i).clearFogModifiersForRestore(simulation);
        for(SaveSnapshot.FogModifierState saved:snapshot.fogModifiers) {
            com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CFogModifier modifier;
            com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState state=com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState.values()[saved.state];
            if("circle".equals(saved.shape))modifier=new com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CCircleFogModifier(state,saved.radius,saved.x,saved.y);
            else modifier=new com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CRectFogModifier(state,new com.badlogic.gdx.math.Rectangle(saved.x,saved.y,saved.width,saved.height));
            modifier.setEnabled(saved.enabled);simulation.getPlayer(saved.player).addFogModifer(simulation,modifier,saved.afterUnits);
        }
    }

    private static void restoreConstruction(SaveSnapshot.UnitState state,CUnit unit,CSimulation simulation,Map<Integer,Object> handles) {
        if(!state.constructing)return;
        War3ID upgrade=state.upgrading&&state.upgradeTypeId!=0?new War3ID(state.upgradeTypeId):null;
        unit.restoreConstructionForSave(true,upgrade,state.constructionProgress,state.constructingPaused);
        if(state.workerHandle!=0&&handles.get(state.workerHandle) instanceof CUnit)unit.setWorker((CUnit)handles.get(state.workerHandle),false);
    }

    private static void restoreAbilityPayload(SaveSnapshot.UnitState state,CUnit unit) {
        for(SaveSnapshot.CooldownState saved:state.cooldowns)unit.restoreCooldownForSave(new War3ID(saved.rawcode),saved.startTick,saved.expireTick);
        for(CAbility ability:unit.getAbilities()) {
            if(ability.getAlias()==null)continue;
            int alias=ability.getAlias().getValue();
            if(unit.getInventoryData()!=null&&ability.getItem()!=null)continue;
            if(state.goldMineGold>=0&&ability instanceof CAbilityGoldMinable)((CAbilityGoldMinable)ability).setGold(state.goldMineGold);
            if(state.carriedResourceType>=0&&ability instanceof CAbilityHarvest) {
                ResourceType[] types=ResourceType.values();
                if(state.carriedResourceType<types.length)((CAbilityHarvest)ability).setCarriedResources(types[state.carriedResourceType],state.carriedResourceAmount);
            }
        }
    }

    private static void engineRally(CUnit unit,SaveSnapshot.UnitState state,Map<Integer,Object> handles) {
        Object target=state.rallyTargetHandle==0?null:handles.get(state.rallyTargetHandle);
        if(target instanceof CWidget)unit.setRallyPoint((CWidget)target);
        else if(state.rallyTargetHandle==0)unit.setRallyPoint(new AbilityPointTarget(state.rallyX,state.rallyY));
    }

    private static void restoreBuildQueue(SaveSnapshot.UnitState state,CUnit unit,CSimulation simulation) {
        if(state.buildQueue.length==0)return;
        CUnit.QueueItemType[] types=CUnit.QueueItemType.values();
        for(int i=0;i<state.buildQueue.length&&i<state.buildQueueTypes.length;i++) {
            if(state.buildQueue[i]==0||state.buildQueueTypes[i]<0||state.buildQueueTypes[i]>=types.length)continue;
            unit.setBuildQueueItem(simulation,i,new War3ID(state.buildQueue[i]),types[state.buildQueueTypes[i]]);
        }
    }

    public static void validate(SaveSnapshot snapshot,CSimulation simulation) {
        if(snapshot.header.gameTick<0||snapshot.camera==null||snapshot.camera.length!=6||snapshot.players.size()!=WarsmashConstants.MAX_PLAYERS)throw new IllegalArgumentException("存档会话字段无效");
        for(float value:snapshot.camera)if(!Float.isFinite(value))throw new IllegalArgumentException("存档相机无效");
        Set<Integer> ids=new HashSet<>();
        for(SaveSnapshot.UnitState unit:snapshot.units){if(!ids.add(unit.handle)||unit.playerIndex<0||unit.playerIndex>=WarsmashConstants.MAX_PLAYERS||!Float.isFinite(unit.x)||!Float.isFinite(unit.y)||unit.inventory==null)throw new IllegalArgumentException("存档单位字段无效");}
        for(SaveSnapshot.UnitState unit:snapshot.units) {
            if(simulation.getUnitData().getUnitType(new War3ID(unit.typeId))==null)throw new IllegalArgumentException("未知单位类型: "+new War3ID(unit.typeId));
            for(int item:unit.inventory)if(item!=0&&snapshot.items.stream().noneMatch(saved->saved.handle==item))throw new IllegalArgumentException("存档背包物品缺失");
            for(SaveSnapshot.AbilityState ability:unit.abilities)if(ability.level<1)throw new IllegalArgumentException("存档技能等级无效");
        }
        for(SaveSnapshot.ItemState item:snapshot.items)if(!ids.add(item.handle))throw new IllegalArgumentException("存档物品句柄重复");
        for(SaveSnapshot.DestructableState dest:snapshot.destructables)if(!ids.add(dest.handle))throw new IllegalArgumentException("存档可破坏物句柄重复");
        for(SaveSnapshot.FogState fog:snapshot.fog){CPlayerFogOfWar live=simulation.getPlayer(fog.player).getFogOfWar();if(fog.width!=live.getWidth()||fog.height!=live.getHeight()||Base64.getDecoder().decode(fog.bytes).length!=live.getFogOfWarBuffer().capacity())throw new IllegalArgumentException("存档迷雾尺寸不一致");}
        Set<Integer> playerIds=new HashSet<>();
        for(SaveSnapshot.PlayerState player:snapshot.players)if(player.index<0||player.index>=WarsmashConstants.MAX_PLAYERS||!playerIds.add(player.index))throw new IllegalArgumentException("存档玩家索引无效");
        for(SaveSnapshot.FogModifierState modifier:snapshot.fogModifiers)if(modifier.player<0||modifier.player>=WarsmashConstants.MAX_PLAYERS||modifier.state<0||modifier.state>=com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState.values().length||!("circle".equals(modifier.shape)||"rect".equals(modifier.shape)))throw new IllegalArgumentException("存档迷雾 modifier 无效");
        for(SaveSnapshot.GlobalState state:snapshot.globals) {
            GlobalScopeAssignable global=simulation.getGlobalScope().getAssignableGlobal(state.name);
            if(global==null||state.type==null||state.index< -1||state.index>=com.etheller.interpreter.ast.util.JassSettings.MAX_ARRAY_SIZE
                    ||state.index>=0&&!(global.getValue() instanceof ArrayJassValue))throw new IllegalArgumentException("存档 JASS 全局字段无效: "+state.name);
        }
        for(SaveSnapshot.PlayerState player:snapshot.players)if(player.alliances==null||player.alliances.length!=WarsmashConstants.MAX_PLAYERS*CAllianceType.values().length)throw new IllegalArgumentException("存档同盟矩阵无效");
    }
}
