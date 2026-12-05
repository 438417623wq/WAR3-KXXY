import java.lang.reflect.*;
import java.util.*;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.datasources.*;
import com.etheller.warsmash.units.*;
import com.etheller.warsmash.util.*;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.keeper.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.lich.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.brewmaster.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.*;

/** No GL/assets. Real CUnit constructor, damage/armor/listeners, modifiers, collision and projectile update. */
public final class HeroSpellEffectsTest {
    static int checks, nextId=100;
    static void check(boolean value, String message) { checks++; if(!value) throw new AssertionError(message); }
    static void near(float actual,float expected,String message) { check(Math.abs(actual-expected)<0.02f,message+" actual="+actual+" expected="+expected); }
    static void set(Object object,String name,Object value) throws Exception {
        Class<?> type=object.getClass();
        while(type!=null) { try { Field f=type.getDeclaredField(name); f.setAccessible(true); f.set(object,value); return; }
            catch(NoSuchFieldException e) { type=type.getSuperclass(); } }
        throw new NoSuchFieldException(name);
    }
    static <T>T allocate(Class<T> type) throws Exception {
        Field f=Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe"); f.setAccessible(true);
        return type.cast(f.getType().getMethod("allocateInstance",Class.class).invoke(f.get(null),type));
    }
    @SuppressWarnings("unchecked") static <T>T stub(Class<T> type) {
        return (T)Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(p,m,a)->{
            if(m.getReturnType()==boolean.class)return false; if(m.getReturnType()==float.class)return 0f;
            if(m.getReturnType()==int.class)return 0; return null;
        });
    }
    static final class Fixture {
        final CSimulation game=allocate(CSimulation.class);
        final CWorldCollision world=new CWorldCollision(new Rectangle(-2000,-2000,4000,4000),16);
        final List<CUnit> units=new ArrayList<>();
        final List<CCollisionProjectile> projectiles=new ArrayList<>();
        int tick, effects;
        Fixture() throws Exception {
            for(Field f:CSimulation.class.getDeclaredFields()) {
                if(Modifier.isStatic(f.getModifiers()))continue; f.setAccessible(true);
                if(f.getType()==List.class)f.set(game,new ArrayList<>());
                else if(f.getType()==Map.class)f.set(game,new HashMap<>());
                else if(f.getType()==Set.class)f.set(game,new HashSet<>());
                else if(f.getType()==LinkedList.class)f.set(game,new LinkedList<>());
            }
            set(game,"worldCollision",world); set(game,"handleIdAllocator",new HandleIdAllocator());
            set(game,"seededRandom",new Random(1));
            CGameplayConstants constants=allocate(CGameplayConstants.class);
            float[][] ratios=new float[CAttackType.values().length][CDefenseType.values().length];
            for(float[] row:ratios)Arrays.fill(row,1); set(constants,"damageBonusTable",ratios);
            set(constants,"defenseArmor",0.06f); set(game,"gameplayConstants",constants);
            List<CPlayer> players=new ArrayList<>();
            for(int i=0;i<WarsmashConstants.MAX_PLAYERS;i++)players.add(new CPlayer(null,new float[2],new War3MapConfigPlayer(i),null));
            set(game,"players",players); players.get(0).setAlliance(2,CAllianceType.PASSIVE,true);
            SimulationRenderController render=(SimulationRenderController)Proxy.newProxyInstance(SimulationRenderController.class.getClassLoader(),new Class<?>[]{SimulationRenderController.class},(p,m,a)->{
                if(m.getName().equals("createCollisionProjectile")) {
                    CCollisionProjectile missile=new CCollisionProjectile((float)a[1],(float)a[2],(float)a[4],(AbilityTarget)a[8],(boolean)a[5],(CUnit)a[6],(int)a[9],(int)a[10],(float)a[11],(float)a[12],(float)a[13],(CAbilityCollisionProjectileListener)a[14],(boolean)a[15]);
                    projectiles.add(missile); return missile;
                }
                if(m.getReturnType()==SimulationRenderComponentModel.class) {
                    effects++;
                    return new SimulationRenderComponentModel(){ boolean removed;
                        public void remove(){check(!removed,"effect removed twice");removed=true;effects--;}
                        public void setHeight(float h){} };
                }
                if(m.getReturnType()==boolean.class)return false;
                if(m.getReturnType()==int.class)return 0;
                if(m.getReturnType()==float.class)return 0f;
                return null;
            });
            set(game,"simulationRenderController",render);
        }
        CUnit unit(float x,float y,int player,boolean hero) throws Exception {
            CUnitType type=allocate(CUnitType.class);
            set(type,"typeId",War3ID.fromString("hfoo")); set(type,"speed",300);set(type,"collisionSize",0.01f);
            set(type,"movementType",MovementType.FOOT); set(type,"hero",hero);
            set(type,"classifications",EnumSet.noneOf(CUnitClassification.class));
            set(type,"targetedAs",EnumSet.of(CTargetType.GROUND));set(type,"defenseType",CDefenseType.NORMAL);
            CUnit unit=new CUnit(nextId++,player,x,y,10000,War3ID.fromString("hfoo"),0,0,10000,0,0,300,type){@Override public boolean isVisible(CSimulation game,int playerIndex){return true;}};
            unit.setUnitAnimationListener(stub(CUnitAnimationListener.class));
            set(unit,"moveBehavior",new com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove(unit));
            check(!unit.isMovementDisabled(),"fixture unit starts movable");
            set(unit,"unitSpecificAttacks",new ArrayList<>());
            if(hero)unit.getAbilities().add(new com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero(nextId+100000,new ArrayList<>()));
            world.addUnit(unit); units.add(unit); return unit;
        }
        void step(int count) throws Exception {
            for(int n=0;n<count;n++) {
                set(game,"gameTurnTick",++tick);
                for(CCollisionProjectile p:new ArrayList<>(projectiles))if(p.update(game))projectiles.remove(p);
                for(CUnit unit:units)for(CAbility a:new ArrayList<>(unit.getAbilities()))if(unit.getAbilities().contains(a))a.onTick(game,unit);
            }
        }
        void clear(CUnit unit) { for(CAbility a:new ArrayList<>(unit.getAbilities()))unit.remove(game,a); }
    }
    static final class Registry {
        final DataTable data=new DataTable(StringBundle.EMPTY);
        final CAbilityData registry;
        Registry() {
            object("A001","AEer","BEer",15,0,0,0,0);
            object("A002","AUfn","Bfro",50,100,0,0,0);
            object("A003","ANbf","BNbf",65,520,375,150,7);
            object("A004","ANdh","BNdh",0,1,0.3f,0.2f,0);
            registry=new CAbilityData(data,new CompoundDataSource(List.of()));
        }
        void object(String alias,String code,String buff,float a,float b,float c,float d,float e) {
            Element o=new Element(alias,data);data.put(alias,o);o.setField("code",code);o.setField("levels","2");o.setField("Missilespeed","500");
            for(int level=1;level<=2;level++) {
                o.setField("DataA"+level,Float.toString(a*level));o.setField("DataB"+level,Float.toString(b*level));
                o.setField("DataC"+level,Float.toString(c));o.setField("DataD"+level,Float.toString(d));o.setField("DataE"+level,Float.toString(e*level));
                o.setField("Area"+level,code.equals("ANbf")?"30":"100");o.setField("Dur"+level,"1");o.setField("HeroDur"+level,"0.5");
                o.setField("BuffID"+level,buff);o.setField("Rng"+level,"800");
                o.setField("targs"+level,Arrays.asList("ground","air","enemy","neutral","organic"));
            }
        }
        CAbilitySpellBase ability(String alias) {
            CAbilityType<?> type=registry.getAbilityType(War3ID.fromString(alias));check(type!=null,"registered "+alias);
            CAbilitySpellBase ability=(CAbilitySpellBase)type.createAbility(nextId++);
            check(ability.getAlias().equals(War3ID.fromString(alias)),"custom alias retained");return ability;
        }
        void level(Fixture f,CUnit caster,CAbilitySpellBase ability) {registry.getAbilityType(ability.getAlias()).setLevel(f.game,caster,ability,2);}
    }
    static <T>T buff(CUnit unit,Class<T> type) {for(CAbility a:unit.getAbilities())if(type.isInstance(a))return type.cast(a);return null;}
    static void roots() throws Exception {
        Registry r=new Registry();Fixture f=new Fixture();CUnit caster=f.unit(0,0,0,false),enemy=f.unit(50,0,1,false),hero=f.unit(80,0,1,true),ally=f.unit(30,0,2,false);
        CAbilityEntanglingRoots spell=(CAbilityEntanglingRoots)r.ability("A001");
        BooleanAbilityTargetCheckReceiver<CWidget> unitReceiver=BooleanAbilityTargetCheckReceiver.<CWidget>getInstance().reset();
        spell.checkCanTarget(f.game,caster,OrderIds.entanglingroots,enemy,unitReceiver);check(unitReceiver.isTargetable(),"roots order accepts an enemy unit");
        spell.doEffect(f.game,caster,enemy);spell.doEffect(f.game,caster,hero);spell.doEffect(f.game,caster,ally);
        check(enemy.isMovementDisabled(),"roots snare without stun");
        check(buff(ally,CBuffEntanglingRoots.class)==null,"roots excludes ally");
        check(enemy.getUnitType()!=null&&buff(hero,CBuffEntanglingRoots.class).getDurationMax()==0.5f,"hero duration");
        f.step(10);near(hero.getLife(),9992.5f,"hero DPS integrated");check(!hero.isMovementDisabled(),"hero root expires");
        f.step(10);near(enemy.getLife(),9985,"normal DPS not 20x");check(!enemy.isMovementDisabled(),"root expires");
        r.level(f,caster,spell);spell.doEffect(f.game,caster,enemy);f.step(20);near(enemy.getLife(),9955,"root level2 DPS");
        spell.doEffect(f.game,caster,enemy);f.step(2);f.clear(enemy);float life=enemy.getLife();f.step(30);near(enemy.getLife(),life,"purged root stops DPS");check(!enemy.isMovementDisabled(),"purge releases snare");
        spell.doEffect(f.game,caster,enemy);CBuffEntanglingRoots root=buff(enemy,CBuffEntanglingRoots.class);root.onDeath(f.game,enemy);check(buff(enemy,CBuffEntanglingRoots.class)==null&&!enemy.isMovementDisabled(),"death clears root");
        check(f.effects==0,"root art cleaned");
    }
    static void nova() throws Exception {
        Registry r=new Registry();Fixture f=new Fixture();CUnit caster=f.unit(-100,0,0,false),main=f.unit(100,0,1,false),near=f.unit(150,0,1,true),outside=f.unit(201,0,1,false),ally=f.unit(120,0,2,false),immune=f.unit(130,0,1,false);
        set(immune,"magicImmune",true);
        CAbilityFrostNova spell=(CAbilityFrostNova)r.ability("A002");
        BooleanAbilityTargetCheckReceiver<CWidget> unitReceiver=BooleanAbilityTargetCheckReceiver.<CWidget>getInstance().reset();
        spell.checkCanTarget(f.game,caster,OrderIds.frostnova,main,unitReceiver);check(unitReceiver.isTargetable(),"nova order accepts an enemy unit");
        spell.doEffect(f.game,caster,main);
        near(main.getLife(),9850,"nova primary extra plus area");near(near.getLife(),9950,"nova splash only");near(outside.getLife(),10000,"nova radius");near(ally.getLife(),10000,"nova excludes ally");near(immune.getLife(),10000,"nova excludes immune");
        check(main.getSpeed()==150&&near.getSpeed()==150,"real derived movement slow");
        spell.doEffect(f.game,caster,main);check(main.getSpeed()==150,"recast does not compound slow");
        CBuffSpellSlow other=new CBuffSpellSlow(nextId++,War3ID.fromString("Both"),2,0.1f,0.1f);main.add(f.game,other);check(main.getSpeed()==120,"different slow source combines");
        f.step(10);check(near.getSpeed()==300&&main.getSpeed()==120,"hero slow expires first");
        f.step(10);check(main.getSpeed()==270,"expiry preserves other source");f.clear(main);check(main.getSpeed()==300,"remove restores base speed");
        r.level(f,caster,spell);spell.doEffect(f.game,caster,main);near(main.getLife(),9400,"nova level2 damage");f.clear(main);f.clear(near);check(f.effects==0,"nova slow art cleaned");
    }
    static void breath() throws Exception {
        Registry r=new Registry();Fixture f=new Fixture();CUnit caster=f.unit(0,0,0,false),wet=f.unit(150,0,1,false),dry=f.unit(300,0,1,false),behind=f.unit(-10,0,1,false),side=f.unit(150,200,1,false),beyond=f.unit(400,0,1,false),ally=f.unit(170,0,2,false);
        CAbilityDrunkenHaze haze=(CAbilityDrunkenHaze)r.ability("A004");
        // The original is cast at a point: the order layer must accept one, not only a unit.
        BooleanAbilityTargetCheckReceiver<AbilityPointTarget> pointReceiver=BooleanAbilityTargetCheckReceiver.<AbilityPointTarget>getInstance().reset();
        haze.checkCanTarget(f.game,caster,OrderIds.drunkenhaze,new AbilityPointTarget(150,0),pointReceiver);
        check(pointReceiver.isTargetable(),"haze order accepts a target point");
        haze.doEffect(f.game,caster,new AbilityPointTarget(150,0));
        check(buff(wet,CBuffDrunkenHaze.class)!=null&&buff(dry,CBuffDrunkenHaze.class)==null,"real haze area");check(wet.getSpeed()==210,"haze movement modifier");
        CUnitAttackPreDamageListenerDamageModResult result=new CUnitAttackPreDamageListenerDamageModResult(10);
        for(CUnitAttackPreDamageListener listener:wet.getPreDamageListenersForPriority(CUnitAttackPreDamageListenerPriority.ACCURACY))listener.onAttack(f.game,wet,caster,CWeaponType.NORMAL,CAttackType.NORMAL,CDamageType.NORMAL,result);
        check(result.isMiss(),"haze real accuracy listener");
        CAbilityBreathOfFire fire=(CAbilityBreathOfFire)r.ability("A003");
        fire.checkCanTarget(f.game,caster,OrderIds.breathoffire,new AbilityPointTarget(375,0),pointReceiver.reset());check(pointReceiver.isTargetable(),"fire order accepts a target point");
        fire.doEffect(f.game,caster,new AbilityPointTarget(375,0));
        near(wet.getLife(),10000,"fire waits for projectile impact");
        f.step(20);check(buff(wet,CBuffTimedSpellDamage.class)!=null,"ignition lasts from impact, not launch");f.step(10);
        near(wet.getLife(),9928,"haze then fire plus full burn");near(dry.getLife(),9935,"dry fire no burn");
        for(CUnit excluded:List.of(behind,side,beyond,ally))near(excluded.getLife(),10000,"cone excludes rear/side/end/ally");
        check(buff(wet,CBuffDrunkenHaze.class)==null&&buff(wet,CBuffTimedSpellDamage.class)==null,"haze and burning expire");check(wet.getSpeed()==300,"haze restores movement");
        check(wet.getPreDamageListenersForPriority(CUnitAttackPreDamageListenerPriority.ACCURACY).size()==1,"haze listener removed");
        r.level(f,caster,fire);fire.doEffect(f.game,caster,new AbilityPointTarget(375,0));f.step(20);near(dry.getLife(),9805,"fire level2 damage");
        Fixture cap=new Fixture();CUnit source=cap.unit(0,0,0,false);List<CUnit> crowd=new ArrayList<>();for(int i=0;i<12;i++)crowd.add(cap.unit(150,i,1,false));
        ((CAbilityBreathOfFire)r.ability("A003")).doEffect(cap.game,source,new AbilityPointTarget(375,0));cap.step(20);
        float total=0;for(CUnit u:crowd)total+=10000-u.getLife();near(total,520,"fire total damage cap");
        check(f.effects==0,"haze and burn art cleanup");
    }
    public static void main(String[] args) throws Exception { roots();nova();breath();System.out.println("HeroSpellEffectsTest PASS ("+checks+" checks): registry/aliases/levels; real damage, snare, hero duration, frost primary/splash/slow refresh, cone/cap, actual haze accuracy and ignition, cleanup"); }
}

