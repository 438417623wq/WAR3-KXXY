package com.etheller.warsmash.util;

import com.badlogic.gdx.Gdx;
import java.util.LinkedHashMap;
import java.util.Map;

/** Shared milestone recorder: passing a metadata stage is never a runtime pass. */
public final class MapCompatReport {
 private static final Map<String,Long> stages=new LinkedHashMap<>();
 private static String map;
 private static int firstTick=-1;
 private static long generation;
 private static final Map<Object,Long> owners=new java.util.WeakHashMap<>();
 private static String canonical(String path){return path.replace('\\','/').toLowerCase(java.util.Locale.ROOT);}
 public static void bind(Object owner,String path){
  if(map==null||owner==null||path==null)return;
  String requested=canonical(map),candidate=canonical(path);
  if(candidate.equals(requested)||candidate.endsWith("/"+requested))owners.put(owner,generation);
 }
 public static void stage(Object owner,String name){if(java.util.Objects.equals(owners.get(owner),generation))stage(name);}
 public static String snapshotJson(){
  com.badlogic.gdx.utils.JsonValue root=new com.badlogic.gdx.utils.JsonValue(com.badlogic.gdx.utils.JsonValue.ValueType.object);
  root.addChild("map",new com.badlogic.gdx.utils.JsonValue(map));
  root.addChild("runtime_300_ticks",new com.badlogic.gdx.utils.JsonValue(stages.containsKey("RUN_300_TICKS")));
  com.badlogic.gdx.utils.JsonValue values=new com.badlogic.gdx.utils.JsonValue(com.badlogic.gdx.utils.JsonValue.ValueType.object);
  for(Map.Entry<String,Long> e:stages.entrySet())values.addChild(e.getKey(),new com.badlogic.gdx.utils.JsonValue(e.getValue()));root.addChild("stages",values);
  return root.toJson(com.badlogic.gdx.utils.JsonWriter.OutputType.json);
 }
 private MapCompatReport(){}
 public static void begin(String path){MissingResourceReport.reset();generation++;owners.clear();map=path;stages.clear();firstTick=-1;stage("REQUESTED");}
 public static void stage(String name){if(map==null||stages.containsKey(name))return;stages.put(name,System.currentTimeMillis());persist();}
 public static void tick(int tick){
  if(map==null)return;if(firstTick<0)firstTick=tick;
  final int elapsed=tick-firstTick;
  if(elapsed>=300&&!stages.containsKey("RUN_300_TICKS")){
   stage("RUN_300_TICKS");
   MissingResourceReport.flush();
   LifecycleProbe.at300Ticks();
  }
  final int snapshotTicks=Integer.getInteger("warsmash.probe.snapshotTicks",300);
  final String snapshotStage="SNAPSHOT_"+snapshotTicks;
  if(elapsed>=snapshotTicks&&!stages.containsKey(snapshotStage)){
   stage(snapshotStage);
   if(Boolean.getBoolean("warsmash.diag.probe") || System.getProperty("warsmash.probe.snapshotTicks") != null
     || Boolean.getBoolean("warsmash.probe.exitAtSnapshot") || Boolean.getBoolean("warsmash.probe.exitAfter300"))
    Gdx.app.log("War3RuntimeProbe","STATE "+RuntimeStateProbe.describe());
   final boolean desktop=Gdx.app.getType()==com.badlogic.gdx.Application.ApplicationType.Desktop;
   final boolean exitNow=desktop&&(Boolean.getBoolean("warsmash.probe.exitAtSnapshot")
     ||(Boolean.getBoolean("warsmash.probe.exitAfter300")&&snapshotTicks<=300));
   if(exitNow){
    try {
     com.badlogic.gdx.graphics.Pixmap image=com.badlogic.gdx.utils.ScreenUtils.getFrameBufferPixmap(0,0,Gdx.graphics.getBackBufferWidth(),Gdx.graphics.getBackBufferHeight());
     try{com.badlogic.gdx.graphics.PixmapIO.writePNG(Gdx.files.local("diag/maps/probe.png"),image,-1,true);}finally{image.dispose();}
    }catch(Exception e){Gdx.app.error("MapCompat","Probe screenshot failed",e);}
    Gdx.app.exit();
   }
  }
 }
 private static void persist(){
  if(Gdx.files==null||Gdx.app==null)return;
  try {
   Gdx.files.local("diag/maps/latest.json").writeString(snapshotJson(),false,"UTF-8");
   Gdx.app.log("MapCompat",map+" stage="+stages.keySet());
  }catch(Exception e){Gdx.app.error("MapCompat","Unable to save progress",e);}
 }
}
