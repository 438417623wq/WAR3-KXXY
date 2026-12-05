import java.lang.reflect.*;
import java.util.*;
import java.util.function.Consumer;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.function.*;
import com.etheller.interpreter.ast.scope.*;
import com.etheller.interpreter.ast.scope.trigger.*;
import com.etheller.interpreter.ast.value.*;
import com.etheller.interpreter.ast.value.visitor.*;
import com.etheller.warsmash.datasources.*;
import com.etheller.warsmash.parsers.jass.Jass2;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.triggers.LocationJass;
import com.etheller.warsmash.units.*;
import com.etheller.warsmash.util.*;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.*;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.*;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.*;

/** Headless behavior integration: real units, CUnit.update/order/kill/remove, event routing and Jass natives.
 * Unsafe only supplies asset-free unit type and simulation services; spell behaviors are production code.
 */
public final class SharedSpellEventsTest {
    static int checks, cases, failures, nextId=100;
    static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    static void eq(Object actual,Object expected,String message){check(Objects.equals(actual,expected),message+" actual="+actual+" expected="+expected);}
    interface Checked {void run() throws Exception;}
    static void test(String name,Checked body){cases++;try{body.run();System.out.println("PASS "+name);}catch(Throwable t){failures++;System.out.println("FAIL "+name+": "+t);t.printStackTrace(System.out);}}
    static void set(Object o,String name,Object value)throws Exception{for(Class<?> c=o.getClass();c!=null;c=c.getSuperclass())try{Field f=c.getDeclaredField(name);f.setAccessible(true);f.set(o,value);return;}catch(NoSuchFieldException ignored){}throw new NoSuchFieldException(name);}
    static <T>T allocate(Class<T> c)throws Exception{Field f=Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");f.setAccessible(true);return c.cast(f.getType().getMethod("allocateInstance",Class.class).invoke(f.get(null),c));}
    static Object defaultValue(Class<?> c){if(c==boolean.class)return false;if(c==int.class)return 0;if(c==float.class)return 0f;if(c==double.class)return 0d;if(c==long.class)return 0L;return null;}
    @SuppressWarnings("unchecked") static <T>T stub(Class<T> c){return (T)Proxy.newProxyInstance(c.getClassLoader(),new Class<?>[]{c},(p,m,a)->defaultValue(m.getReturnType()));}
    static final JassGameEventsWar3[] EVENTS={JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL,JassGameEventsWar3.EVENT_UNIT_SPELL_CAST,JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT,JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH,JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST};
    static String phase(JassGameEventsWar3 e){return e.name().substring(e.name().lastIndexOf('_')+1);}
    static JassGameEventsWar3 playerEvent(JassGameEventsWar3 e){return JassGameEventsWar3.valueOf(e.name().replace("EVENT_UNIT_","EVENT_PLAYER_UNIT_"));}
    static final class Fixture {
        final CSimulation game=allocate(CSimulation.class);
        final GlobalScope globals=new GlobalScope();
        final List<CUnit> units=new ArrayList<>();
        final List<String> events=new ArrayList<>();
        final Map<String,Consumer<CommonTriggerExecutionScope>> hooks=new HashMap<>();
        CUnit caster;CAbility ability;AbilityTarget target;int tick;
        Fixture()throws Exception{
            for(Field f:CSimulation.class.getDeclaredFields()){if(Modifier.isStatic(f.getModifiers()))continue;f.setAccessible(true);if(f.getType()==List.class)f.set(game,new ArrayList<>());else if(f.getType()==Map.class)f.set(game,new HashMap<>());else if(f.getType()==Set.class)f.set(game,new HashSet<>());else if(f.getType()==LinkedList.class)f.set(game,new LinkedList<>());}
            set(game,"globalScope",globals);set(game,"worldCollision",new CWorldCollision(new Rectangle(-2000,-2000,4000,4000),16));set(game,"handleIdAllocator",new HandleIdAllocator());set(game,"seededRandom",new Random(1));
            CGameplayConstants constants=allocate(CGameplayConstants.class);set(constants,"attackHalfAngle",180f);set(game,"gameplayConstants",constants);
            CUnitData unitData=allocate(CUnitData.class);DataTable ud=new DataTable(StringBundle.EMPTY);Element ut=new Element("hfoo",ud);ud.put("hfoo",ut);set(unitData,"unitData",ud);set(game,"unitData",unitData);set(game,"eventTypeToEvents",new EnumMap<JassGameEventsWar3,List<CGlobalEvent>>(JassGameEventsWar3.class));
            set(game,"simulationRenderController",stub(SimulationRenderController.class));set(game,"commandErrorListener",stub(CommandErrorListener.class));
            List<CPlayer> players=new ArrayList<>();for(int i=0;i<WarsmashConstants.MAX_PLAYERS;i++)players.add(new CPlayer(null,new float[2],new War3MapConfigPlayer(i),null));set(game,"players",players);
            caster=unit(0,0,0);caster.performDefaultBehavior(game);
        }
        CUnit unit(float x,float y,int player)throws Exception{
            CUnitType type=allocate(CUnitType.class);set(type,"typeId",War3ID.fromString("hfoo"));set(type,"speed",300);set(type,"collisionSize",0.01f);set(type,"movementType",MovementType.FOOT);set(type,"classifications",EnumSet.noneOf(CUnitClassification.class));set(type,"targetedAs",EnumSet.of(CTargetType.GROUND));set(type,"defenseType",CDefenseType.NORMAL);set(type,"castPoint",0.1f);set(type,"castBackswingPoint",0.2f);
            CUnit u=new CUnit(nextId++,player,x,y,1000,War3ID.fromString("hfoo"),0,0,1000,0,0,300,type){@Override public boolean isVisible(CSimulation g,int p){return true;}};
            u.setUnitAnimationListener(stub(CUnitAnimationListener.class));set(u,"moveBehavior",new CBehaviorMove(u));set(u,"unitSpecificAttacks",new ArrayList<>());u.setMana(1000);game.getWorldCollision().addUnit(u);units.add(u);return u;
        }
        void register(CAbility a,AbilityTarget t)throws Exception{
            ability=a;target=t;caster.add(game,a);
            for(JassGameEventsWar3 e:EVENTS){
                for(String route:List.of("unit","player","global")){
                    Trigger trigger=new Trigger();trigger.addAction((args,g,s)->{CommonTriggerExecutionScope scope=(CommonTriggerExecutionScope)s;String key=route+":"+phase(e);events.add(key);scope(scope,e,route);Consumer<CommonTriggerExecutionScope> h=hooks.get(key);if(h!=null)h.accept(scope);return null;});
                    if(route.equals("unit"))caster.addEvent(globals,trigger,e);
                    else if(route.equals("player"))game.getPlayer(0).addEvent(globals,trigger,playerEvent(e));
                    else game.registerGlobalUnitEvent(trigger,e,null);
                }
            }
        }
        void scope(CommonTriggerExecutionScope s,JassGameEventsWar3 e,String route){
            eq(s.getTriggerEventId(),route.equals("player")?playerEvent(e):e,"event id");eq(s.getTriggeringUnit(),caster,"trigger unit");eq(s.getSpellAbilityUnit(),caster,"caster scope");eq(s.getSpellAbility(),ability,"ability scope");eq(s.getSpellAbilityId(),ability.getAlias(),"alias scope");
            boolean hasTarget=e!=EVENTS[3]&&e!=EVENTS[4];AbilityTarget expected=hasTarget?target:null;
            eq(s.getSpellTargetUnit(),expected instanceof CUnit?expected:null,"unit target scope");eq(s.getSpellTargetItem(),expected instanceof CItem?expected:null,"item target scope");eq(s.getSpellTargetDestructable(),expected instanceof CDestructable?expected:null,"destructable target scope");
            if(expected instanceof AbilityPointTarget){check(s.getSpellTargetPoint()!=null,"point target coordinates present");eq(s.getSpellTargetPoint().getX(),expected.getX(),"target X");eq(s.getSpellTargetPoint().getY(),expected.getY(),"target Y");}
            else check(s.getSpellTargetPoint()==null,"non-point scope has no point object");
        }
        void install(CBehavior b)throws Exception{Method m=CUnit.class.getDeclaredMethod("beginBehavior",CSimulation.class,CBehavior.class);m.setAccessible(true);m.invoke(caster,game,b);}
        void step(int n)throws Exception{for(int i=0;i<n;i++){set(game,"gameTurnTick",++tick);if(!caster.isDead()&&!caster.isRemoved())caster.update(game);}}
        void stop(){caster.order(game,OrderIds.stop,null);}
        void mutate(String action){if(action.equals("stop"))stop();else if(action.equals("kill"))caster.kill(game);else if(action.equals("remove"))caster.remove(game,ability);else throw new AssertionError(action);}
        List<String> phases(){List<String> result=new ArrayList<>();for(String e:events)if(e.startsWith("unit:"))result.add(e.substring(5));return result;}
        void normal(){eq(phases(),List.of("CHANNEL","CAST","EFFECT","FINISH","ENDCAST"),"normal order");for(JassGameEventsWar3 e:EVENTS)for(String r:List.of("unit","player","global"))eq(Collections.frequency(events,r+":"+phase(e)),1,"one event per route");}
    }
    static final class Spell extends CAbilityNoTargetSpellBase {
        int effects,channels,ends;boolean channel;Consumer<CUnit> effectHook;
        Spell(){super(nextId++,War3ID.fromString("Atst"));setManaCost(5);setCastRange(100);setCooldown(1);setTargetsAllowed(EnumSet.of(CTargetType.GROUND));setCastingPrimaryTag(PrimaryTag.STAND);setCastingSecondaryTags(EnumSet.noneOf(SecondaryTag.class));}
        @Override public War3ID getCode(){return War3ID.fromString("Atst");}
        @Override public int getBaseOrderId(){return OrderIds.roar;}
        @Override public void populateData(GameObject o,int l){}
        @Override public boolean doEffect(CSimulation g,CUnit u,AbilityTarget t){effects++;if(effectHook!=null)effectHook.accept(u);return channel;}
        @Override public boolean doChannelTick(CSimulation g,CUnit u,AbilityTarget t){channels++;return channels<3;}
        @Override public void doChannelEnd(CSimulation g,CUnit u,AbilityTarget t,boolean interrupted){ends++;}
    }
    static final class JsonSpell implements InvocationHandler {
        final Map<String,Object> store=new HashMap<>();final AbilityBuilderActiveAbility ability;
        int begin,end,ticks,channelEnds;boolean channel;Runnable beginHook,endHook;
        JsonSpell(){store.put(ABLocalStoreKeys.CHANNELING,false);ability=(AbilityBuilderActiveAbility)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{AbilityBuilderActiveAbility.class},this);}
        public Object invoke(Object p,Method m,Object[] a){switch(m.getName()){
            case "equals":return p==a[0];case "hashCode":return System.identityHashCode(p);case "toString":return "JsonSpell";
            case "getHandleId":return 90000;case "getAlias":case "getCode":return War3ID.fromString("Ajsn");case "getBaseOrderId":return OrderIds.roar;case "getCastRange":return 100f;case "getLocalStore":return store;case "getChargedManaCost":return 5;case "getCastingPrimaryTag":return PrimaryTag.STAND;case "getCastingSecondaryTags":return EnumSet.noneOf(SecondaryTag.class);
            case "runBeginCastingActions":begin++;if(channel)store.put(ABLocalStoreKeys.CHANNELING,true);if(beginHook!=null)beginHook.run();return null;
            case "runEndCastingActions":end++;if(endHook!=null)endHook.run();return null;
            case "runChannelTickActions":ticks++;if(ticks>=3)store.put(ABLocalStoreKeys.CHANNELING,false);return null;
            case "runEndChannelActions":channelEnds++;return null;
            case "checkCanTarget":case "checkCanTargetNoTarget":((AbilityTargetCheckReceiver)a[a.length-1]).targetOk(a.length==5?a[3]:null);return null;
            default:return defaultValue(m.getReturnType());}}
    }
    static CBehavior javaBehavior(Fixture f,Spell a,boolean targeted,boolean move)throws Exception{
        AbilityPointTarget point=targeted?new AbilityPointTarget(move?300:50,0):null;f.register(a,point);CBehavior b=targeted?new CBehaviorTargetSpellBase(f.caster,a).reset(f.game,point):a.beginNoTarget(f.game,f.caster,OrderIds.roar);f.install(b);if(move){eq(f.caster.getCurrentBehavior(),f.caster.getMoveBehavior(),"starts in Move");set(f.caster,"x",250f);}return b;
    }
    static CBehavior jsonBehavior(Fixture f,JsonSpell a,boolean targeted,boolean move,boolean instant)throws Exception{
        AbilityPointTarget point=targeted?new AbilityPointTarget(move?300:50,0):null;f.register(a.ability,point);CBehavior b;
        if(targeted){CBehaviorAbilityBuilderBase behavior=new CBehaviorAbilityBuilderBase(f.caster,a.store,a.ability);behavior.setInstant(instant);b=behavior.reset(f.game,point);}else{CBehaviorAbilityBuilderNoTarget behavior=new CBehaviorAbilityBuilderNoTarget(f.caster,a.store,a.ability);behavior.setInstant(instant);b=behavior.reset();}
        f.install(b);if(move){eq(f.caster.getCurrentBehavior(),f.caster.getMoveBehavior(),"JSON starts in Move");set(f.caster,"x",250f);}return b;
    }
    static void behaviors()throws Exception{
        for(boolean targeted:new boolean[]{false,true})for(boolean move:new boolean[]{false,true}){
            if(move&&!targeted)continue;final boolean t=targeted,m=move;String label=(t?"target":"noTarget")+(m?"/Move":"");
            test("java normal "+label,()->{Fixture f=new Fixture();Spell a=new Spell();javaBehavior(f,a,t,m);f.step(10);f.normal();eq(a.effects,1,"effect once");eq(f.caster.getMana(),995f,"mana once");});
            test("java channel "+label,()->{Fixture f=new Fixture();Spell a=new Spell();a.channel=true;javaBehavior(f,a,t,m);f.step(12);f.normal();eq(a.ends,1,"channel end once");});
            for(String stage:List.of("CHANNEL","CAST","EFFECT"))for(String action:List.of("stop","kill","remove"))test("java "+label+" "+stage+"/"+action,()->{Fixture f=new Fixture();Spell a=new Spell();javaBehavior(f,a,t,m);f.hooks.put("unit:"+stage,s->f.mutate(action));f.step(10);eq(a.effects,0,"interrupted event suppresses effect");List<String> expected=new ArrayList<>(List.of("CHANNEL","CAST","EFFECT").subList(0,List.of("CHANNEL","CAST","EFFECT").indexOf(stage)+1));expected.add("ENDCAST");eq(f.phases(),expected,"interrupted order");});
            test("java pause resumes "+label,()->{Fixture f=new Fixture();Spell a=new Spell();javaBehavior(f,a,t,m);f.hooks.put("unit:EFFECT",s->f.caster.setPaused(true));f.step(4);eq(a.effects,0,"pause suppresses effect");f.caster.setPaused(false);f.step(10);f.normal();eq(a.effects,1,"resume applies once");});
            for(boolean instant:new boolean[]{false,true}){
                test("JSON normal "+label+" instant="+instant,()->{Fixture f=new Fixture();JsonSpell a=new JsonSpell();jsonBehavior(f,a,t,m,instant);f.step(10);f.normal();eq(a.begin,1,"begin once");eq(a.end,1,"end once");});
                for(String stage:List.of("begin","end"))for(String action:List.of("stop","kill","remove"))test("JSON "+label+" instant="+instant+" "+stage+"/"+action,()->{Fixture f=new Fixture();JsonSpell a=new JsonSpell();Runnable hook=()->f.mutate(action);if(stage.equals("begin"))a.beginHook=hook;else a.endHook=hook;jsonBehavior(f,a,t,m,instant);f.step(10);eq(a.begin,1,"begin count");eq(a.end,stage.equals("begin")?0:1,"no end after begin interruption");eq(f.phases(),stage.equals("begin")?List.of("CHANNEL","CAST","ENDCAST"):List.of("CHANNEL","CAST","EFFECT","ENDCAST"),"JSON interrupted order");});
            }
        }
    }
    static final class NativeCapture extends JassNativeManager {final Map<String,JassFunction> functions=new HashMap<>();@Override public void createNative(String n,JassFunction f){functions.put(n,f);}}
    static HandleJassType handleType=new HandleJassType(null,"handle");
    static JassValue h(Object o){return new HandleJassValue(handleType,o);}
    static int call(NativeCapture n,String name,Object... values){List<JassValue> args=new ArrayList<>();for(Object v:values)args.add(v instanceof Integer?IntegerJassValue.of((int)v):h(v));return n.functions.get(name).call(args,null,TriggerExecutionScope.EMPTY).visit(IntegerJassValueVisitor.getInstance());}
    static void natives()throws Exception{
        Fixture f=new Fixture();DataTable data=new DataTable(StringBundle.EMPTY);Element o=new Element("A000",data);data.put("A000",o);o.setField("code","AHtb");o.setField("levels","3");o.setField("reqLevel","1");for(int l=1;l<=3;l++){o.setField("targs"+l,List.of("ground","enemy"));o.setField("Cost"+l,""+(10*l));o.setField("Rng"+l,""+(100*l));o.setField("DataA"+l,""+(50*l));o.setField("BuffID"+l,"BHtb");}
        CAbilityData registry=new CAbilityData(data,new CompoundDataSource(List.of()));set(f.game,"abilityData",registry);CAbilitySpellBase spell=(CAbilitySpellBase)registry.createAbility(War3ID.fromString("A000"),nextId++);f.caster.add(f.game,spell);
        NativeCapture n=new NativeCapture();Jass2.registerAbilityLevelNatives(n,f.game);int id=War3ID.fromString("A000").getValue(),missing=War3ID.fromString("XXXX").getValue();
        eq(call(n,"GetUnitAbilityLevel",f.caster,id),1,"native initial level");eq(call(n,"SetUnitAbilityLevel",f.caster,id,2),2,"set result");eq(spell.getManaCost(),20,"Set uses type populate");eq(spell.getCastRange(),200f,"Set updates range");eq(call(n,"IncUnitAbilityLevel",f.caster,id),3,"inc result");eq(spell.getManaCost(),30,"Inc uses type populate");eq(call(n,"IncUnitAbilityLevel",f.caster,id),3,"inc max clamp");eq(call(n,"SetUnitAbilityLevel",f.caster,id,Integer.MIN_VALUE),1,"negative clamp");eq(call(n,"DecUnitAbilityLevel",f.caster,id),1,"dec minimum");eq(call(n,"SetUnitAbilityLevel",f.caster,id,Integer.MAX_VALUE),3,"huge clamp");eq(call(n,"GetUnitAbilityLevel",f.caster,id),3,"Get actual level");eq(call(n,"GetAbilityLevel",spell),3,"handle Get");eq(call(n,"SetAbilityLevel",f.caster,spell,2),2,"handle Set");
        for(String name:List.of("GetUnitAbilityLevel","IncUnitAbilityLevel","DecUnitAbilityLevel","SetUnitAbilityLevel")){eq(call(n,name,null,id,2),0,"null unit "+name);eq(call(n,name,f.caster,missing,2),0,"missing ability "+name);}
        eq(call(n,"SetAbilityLevel",f.unit(10,0,1),spell,3),0,"wrong owner handle Set");eq(call(n,"GetAbilityLevel",(Object)null),0,"null ability Get");eq(call(n,"SetAbilityLevel",f.caster,null,2),0,"null ability Set");
        Spell unsupported=new Spell();f.caster.add(f.game,unsupported);unsupported.setLevel(f.game,f.caster,7);eq(call(n,"SetUnitAbilityLevel",f.caster,unsupported.getAlias().getValue(),3),7,"unregistered type preserves current level");eq(call(n,"IncUnitAbilityLevel",f.caster,unsupported.getAlias().getValue()),7,"unregistered Inc preserves level");
        spell.setLevel(f.game,f.caster,Integer.MAX_VALUE);eq(call(n,"IncUnitAbilityLevel",f.caster,id),3,"Inc does not integer overflow");spell.setLevel(f.game,f.caster,Integer.MIN_VALUE);eq(call(n,"DecUnitAbilityLevel",f.caster,id),1,"Dec does not integer overflow");f.caster.remove(f.game,spell);eq(call(n,"SetAbilityLevel",f.caster,spell,2),0,"removed handle Set");
    }
    static void reentrancy()throws Exception {
        for(boolean targeted:new boolean[]{false,true})for(String action:List.of("stop","kill","remove")){
            test("JSON begin aborts same tick targeted="+targeted+"/"+action,()->{Fixture f=new Fixture();JsonSpell a=new JsonSpell();a.beginHook=()->f.mutate(action);jsonBehavior(f,a,targeted,false,false);f.step(1);check(f.caster.getCurrentBehavior()!=null?! (f.caster.getCurrentBehavior() instanceof ABBehavior):true,"begin callback must not restore aborted behavior");eq(a.end,0,"begin abort has no effect actions");});
        }
        for(boolean json:new boolean[]{false,true})for(String event:List.of("FINISH","ENDCAST"))test("new order survives "+(json?"JSON":"Java")+" "+event,()->{
            Fixture f=new Fixture();CBehavior[] next=new CBehavior[1];next[0]=(CBehavior)Proxy.newProxyInstance(CBehavior.class.getClassLoader(),new Class<?>[]{CBehavior.class},(p,m,a)->{if(m.getName().equals("update"))return p;if(m.getName().equals("getHighlightOrderId"))return OrderIds.holdposition;if(m.getName().equals("interruptable"))return true;return defaultValue(m.getReturnType());});
            COrder order=(COrder)Proxy.newProxyInstance(COrder.class.getClassLoader(),new Class<?>[]{COrder.class},(p,m,a)->{if(m.getName().equals("begin"))return next[0];return defaultValue(m.getReturnType());});
            f.hooks.put("unit:"+event,s->f.caster.order(f.game,order,false));if(json)jsonBehavior(f,new JsonSpell(),false,false,false);else javaBehavior(f,new Spell(),false,false);f.step(5);eq(f.caster.getCurrentBehavior(),next[0],"new order from end event preserved");f.normal();
        });
        test("zero duration Java Move",()->{Fixture f=new Fixture();set(f.caster.getUnitType(),"castPoint",0f);set(f.caster.getUnitType(),"castBackswingPoint",0f);Spell a=new Spell();javaBehavior(f,a,true,true);f.step(1);f.normal();eq(a.effects,1,"short effect once");});
    }
    static void extraCoverage()throws Exception {
        test("non-spell Move ranged lifecycle",()->{
            Fixture f=new Fixture();int[] counts=new int[5];boolean[] range={false};AbilityPointTarget target=new AbilityPointTarget(50,0);
            CRangedBehavior ranged=(CRangedBehavior)Proxy.newProxyInstance(CRangedBehavior.class.getClassLoader(),new Class<?>[]{CRangedBehavior.class},(p,m,a)->{switch(m.getName()){
                case "isWithinRange":return range[0];case "begin":counts[0]++;return null;case "end":counts[1]++;return null;case "endMove":counts[2]++;check(!(boolean)a[1],"Move handoff is not interruption");return null;case "update":counts[3]++;return p;case "getHighlightOrderId":return OrderIds.attack;case "getTarget":return target;case "interruptable":return true;default:return defaultValue(m.getReturnType());}});
            f.install(f.caster.getMoveBehavior().reset(target,ranged,false));range[0]=true;f.step(3);eq(counts[0],1,"ranged begin once");eq(counts[1],0,"ranged not ended at handoff");eq(counts[2],1,"Move endMove once");eq(counts[3],3,"one ranged update per tick");eq(f.caster.getCurrentBehavior(),ranged,"nonspell current ranged");f.stop();eq(counts[1],1,"stop ends ranged once");
        });
        test("ranged begin kill does not dereference null",()->{
            Fixture f=new Fixture();CRangedBehavior ranged=(CRangedBehavior)Proxy.newProxyInstance(CRangedBehavior.class.getClassLoader(),new Class<?>[]{CRangedBehavior.class},(p,m,a)->{if(m.getName().equals("begin")){f.caster.kill(f.game);return null;}if(m.getName().equals("getHighlightOrderId"))return OrderIds.attack;if(m.getName().equals("update"))throw new AssertionError("killed begin must not update");return defaultValue(m.getReturnType());});
            f.caster.finishMoveBehavior(f.game,ranged);check(f.caster.isDead(),"begin killed unit");check(f.caster.getCurrentBehavior()==null,"begin kill leaves no behavior");
        });
        test("unit target three-route scope",()->{Fixture f=new Fixture();CUnit target=f.unit(50,0,1);Spell a=new Spell();f.register(a,target);f.install(new CBehaviorTargetSpellBase(f.caster,a).reset(f.game,target));f.step(10);f.normal();});
        for(boolean targeted:new boolean[]{false,true})for(boolean instant:new boolean[]{false,true})for(String action:List.of("normal","stop","kill","remove"))test("JSON channel targeted="+targeted+" instant="+instant+"/"+action,()->{
            Fixture f=new Fixture();JsonSpell a=new JsonSpell();a.channel=true;jsonBehavior(f,a,targeted,false,instant);int guard=0;while(a.ticks==0&&guard++<10)f.step(1);eq(a.end,1,"channel effect action once");if(!action.equals("normal"))f.mutate(action);f.step(10);eq(a.channelEnds,1,"channel end action once");if(action.equals("normal"))f.normal();else eq(f.phases(),List.of("CHANNEL","CAST","EFFECT","ENDCAST"),"channel interrupted has no finish");
        });
    }
    static final String[] TARGET_NATIVES={"GetSpellTargetUnit","GetSpellTargetX","GetSpellTargetY","GetSpellTargetLoc","GetSpellTargetPoint"};
    /** Invokes each native on its own so that one throwing native cannot hide what the others returned. */
    static JassValue[] targetCalls(NativeCapture n,TriggerExecutionScope scope,Map<String,Throwable> errors){
        JassValue[] values=new JassValue[TARGET_NATIVES.length];
        for(int i=0;i<TARGET_NATIVES.length;i++)try{values[i]=n.functions.get(TARGET_NATIVES[i]).call(new ArrayList<>(),null,scope);}catch(Throwable t){errors.put(TARGET_NATIVES[i],t);}
        return values;
    }
    static String describe(Map<String,Throwable> errors){StringBuilder text=new StringBuilder();for(Map.Entry<String,Throwable> e:errors.entrySet())text.append(e.getKey()).append(" -> ").append(e.getValue()).append("; ");return text.toString();}
    /** A null handle (HandleJassType.getNullValue) and a Java null both mean "no handle". */
    static Object payload(JassValue value){return value instanceof HandleJassValue?((HandleJassValue)value).getJavaValue():value;}
    static void atLocation(JassValue value,AbilityPointTarget expected,String message){
        Object location=payload(value);
        if(expected==null){check(location==null,message+" actual="+location+" expected=null handle");return;}
        check(location instanceof LocationJass,message+" actual="+location+" expected=LocationJass");
        eq(((LocationJass)location).getX(),expected.getX(),message+" x");eq(((LocationJass)location).getY(),expected.getY(),message+" y");
    }
    /** Null expectedUnit/expectedPoint mean "no such target": Unit is a null handle, X/Y are 0, Loc/Point are null handles. */
    static void targetValues(String label,NativeCapture n,TriggerExecutionScope scope,CUnit expectedUnit,AbilityPointTarget expectedPoint){
        Map<String,Throwable> errors=new LinkedHashMap<>();JassValue[] v=targetCalls(n,scope,errors);
        check(errors.isEmpty(),label+" native exceptions: "+describe(errors));
        eq(payload(v[0]),expectedUnit,label+" GetSpellTargetUnit");
        eq(v[1].visit(RealJassValueVisitor.getInstance()),(double)(expectedPoint==null?0:expectedPoint.getX()),label+" GetSpellTargetX");
        eq(v[2].visit(RealJassValueVisitor.getInstance()),(double)(expectedPoint==null?0:expectedPoint.getY()),label+" GetSpellTargetY");
        atLocation(v[3],expectedPoint,label+" GetSpellTargetLoc");atLocation(v[4],expectedPoint,label+" GetSpellTargetPoint");
    }
    /** Real event scopes built by the production factory methods; widgets sit away from the caster and from each other. */
    static final class TargetScopes {
        final Fixture f=new Fixture();final NativeCapture n=new NativeCapture();final Trigger trigger=new Trigger();final CAbility ability=new Spell();
        final CUnit unit;final CItem item;final CDestructable destructable;final AbilityPointTarget point=new AbilityPointTarget(400.5f,-12.25f);
        TargetScopes()throws Exception{
            Jass2.registerSpellTargetNatives(n,new HandleJassType(null,"unit"),new HandleJassType(null,"location"),f.game);
            unit=f.unit(120,-40,1);item=allocate(CItem.class);set(item,"x",310f);set(item,"y",77f);
            destructable=allocate(CDestructable.class);set(destructable,"x",-55f);set(destructable,"y",260f);
        }
        CommonTriggerExecutionScope scope(String kind){
            switch(kind){
            case "unit":return CommonTriggerExecutionScope.unitSpellTargetUnitScope(EVENTS[2],trigger,ability,f.caster,unit,ability.getAlias());
            case "item":return CommonTriggerExecutionScope.unitSpellTargetItemScope(EVENTS[2],trigger,ability,f.caster,item,ability.getAlias());
            case "destructable":return CommonTriggerExecutionScope.unitSpellTargetDestructableScope(EVENTS[2],trigger,ability,f.caster,destructable,ability.getAlias());
            case "point":return CommonTriggerExecutionScope.unitSpellPointScope(EVENTS[2],trigger,ability,f.caster,point,ability.getAlias());
            default:return CommonTriggerExecutionScope.unitSpellNoTargetScope(EVENTS[2],trigger,ability,f.caster,ability.getAlias());
            }
        }
    }
    static void targetNatives(){
        test("target natives registration",()->{TargetScopes t=new TargetScopes();eq(new HashSet<>(t.n.functions.keySet()),new HashSet<>(Arrays.asList(TARGET_NATIVES)),"exactly the five natives");});
        test("target natives unit scope",()->{TargetScopes t=new TargetScopes();targetValues("unit",t.n,t.scope("unit"),t.unit,new AbilityPointTarget(120,-40));});
        test("target natives unit scope reads current position",()->{TargetScopes t=new TargetScopes();set(t.unit,"x",133.5f);set(t.unit,"y",-7.25f);targetValues("unit moved",t.n,t.scope("unit"),t.unit,new AbilityPointTarget(133.5f,-7.25f));});
        test("target natives item scope",()->{TargetScopes t=new TargetScopes();targetValues("item",t.n,t.scope("item"),null,new AbilityPointTarget(310,77));});
        test("target natives destructable scope",()->{TargetScopes t=new TargetScopes();targetValues("destructable",t.n,t.scope("destructable"),null,new AbilityPointTarget(-55,260));});
        test("target natives point scope",()->{TargetScopes t=new TargetScopes();targetValues("point",t.n,t.scope("point"),null,t.point);});
        test("target natives no-target scope",()->{TargetScopes t=new TargetScopes();targetValues("no-target",t.n,t.scope("no-target"),null,null);});
        test("target natives non-event EMPTY scope",()->{TargetScopes t=new TargetScopes();targetValues("EMPTY",t.n,TriggerExecutionScope.EMPTY,null,null);});
        test("target natives non-event plain scope",()->{TargetScopes t=new TargetScopes();targetValues("plain",t.n,new TriggerExecutionScope(new Trigger()),null,null);});
        test("target natives null scope",()->{TargetScopes t=new TargetScopes();targetValues("null",t.n,null,null,null);});
        test("target natives fallback priority",()->{
            TargetScopes t=new TargetScopes();CommonTriggerExecutionScope s=t.scope("unit");set(s,"spellTargetDestructable",t.destructable);set(s,"spellTargetItem",t.item);
            targetValues("unit first",t.n,s,t.unit,new AbilityPointTarget(t.unit.getX(),t.unit.getY()));
            set(s,"spellTargetUnit",null);targetValues("destructable second",t.n,s,null,new AbilityPointTarget(-55,260));
            set(s,"spellTargetDestructable",null);targetValues("item third",t.n,s,null,new AbilityPointTarget(310,77));
            set(s,"spellTargetPoint",t.point);targetValues("point beats item",t.n,s,null,t.point);
        });
        test("target natives live unit-target event",()->{
            TargetScopes t=new TargetScopes();CUnit target=t.f.unit(50,0,1);Spell spell=new Spell();t.f.register(spell,target);Object[] seen=new Object[3];String[] phase={""};
            Consumer<CommonTriggerExecutionScope> probe=s->{Map<String,Throwable> errors=new LinkedHashMap<>();JassValue[] v=targetCalls(t.n,s,errors);check(errors.isEmpty(),"live "+phase[0]+" native exceptions: "+describe(errors));seen[0]=payload(v[0]);seen[1]=v[1].visit(RealJassValueVisitor.getInstance());seen[2]=v[2].visit(RealJassValueVisitor.getInstance());};
            for(String p:List.of("CHANNEL","CAST","EFFECT"))t.f.hooks.put("unit:"+p,s->{phase[0]=p;probe.accept(s);eq(seen[0],target,"live "+p+" target unit");eq(seen[1],50.0,"live "+p+" X");eq(seen[2],0.0,"live "+p+" Y");});
            for(String p:List.of("FINISH","ENDCAST"))t.f.hooks.put("unit:"+p,s->{phase[0]=p;probe.accept(s);check(seen[0]==null,"live "+p+" has no target unit");eq(seen[1],0.0,"live "+p+" X");eq(seen[2],0.0,"live "+p+" Y");});
            t.f.install(new CBehaviorTargetSpellBase(t.f.caster,spell).reset(t.f.game,target));t.f.step(10);t.f.normal();
        });
        test("target natives live point-target event",()->{
            TargetScopes t=new TargetScopes();AbilityPointTarget point=new AbilityPointTarget(75,-25);Spell spell=new Spell();t.f.register(spell,point);Object[] seen=new Object[3];
            for(String p:List.of("CHANNEL","CAST","EFFECT"))t.f.hooks.put("unit:"+p,s->{Map<String,Throwable> errors=new LinkedHashMap<>();JassValue[] v=targetCalls(t.n,s,errors);check(errors.isEmpty(),"live point "+p+" native exceptions: "+describe(errors));seen[0]=payload(v[0]);seen[1]=v[1].visit(RealJassValueVisitor.getInstance());seen[2]=v[2].visit(RealJassValueVisitor.getInstance());check(seen[0]==null,"live point "+p+" has no target unit");eq(seen[1],75.0,"live point "+p+" X");eq(seen[2],-25.0,"live point "+p+" Y");});
            t.f.install(new CBehaviorTargetSpellBase(t.f.caster,spell).reset(t.f.game,point));t.f.step(10);t.f.normal();
        });
    }
    public static void main(String[] args)throws Exception{behaviors();reentrancy();extraCoverage();test("Jass2 ability level natives",SharedSpellEventsTest::natives);targetNatives();System.out.println("SharedSpellEventsTest: "+(failures==0?"PASS":"FAIL")+" cases="+cases+" failed="+failures+" checks="+checks);if(failures!=0)System.exit(1);}
}
