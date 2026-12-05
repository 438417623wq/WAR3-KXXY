import java.io.*;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;
import com.etheller.warsmash.datasources.*;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.units.*;
import com.etheller.warsmash.units.custom.*;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityGenericDoNothing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.google.common.io.LittleEndianDataInputStream;
import com.google.gson.*;

/** Headless registry/data audit. JASS is read as text, never executed. Registration is NOT an effect test. */
public final class AllUnitsAbilityAudit {
    static final Gson JSON=new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    static final Map<String,List<Map<String,Object>>> references=new TreeMap<>();
    static Map<String,Object> row(Object... values) {Map<String,Object> m=new LinkedHashMap<>();for(int i=0;i<values.length;i+=2)m.put((String)values[i],values[i+1]);return m;}
    static void reference(String alias,String kind,String owner,int line) {
        if(alias.length()==4)references.computeIfAbsent(alias,k->new ArrayList<>()).add(row("kind",kind,"owner",owner,"scriptLine",line));
    }
    static List<String> ids(String value) {List<String> out=new ArrayList<>();for(String s:value.split(","))if(s.trim().length()==4)out.add(s.trim());return out;}
    static String sha(Path p)throws Exception {try(InputStream in=Files.newInputStream(p)){MessageDigest md=MessageDigest.getInstance("SHA-256");byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)md.update(b,0,n);return HexFormat.of().formatHex(md.digest());}}
    static void save(Path out,String file,Object value)throws Exception {Files.writeString(out.resolve(file),JSON.toJson(value),StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW);}
    static String csv(Object value) {return "\""+String.valueOf(value==null?"":value).replace("\"","\"\"")+"\"";}
    static Map<String,List<String>> jsonSources(DataSource source)throws Exception {
        Map<String,List<String>> result=new TreeMap<>();
        for(String path:source.getListfile())if(path.replace('\\','/').toLowerCase(Locale.ROOT).startsWith("abilitybehaviors/")&&path.toLowerCase(Locale.ROOT).endsWith(".json")) {
            try(InputStream in=source.getResourceAsStream(path);Reader reader=new InputStreamReader(in,StandardCharsets.UTF_8)) {
                JsonObject root=JsonParser.parseReader(reader).getAsJsonObject();
                for(JsonElement behavior:root.getAsJsonArray("abilityList"))for(JsonElement id:behavior.getAsJsonObject().getAsJsonArray("ids"))
                    result.computeIfAbsent(id.getAsJsonObject().get("id").getAsString(),k->new ArrayList<>()).add(path);
            }
        }
        return result;
    }
    static Map<String,Object> coverage(List<Map<String,Object>> rows,String kind) {
        List<Map<String,Object>> group=new ArrayList<>();
        for(Map<String,Object> r:rows)if(references.get((String)r.get("alias")).stream().anyMatch(ref->kind.equals(ref.get("kind"))))group.add(r);
        Set<String> missingCodes=new TreeSet<>();int missing=0,registered=0,errors=0;
        for(Map<String,Object> r:group) {
            if("REGISTERED_UNVERIFIED".equals(r.get("status")))registered++;
            else if("CONSTRUCTION_ERROR".equals(r.get("status")))errors++;
            else {missing++;missingCodes.add((String)r.get("resolvedCode"));}
        }
        return row("aliases",group.size(),"registeredUnverifiedAliases",registered,"missingAliases",missing,"missingCodeCount",missingCodes.size(),"missingCodes",missingCodes,"constructionErrors",errors);
    }
    static String implementationSource(CAbilityData registry,String alias)throws Exception {
        try{return (String)CAbilityData.class.getMethod("getImplementationSource",War3ID.class).invoke(registry,War3ID.fromString(alias));}
        catch(NoSuchMethodException e){return "UNAVAILABLE_IN_COMPILED_BASELINE";}
    }
    public static void main(String[] args)throws Exception {
        if(args.length!=4)throw new IllegalArgumentException("game-directory map-path project-root new-output-directory");
        Path game=Path.of(args[0]).toAbsolutePath(),map=Path.of(args[1]).toAbsolutePath(),project=Path.of(args[2]).toAbsolutePath(),out=Path.of(args[3]).toAbsolutePath();
        Files.createDirectory(out);String before=sha(map);
        List<DataSource> sources=new ArrayList<>();
        for(String name:List.of("war3.mpq","War3x.mpq","War3xLocal.mpq","war3patch.mpq"))sources.add(new StormDataSource(game.resolve(name).toString()));
        sources.add(new FolderDataSource(project.resolve("resources")));
        sources.add(new StormDataSource(map.toString()));
        try(DataSource source=new CompoundDataSource(sources)) {
            Warcraft3MapRuntimeObjectData data=Warcraft3MapRuntimeObjectData.load(source,true);
            ObjectData units=data.getUnits(),abilities=data.getAbilities();
            CAbilityData registry=new CAbilityData(abilities,source);
            Field definitionsField=CAbilityData.class.getDeclaredField("codeToAbilityTypeDefinition");definitionsField.setAccessible(true);
            Map<?,?> definitions=(Map<?,?>)definitionsField.get(registry);
            Map<String,List<String>> configSources=jsonSources(source);
            String script;
            try(InputStream in=source.getResourceAsStream("war3map.j")){script=new String(in.readAllBytes(),StandardCharsets.UTF_8);}
            Pattern created=Pattern.compile("CreateUnit\\(\\s*p,\\s*'([^']{4})'"), selected=Pattern.compile("SelectHeroSkill\\(\\s*u,\\s*'([^']{4})'");
            Map<String,Integer> counts=new TreeMap<>();Map<String,Integer> firstLine=new TreeMap<>();
            List<Map<String,Object>> presets=new ArrayList<>();String current="";int createCount=0;
            String[] lines=script.split("\\R");
            for(int ln=0;ln<lines.length;ln++) {
                Matcher m=created.matcher(lines[ln]);if(m.find()){current=m.group(1);counts.merge(current,1,Integer::sum);firstLine.putIfAbsent(current,ln+1);createCount++;}
                m=selected.matcher(lines[ln]);if(m.find()){String alias=m.group(1);presets.add(row("unitId",current,"alias",alias,"scriptLine",ln+1));reference(alias,"SelectHeroSkill",current,ln+1);}
            }
            List<Map<String,Object>> unitRows=new ArrayList<>();
            for(String id:counts.keySet()) {
                GameObject unit=units.get(id);
                if(unit==null){unitRows.add(row("unitId",id,"count",counts.get(id),"error","missing unit object"));continue;}
                List<String> uabi=ids(unit.getField("abilList")),uhab=ids(unit.getField("heroAbilList"));
                unitRows.add(row("unitId",id,"name",unit.getName(),"count",counts.get(id),"firstScriptLine",firstLine.get(id),"uabi",uabi,"uhab",uhab));
                for(String a:uabi)reference(a,"uabi",id,firstLine.get(id));
                for(String a:uhab)reference(a,"uhab",id,firstLine.get(id));
            }
            War3ObjectDataChangeset changes=new War3ObjectDataChangeset('a');
            try(LittleEndianDataInputStream in=new LittleEndianDataInputStream(source.getResourceAsStream("war3map.w3a"))){if(!changes.load(in,data.getWts(),true))throw new IOException("Rejected w3a");}
            Map<String,String> parents=new TreeMap<>();
            for(Map.Entry<War3ID,ObjectDataChangeEntry> e:changes.getCustom().entrySet()){parents.put(e.getKey().toString(),e.getValue().getOldId().toString());reference(e.getKey().toString(),"custom-w3a",e.getValue().getOldId().toString(),0);}
            List<Map<String,Object>> rows=new ArrayList<>(),missing=new ArrayList<>(),errors=new ArrayList<>();Set<String> missingCodes=new TreeSet<>();int available=0;
            for(String alias:references.keySet()) {
                GameObject object=abilities.get(alias);String code=object==null?"":object.readSLKTag("code");
                Map<String,Object> r=row("alias",alias,"customParent",parents.get(alias),"resolvedCode",code,"name",object==null?"":object.getName(),"references",references.get(alias),"implementationSource",implementationSource(registry,alias),"effectTest","NOT_RUN");
                if(object==null){r.put("status","MISSING_OBJECT");missing.add(r);}
                else try {
                    CAbilityType<?> type=registry.getAbilityType(War3ID.fromString(alias));
                    if(type==null){r.put("status","MISSING_IMPLEMENTATION");missingCodes.add(code);missing.add(r);}
                    else {
                        CAbility ability=type.createAbility(10000+rows.size());
                        r.put("implementation",ability.getClass().getName());r.put("definition",definitions.get(War3ID.fromString(code)).getClass().getName());
                        r.put("implementationAlias",String.valueOf(ability.getAlias()));r.put("implementationCode",String.valueOf(ability.getCode()));
                        r.put("levels",type.getLevelCount());
                        String impl=ability.getClass().getName();Path javaSource=project.resolve("core/src/"+impl.replace('.','/')+".java");
                        r.put("javaSource",Files.exists(javaSource)?javaSource.toString():null);
                        r.put("configSources",configSources.getOrDefault(code,List.of()));
                        r.put("status",ability instanceof CAbilityGenericDoNothing?"NO_OP_IMPLEMENTATION":"REGISTERED_UNVERIFIED");
                        if(ability instanceof CAbilityGenericDoNothing)missing.add(r);else available++;
                    }
                }catch(Exception e){r.put("status","CONSTRUCTION_ERROR");r.put("error",e.toString());errors.add(r);}
                if(object!=null) {
                    Map<String,Object> fields=new LinkedHashMap<>();
                    for(String name:List.of("code","levels","Cost1","Cool1","Rng1","Area1","Cast1","Dur1","HeroDur1","DataA1","DataB1","DataC1","targs1"))fields.put(name,object.getField(name));
                    r.put("level1Data",fields);
                }
                rows.add(r);
            }
            Map<String,Object> summary=row("map",map.toString(),"mapSha256",before,"gameDirectory",game.toString(),"resourceOverlay",project.resolve("resources").toString(),"scriptExecuted",false,"effectsTested",false,"unitCreateCalls",createCount,"uniqueUnitIds",counts.size(),"heroPresetCalls",presets.size(),"uniqueHeroPresetAliases",presets.stream().map(r->r.get("alias")).distinct().count(),"referencedAliases",rows.size(),"registeredUnverifiedAliases",available,"missingAliases",missing.size(),"missingCodes",missingCodes,"constructionErrors",errors.size(),"customAbilityParents",parents);
            summary.put("missingCodeCount",missingCodes.size());
            summary.put("heroCreatedUnits",counts.keySet().stream().filter(id->Character.isUpperCase(id.charAt(0))).count());
            summary.put("coverageByReferenceKind",row("SelectHeroSkill",coverage(rows,"SelectHeroSkill"),"uabi",coverage(rows,"uabi"),"uhab",coverage(rows,"uhab"),"custom-w3a",coverage(rows,"custom-w3a")));
            summary.put("compiledRegistryLocation",String.valueOf(CAbilityData.class.getProtectionDomain().getCodeSource().getLocation()));
            save(out,"summary.json",summary);save(out,"abilities.json",rows);save(out,"missing.json",missing);save(out,"construction-errors.json",errors);save(out,"units.json",unitRows);save(out,"hero-presets.json",presets);
            StringBuilder csv=new StringBuilder("alias,resolvedCode,status,implementationSource,implementation,javaSource,configSources,effectTest\r\n");
            for(Map<String,Object> r:rows){StringJoiner join=new StringJoiner(",");for(String key:List.of("alias","resolvedCode","status","implementationSource","implementation","javaSource","configSources","effectTest"))join.add(csv(r.get(key)));csv.append(join).append("\r\n");}
            Files.writeString(out.resolve("abilities.csv"),csv,StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW);
            if(!before.equals(sha(map)))throw new AssertionError("Map changed");
            System.out.println(JSON.toJson(summary));
        }
    }
}
