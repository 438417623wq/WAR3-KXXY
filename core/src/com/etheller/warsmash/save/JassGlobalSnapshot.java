package com.etheller.warsmash.save;

import java.util.*;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.scope.*;
import com.etheller.interpreter.ast.value.*;
import com.etheller.interpreter.ast.util.*;
import com.etheller.warsmash.parsers.jass.triggers.LocationJass;
import com.etheller.warsmash.parsers.jass.triggers.UnitGroup;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quests.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CHashtable;

/**
 * Portable scalar globals, sparse arrays, and the aggregate handles a script can hold on to.
 *
 * <p>Scalars travel as themselves. {@code unit}/{@code item}/{@code destructable}/{@code quest}
 * handles travel as their handle id and are resolved through the map the world restore builds.
 * {@code group}, {@code force}, {@code rect}, {@code location}, {@code timer} and {@code hashtable}
 * have no handle id of their own, so they get a synthetic negative id, one record each, and are
 * rebuilt before the globals that point at them. {@code trigger}, {@code boolexpr} and the other
 * code-backed handles stay explicitly unsupported: their bodies are JASS closures that cannot be
 * re-created from data, and pretending otherwise would silently break scripts.</p>
 */
public final class JassGlobalSnapshot {
    private static final List<String> CONSTANT_TYPES=java.util.Arrays.asList("race","racepreference",
            "alliancetype","mapcontrol","playerslotstate","playercolor","camerafield","fogstate","gametype",
            "gamespeed","gamedifficulty","texmapflags","blendmode","playerstate","unitstate","eventid","gameevent",
            "playerevent","playerunitevent","unitevent","widgetevent","limitop","soundtype","volumegroup",
            "attacktype","damagetype","weapontype","unittype","itemtype","version");
    private JassGlobalSnapshot() { }

