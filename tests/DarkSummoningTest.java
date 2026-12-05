import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.*;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.datasources.*;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.units.*;
import com.etheller.warsmash.util.*;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.CAbilityDarkSummoning;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;

/** Actual AUds effects: real world collision, CUnit target filtering and pathing-aware repositioning; no renderer. */
public final class DarkSummoningTest {
    static void check(boolean v,String message){if(!v)throw new AssertionError(message);}
    static <T>T allocate(Class<T> type)throws Exception {Class<?> u=Class.forName("sun.misc.Unsafe");Field f=u.getDeclaredField("theUnsafe");f.setAccessible(true);return type.cast(u.getMethod("allocateInstance",Class.class).invoke(f.get(null),type));}
    static void set(Class<?> type,Object obj,String name,Object value)throws Exception {Field f=type.getDeclaredField(name);f.setAccessible(true);f.set(obj,value);}
    static TestSimulation game()throws Exception {
        TestSimulation game=allocate(TestSimulation.class);Rectangle bounds=new Rectangle(-2048,-2048,4096,4096);
        game.world=new CWorldCollision(bounds,16);War3MapWpm wpm=new War3MapWpm(null);wpm.getSize()[0]=128;wpm.getSize()[1]=128;wpm.setPathing(new short[16384]);
        game.pathing=new PathingGrid(wpm,new float[]{-2048,-2048});game.regions=new CRegionManager(bounds,game.pathing);
        game.player=new CPlayer(new CRace(1),new float[2],new War3MapConfigPlayer(0),null);
        return game;
    }
    static CUnit unit(TestSimulation game,int id,float x,float y,int owner,CTargetType targetedAs)throws Exception {
        CUnitType type=allocate(CUnitType.class);set(CUnitType.class,type,"typeId",War3ID.fromString("hfoo"));set(CUnitType.class,type,"movementType",MovementType.FOOT);set(CUnitType.class,type,"collisionSize",8f);
        CUnit unit=allocate(CUnit.class);set(CWidget.class,unit,"handleId",id);set(CWidget.class,unit,"x",x);set(CWidget.class,unit,"y",y);set(CWidget.class,unit,"life",100f);
        set(CUnit.class,unit,"unitType",type);set(CUnit.class,unit,"playerIndex",owner);set(CUnit.class,unit,"targetedAs",EnumSet.of(targetedAs));set(CUnit.class,unit,"classifications",EnumSet.noneOf(CUnitClassification.class));
        set(CUnit.class,unit,"abilities",new ArrayList<>());set(CUnit.class,unit,"containingRegions",new LinkedHashSet<>());set(CUnit.class,unit,"priorContainingRegions",new LinkedHashSet<>());
        game.world.addUnit(unit);return unit;
    }
    static void notMoved(CUnit unit,float x,float y,String name){check(unit.getX()==x&&unit.getY()==y,name+" moved");}
    static CAbilityDarkSummoning spell(GameObject object){CAbilityDarkSummoning s=new CAbilityDarkSummoning(90,War3ID.fromString("A003"));s.populate(object,1);return s;}
    public static void main(String[] args)throws Exception {
        Path gameDir=Path.of(args[0]),map=Path.of(args[1]),project=Path.of(args[2]);List<DataSource> sources=new ArrayList<>();
        for(String f:List.of("war3.mpq","War3x.mpq","War3xLocal.mpq","war3patch.mpq"))sources.add(new StormDataSource(gameDir.resolve(f).toString()));
        sources.add(new FolderDataSource(project.resolve("resources")));sources.add(new StormDataSource(map.toString()));
        try(DataSource source=new CompoundDataSource(sources)) {
            ObjectData abilities=Warcraft3MapRuntimeObjectData.load(source,true).getAbilities();
            GameObject object=abilities.get("A003");
            CAbility registered=new CAbilityData(abilities,source).createAbility(War3ID.fromString("A003"),91);
            check(registered instanceof CAbilityDarkSummoning,"A003 did not resolve to registered AUds implementation; rebuild core jar");
            CAbilityDarkSummoning spell=(CAbilityDarkSummoning)registered;
            check(spell.getCode().toString().equals("AUds")&&spell.getAlias().toString().equals("A003"),"alias/code");
            check(spell.getBaseOrderId()==OrderIds.darksummoning,"wrong order");
            check(spell.getNumberOfUnits()==1&&spell.getAreaOfEffect()==100&&spell.getCastingDelay()==1&&spell.isUseTeleportClustering(),"real w3a/inherited parameters");
            check(spell.getManaCost()==0&&spell.getCooldown()==1.5f&&spell.getCastRange()==99999,"map common parameters");
            verifyMapEffect(object);verifyInterrupted(object);verifyRemoved(object,false);verifyRemoved(object,true);verifyMultiUnit(false);verifyMultiUnit(true);
        }
        System.out.println("DarkSummoningTest PASS: real A003 merged data; delayed area-to-caster teleport; count/range/owner/dead/hidden/removed/structure filters; no caster movement; real collision/pathing and effect cleanup; interruption/removal/death; clustered and offset-preserving multi-unit variants");
    }
    static void verifyMapEffect(GameObject object)throws Exception {
        TestSimulation g=game();CUnit caster=unit(g,1,-500,-500,0,CTargetType.GROUND);
        CUnit nearest=unit(g,2,600,600,0,CTargetType.GROUND);nearest.setInvulnerable(true);nearest.setMagicImmune(true);
        CUnit neighbour=unit(g,3,640,600,0,CTargetType.GROUND),enemy=unit(g,4,599,600,1,CTargetType.GROUND),outside=unit(g,5,800,600,0,CTargetType.GROUND);
        CUnit dead=unit(g,6,600,599,0,CTargetType.GROUND),hidden=unit(g,7,601,600,0,CTargetType.GROUND),removed=unit(g,8,600,601,0,CTargetType.GROUND),building=unit(g,9,599,599,0,CTargetType.STRUCTURE);
        set(CWidget.class,dead,"life",0f);set(CUnit.class,hidden,"hidden",true);set(CUnit.class,removed,"removed",true);
        CAbilityDarkSummoning s=spell(object);AbilityPointTarget target=new AbilityPointTarget(600,600);
        check(s.doEffect(g,caster,target),"did not begin delay");notMoved(nearest,600,600,"before delay");
        g.tick=(int)StrictMath.ceil(1/WarsmashConstants.SIMULATION_STEP_TIME)-1;check(s.doChannelTick(g,caster,target),"completed before delay");notMoved(nearest,600,600,"during delay");
        g.tick++;check(!s.doChannelTick(g,caster,target),"did not complete");s.doChannelEnd(g,caster,target,false);
        check(nearest.getX()<0&&nearest.getY()<0&&StrictMath.hypot(nearest.getX()+500,nearest.getY()+500)<160,"selected unit not near caster");
        notMoved(caster,-500,-500,"caster");notMoved(neighbour,640,600,"over-count neighbour");notMoved(enemy,599,600,"enemy");notMoved(outside,800,600,"outside");notMoved(dead,600,599,"dead");notMoved(hidden,601,600,"hidden");notMoved(removed,600,601,"removed");notMoved(building,599,599,"structure");
        check(g.repositions==1,"wrong unit count");check(g.createdEffects==g.removedEffects,"effect leak");
        int[] old={0},destination={0};g.world.enumUnitsInRange(600,600,10,u->{if(u==nearest)old[0]++;return false;});g.world.enumUnitsInRange(nearest.getX(),nearest.getY(),10,u->{if(u==nearest)destination[0]++;return false;});
        check(old[0]==0&&destination[0]==1,"collision registration not moved");
        check(!s.doChannelTick(g,caster,target)&&g.repositions==1,"teleported twice");
    }
    static void verifyInterrupted(GameObject object)throws Exception {
        TestSimulation g=game();CUnit caster=unit(g,1,0,0,0,CTargetType.GROUND),target=unit(g,2,600,600,0,CTargetType.GROUND);CAbilityDarkSummoning s=spell(object);
        s.doEffect(g,caster,target);s.doChannelEnd(g,caster,target,true);g.tick=1000;
        check(!s.doChannelTick(g,caster,target),"interrupted channel active");notMoved(target,600,600,"interrupted target");check(g.repositions==0&&g.createdEffects==g.removedEffects,"interruption effects or move");
    }
    static void verifyRemoved(GameObject object,boolean death)throws Exception {
        TestSimulation g=game();CUnit caster=unit(g,1,0,0,0,CTargetType.GROUND),target=unit(g,2,600,600,0,CTargetType.GROUND);CAbilityDarkSummoning s=spell(object);
        s.doEffect(g,caster,target);if(death)s.onDeath(g,caster);else s.onRemove(g,caster);g.tick=1000;
        check(!s.doChannelTick(g,caster,target),"removed/dead ability channel active");s.doChannelEnd(g,caster,target,true);
        notMoved(target,600,600,"removed/dead ability target");check(g.repositions==0&&g.createdEffects==g.removedEffects,"remove/death leaked effect");
    }
    static void verifyMultiUnit(boolean cluster)throws Exception {
        DataTable table=new DataTable(StringBundle.EMPTY);Element data=new Element("A003",table);table.put("A003",data);
        data.setField("code","AUds");data.setField("DataA1","2");data.setField("DataB1","0");data.setField("DataC1",cluster?"1":"0");data.setField("Area1","100");data.setField("targs1",List.of("ground","air","player","vuln","invu"));
        TestSimulation g=game();CUnit caster=unit(g,1,-500,-500,0,CTargetType.GROUND),a=unit(g,2,600,600,0,CTargetType.GROUND),b=unit(g,3,650,600,0,CTargetType.GROUND);
        set(CUnit.class,a,"pathingDisabled",true);set(CUnit.class,b,"pathingDisabled",true);
        CAbilityDarkSummoning s=spell(data);AbilityPointTarget target=new AbilityPointTarget(600,600);s.doEffect(g,caster,target);check(!s.doChannelTick(g,caster,target),"zero delay");s.doChannelEnd(g,caster,target,false);
        check(a.getX()==-500&&a.getY()==-500,"multi first landing");check(b.getX()==(cluster?-500:-450)&&b.getY()==-500,"clustering/offset ignored");check(g.repositions==2,"multi count");notMoved(caster,-500,-500,"multi caster");check(g.createdEffects==g.removedEffects,"multi effects");
    }
    public static final class TestSimulation extends CSimulation {
        CWorldCollision world;CRegionManager regions;PathingGrid pathing;CPlayer player;int tick,repositions,createdEffects,removedEffects;
        private TestSimulation(){super(null,0,null,null,null,null,null,null,null,null,null,null,null,null,null);}
        @Override public CWorldCollision getWorldCollision(){return world;}
        @Override public CRegionManager getRegionManager(){return regions;}
        @Override public PathingGrid getPathingGrid(){return pathing;}
        @Override public CPlayer getPlayer(int index){return player;}
        @Override public int getGameTurnTick(){return tick;}
        @Override public void unitRepositioned(CUnit unit){repositions++;}
        @Override public void createTemporarySpellEffectOnUnit(CUnit unit,War3ID alias,CEffectType type){createdEffects++;removedEffects++;}
        @Override public SimulationRenderComponentModel spawnSpellEffectOnPoint(float x,float y,float facing,War3ID alias,CEffectType type,int index){createdEffects++;return new SimulationRenderComponentModel(){boolean removed;public void remove(){check(!removed,"double remove");removed=true;removedEffects++;}public void setHeight(float v){}};}
    }
}
