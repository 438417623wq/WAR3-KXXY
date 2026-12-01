package com.etheller.warsmash.util;

import java.util.*;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;

/** CPU-only parser probe shared by desktop/Android. Does not render or execute JASS. */
public final class MapMetadataProbe {
 private MapMetadataProbe(){}
 public static final class Result {
  public String map,backend,lastStage="REQUESTED",failedStage="",error="";
  public long elapsedMillis;
  public boolean metadataComplete;
  public final List<String> passedStages=new ArrayList<>();
 }
 public static Result inspect(DataSource base,java.io.File file,String displayName) {
  Result result=new Result();result.map=displayName;result.backend=System.getProperty("warsmash.mpq.backend","java");long start=System.nanoTime();String stage="MPQ_OPEN";
  try(War3Map map=new War3Map(base,file)) {
   pass(result,stage);stage="W3I";War3MapW3i info=map.readMapInformation();pass(result,stage);
   stage="W3E";map.readEnvironment();pass(result,stage);
   stage="WPM";map.readPathing();pass(result,stage);
   stage="DOO";map.readDoodads(info);pass(result,stage);
   stage="UNITS";if(!map.has("war3mapUnits.doo"))throw new java.io.IOException("Map has no war3mapUnits.doo; strict metadata probe cannot parse units (not proof of map protection)");map.readUnits(info);pass(result,stage);
   stage="JASS_ENTRY_PRESENT";
   if(!map.has("war3map.j")&&!map.has("Scripts\\war3map.j"))throw new java.io.IOException("No JASS entry script (Lua-only maps not supported by this probe)");
   pass(result,stage);result.metadataComplete=true;
  }catch(Exception|LinkageError e){result.failedStage=stage;result.error=describe(e);}
  result.elapsedMillis=(System.nanoTime()-start)/1000000;return result;
 }
 private static void pass(Result r,String stage){r.lastStage=stage;r.passedStages.add(stage);}
 private static String describe(Throwable e){StringBuilder b=new StringBuilder();for(int i=0;e!=null&&i<4;i++,e=e.getCause()){if(i>0)b.append(" <- ");b.append(e.getClass().getName()).append(": ").append(e.getMessage());}return b.toString();}
}