    public static void capture(GlobalScope scope,SaveSnapshot snapshot,CSimulation simulation) {
        Map<String,Integer> unsupported=new TreeMap<>();
        Map<Object,Integer> aggregateIds=new IdentityHashMap<>();
        // Synthetic ids for aggregates without a handle of their own. They stay below -1 so the
        // "-1 means the object is gone" sentinel and real positive handle ids remain unambiguous.
        int[] nextSynthetic={-2};
        for(Map.Entry<String,GlobalScopeAssignable> global:scope.getGlobalsForSave().entrySet()) {
            JassValue value=global.getValue().getValue();
            if(value instanceof ArrayJassValue) {
                snapshot.globalArrays.add(global.getKey());ArrayJassValue array=(ArrayJassValue)value;
                for(int i=0;i<JassSettings.MAX_ARRAY_SIZE;i++) {
                    JassValue entry=array.get(i);if(isDefault(entry))continue;
                    snapshot.globals.add(capture(global.getKey(),i,entry,unsupported,snapshot,aggregateIds,nextSynthetic,simulation));
                }
            }else snapshot.globals.add(capture(global.getKey(),-1,value,unsupported,snapshot,aggregateIds,nextSynthetic,simulation));
        }
        Set<Integer> liveHandles=new HashSet<>();
        for(SaveSnapshot.UnitState state:snapshot.units)liveHandles.add(state.handle);
        for(SaveSnapshot.ItemState state:snapshot.items)liveHandles.add(state.handle);
        for(SaveSnapshot.DestructableState state:snapshot.destructables)liveHandles.add(state.handle);
        for(SaveSnapshot.QuestState state:snapshot.quests){liveHandles.add(state.handle);for(SaveSnapshot.QuestItemState item:state.items)liveHandles.add(item.handle);}
        // Aggregates that own a real handle id are live objects too; without this the "removed"
        // sweep below would null out every group/timer/location global.
        for(SaveSnapshot.JassHandleState record:snapshot.jassHandles)liveHandles.add(record.handleId);
        for(SaveSnapshot.GlobalState state:snapshot.globals)if(state.type.startsWith("handle:")&&state.handleId>0&&!liveHandles.contains(state.handleId)) {
            unsupported.merge("removed:"+state.type.substring(7),1,Integer::sum);state.handleId=-1;
        }
        snapshot.unsupportedJassHandles=unsupported.values().stream().mapToInt(Integer::intValue).sum();
        for(Map.Entry<String,Integer> entry:unsupported.entrySet())snapshot.unsupportedJassHandleTypes.add(entry.getKey()+"="+entry.getValue());
        snapshot.header.jassGlobalsRestored=true;
        snapshot.header.warning=snapshot.unsupportedJassHandles==0?"活动线程未恢复，剧情续接可能不完整"
                :"部分 JASS 句柄、活动线程未恢复，剧情续接可能不完整";
    }
    private static boolean isDefault(JassValue value) {
        return value==null || value instanceof IntegerJassValue&&((IntegerJassValue)value).getValue()==0
                ||value instanceof RealJassValue&&((RealJassValue)value).getValue()==0
                ||value instanceof BooleanJassValue&&!((BooleanJassValue)value).getValue()
                ||value instanceof StringJassValue&&((StringJassValue)value).getValue()==null
                ||value instanceof HandleJassValue&&((HandleJassValue)value).getJavaValue()==null;
    }
    private static SaveSnapshot.GlobalState capture(String name,int index,JassValue value,Map<String,Integer> unsupported,
            SaveSnapshot snapshot,Map<Object,Integer> aggregateIds,int[] nextSynthetic,CSimulation simulation) {
        SaveSnapshot.GlobalState state=new SaveSnapshot.GlobalState();state.name=name;state.index=index;
        if(value instanceof IntegerJassValue){state.type="integer";state.integerValue=((IntegerJassValue)value).getValue();}
        else if(value instanceof RealJassValue){state.type="real";state.realValue=((RealJassValue)value).getValue();}
        else if(value instanceof BooleanJassValue){state.type="boolean";state.booleanValue=((BooleanJassValue)value).getValue();}
        else if(value instanceof StringJassValue){state.type="string";state.stringValue=((StringJassValue)value).getValue();}
        else if(value instanceof HandleJassValue) {
            HandleJassValue handle=(HandleJassValue)value;Object object=handle.getJavaValue();state.type="handle:"+handle.getType().getName();
            if(object==null)state.handleId=0;
            else if(object instanceof CPlayer){state.type="player";state.handleId=((CPlayer)object).getId();}
            else if(object instanceof Enum||CONSTANT_TYPES.contains(handle.getType().getName())){state.type="constant";}
            else if(object instanceof CUnit||object instanceof CItem||object instanceof CDestructable||object instanceof CQuest||object instanceof CQuestItem)state.handleId=((CHandle)object).getHandleId();
            else if(isAggregate(object))state.handleId=captureAggregate(object,snapshot,aggregateIds,nextSynthetic,unsupported,simulation);
            else {state.handleId=-1;unsupported.merge(handle.getType().getName(),1,Integer::sum);}
        }else if(value==null)state.type="null";
        else {state.type="unrestored";unsupported.merge(value.getClass().getSimpleName(),1,Integer::sum);}
        return state;
    }
    private static boolean isAggregate(Object object) {
        if(object instanceof UnitGroup||object instanceof Rectangle||object instanceof LocationJass
                ||object instanceof CTimerJass||object instanceof CHashtable)return true;
        if(!(object instanceof List))return false;
        for(Object entry:(List<?>)object)if(!(entry instanceof CPlayerJass))return false;
        return true;
    }
    private static int captureAggregate(Object object,SaveSnapshot snapshot,Map<Object,Integer> aggregateIds,
            int[] nextSynthetic,Map<String,Integer> unsupported,CSimulation simulation) {
        Integer known=aggregateIds.get(object);
        if(known!=null)return known;
        int id=object instanceof CHandle?((CHandle)object).getHandleId():nextSynthetic[0]--;aggregateIds.put(object,id);
        SaveSnapshot.JassHandleState record=new SaveSnapshot.JassHandleState();record.handleId=id;snapshot.jassHandles.add(record);
        if(object instanceof UnitGroup) {
            record.type="group";List<Integer> members=new ArrayList<>();
            for(CUnit unit:(UnitGroup)object)if(unit!=null)members.add(unit.getHandleId());
            record.members=members.stream().mapToInt(Integer::intValue).toArray();
        }
        else if(object instanceof Rectangle) {
            Rectangle rect=(Rectangle)object;record.type="rect";record.x=rect.x;record.y=rect.y;record.width=rect.width;record.height=rect.height;
        }
        else if(object instanceof LocationJass) {
            LocationJass location=(LocationJass)object;record.type="location";record.x=location.getX();record.y=location.getY();
        }
        else if(object instanceof CTimerJass) {
            CTimerJass timer=(CTimerJass)object;record.type="timer";record.timeoutTime=timer.getTimeoutTime();
            record.repeats=timer.isRepeats();record.running=timer.isRunning();
            record.remainingTime=record.running?timer.getRemaining(simulation):0;
        }
        else if(object instanceof CHashtable) {
            record.type="hashtable";
            for(Map.Entry<Integer,Map<Integer,Object>> parent:((CHashtable)object).getCells().entrySet())
                for(Map.Entry<Integer,Object> child:parent.getValue().entrySet()) {
                    SaveSnapshot.HashEntryState entry=new SaveSnapshot.HashEntryState();
                    entry.parentKey=parent.getKey();entry.childKey=child.getKey();
                    describeHashValue(child.getValue(),entry,snapshot,aggregateIds,nextSynthetic,unsupported,simulation);
                    record.hashEntries.add(entry);
                }
        }
        else {
            record.type="force";List<Integer> members=new ArrayList<>();
            for(Object member:(List<?>)object)if(member instanceof CPlayerJass)members.add(((CPlayerJass)member).getId());
            record.members=members.stream().mapToInt(Integer::intValue).toArray();
        }
        return id;
    }
    private static void describeHashValue(Object value,SaveSnapshot.HashEntryState entry,SaveSnapshot snapshot,
            Map<Object,Integer> aggregateIds,int[] nextSynthetic,Map<String,Integer> unsupported,CSimulation simulation) {
        if(value==null){entry.type="null";}
        else if(value instanceof CUnit||value instanceof CItem||value instanceof CDestructable||value instanceof CQuest||value instanceof CQuestItem){entry.type="handle";entry.handleId=((CHandle)value).getHandleId();}
        else if(value instanceof CPlayer){entry.type="player";entry.handleId=((CPlayer)value).getId();}
        else if(value instanceof Integer){entry.type="integer";entry.integerValue=(Integer)value;}
        else if(value instanceof Float||value instanceof Double){entry.type="real";entry.realValue=((Number)value).doubleValue();}
        else if(value instanceof Boolean){entry.type="boolean";entry.booleanValue=(Boolean)value;}
        else if(value instanceof String){entry.type="string";entry.stringValue=(String)value;}
        else if(isAggregate(value)){entry.type="handle";entry.handleId=captureAggregate(value,snapshot,aggregateIds,nextSynthetic,unsupported,simulation);}
        else {entry.type="null";unsupported.merge("hashtable:"+value.getClass().getSimpleName(),1,Integer::sum);}
    }

    public static void restore(GlobalScope scope,SaveSnapshot snapshot,Map<Integer,Object> handles,CSimulation simulation) {
        restoreAggregates(snapshot,handles,simulation);
        for(String name:snapshot.globalArrays) {
            GlobalScopeAssignable global=scope.getAssignableGlobal(name);
            if(global==null||!(global.getValue() instanceof ArrayJassValue))throw new IllegalArgumentException("JASS array missing: "+name);
            ArrayJassValue array=(ArrayJassValue)global.getValue();JassValue empty=array.getType().getPrimitiveType().getNullValue();
            for(int i=0;i<JassSettings.MAX_ARRAY_SIZE;i++)array.set(scope,i,empty);
        }
        for(SaveSnapshot.GlobalState state:snapshot.globals) {
            GlobalScopeAssignable global=scope.getAssignableGlobal(state.name);
            if(global==null)throw new IllegalArgumentException("JASS global missing: "+state.name);
            JassType type=state.index<0?global.getType():((ArrayJassValue)global.getValue()).getType().getPrimitiveType();
            JassValue value;
            switch(state.type) {
            case "integer":value=IntegerJassValue.of(state.integerValue);break;
            case "real":value=RealJassValue.of(state.realValue);break;
            case "boolean":value=BooleanJassValue.of(state.booleanValue);break;
            case "string":value=StringJassValue.of(state.stringValue);break;
            case "player":value=new HandleJassValue((HandleJassType)type,simulation.getPlayer(state.handleId));break;
            case "constant":continue;
            case "unrestored":value=type.getNullValue();break;
            case "null":value=type.getNullValue();break;
            default:
                if(!state.type.startsWith("handle:"))throw new IllegalArgumentException("Unknown JASS save type: "+state.type);
                // 0 = declared null, -1 = the object was already gone when the save was written.
                Object object=(state.handleId==0||state.handleId==-1)?null:handles.get(state.handleId);
                if(state.handleId!=0&&state.handleId!=-1&&object==null)throw new IllegalStateException("Unmapped saved JASS handle "+state.name+"="+state.handleId);
                value=new HandleJassValue((HandleJassType)type,object);
            }
            if(state.index<0)global.setValue(value);else ((ArrayJassValue)global.getValue()).set(scope,state.index,value);
        }
        System.err.println("[War3Save] JASS_GLOBALS_RESTORED entries="+snapshot.globals.size()+" arrays="+snapshot.globalArrays.size()
                +" aggregates="+snapshot.jassHandles.size()+" unsupportedHandles="+snapshot.unsupportedJassHandles
                +" types="+snapshot.unsupportedJassHandleTypes+" sleepingThreadsCleared=true");
    }

    private static void restoreAggregates(SaveSnapshot snapshot,Map<Integer,Object> handles,CSimulation simulation) {
        int hashEntries=0,skippedMembers=0;
        for(SaveSnapshot.JassHandleState record:snapshot.jassHandles) {
            switch(record.type) {
            case "group": {
                UnitGroup group=new UnitGroup(record.handleId);
                for(int member:record.members) {
                    if(handles.get(member) instanceof CUnit)group.add((CUnit)handles.get(member));else skippedMembers++;
                }
                handles.put(record.handleId,group);break;
            }
            case "force": {
                List<CPlayerJass> force=new ArrayList<>();
                for(int member:record.members)if(member>=0&&member<WarsmashConstants.MAX_PLAYERS)force.add(simulation.getPlayer(member));else skippedMembers++;
                handles.put(record.handleId,force);break;
            }
            case "rect":handles.put(record.handleId,new Rectangle(record.x,record.y,record.width,record.height));break;
            case "location":handles.put(record.handleId,new LocationJass(record.x,record.y,record.handleId));break;
            case "timer": {
                CTimerJass timer=new CTimerJass(record.handleId);
                timer.setRepeats(record.repeats);
                if(record.running) {
                    float remaining=record.remainingTime>0?record.remainingTime:record.timeoutTime;
                    if(record.repeats)timer.startRepeatingTimerWithDelay(simulation,remaining);
                    else{timer.setTimeoutTime(remaining);timer.start(simulation);}
                }
                else timer.setTimeoutTime(record.timeoutTime);
                handles.put(record.handleId,timer);break;
            }
            case "hashtable": {
                CHashtable table=new CHashtable();
                for(SaveSnapshot.HashEntryState entry:record.hashEntries) {
                    table.save(entry.parentKey,entry.childKey,resolveHashValue(entry,handles,simulation));
                    hashEntries++;
                }
                handles.put(record.handleId,table);break;
            }
            default:throw new IllegalArgumentException("Unknown JASS aggregate: "+record.type);
            }
        }
        if(!snapshot.jassHandles.isEmpty())System.err.println("[War3Save] JASS_AGGREGATES_RESTORED records="+snapshot.jassHandles.size()
                +" hashtableCells="+hashEntries+" skippedMembers="+skippedMembers);
    }
    private static Object resolveHashValue(SaveSnapshot.HashEntryState entry,Map<Integer,Object> handles,CSimulation simulation) {
        switch(entry.type) {
        case "integer":return Integer.valueOf(entry.integerValue);
        case "real":return Float.valueOf((float)entry.realValue);
        case "boolean":return Boolean.valueOf(entry.booleanValue);
        case "string":return entry.stringValue;
        case "player":return simulation.getPlayer(entry.handleId);
        case "handle":return handles.get(entry.handleId);
        default:return null;
        }
    }
}
