package com.etheller.warsmash.util;

import java.util.*;
import com.badlogic.gdx.Gdx;

/** Bounded, deduplicated evidence only: never substitutes or suppresses actual resource reads. */
public final class MissingResourceReport {
 private static final int LIMIT=2048;
 private static final Map<String,Entry> missing=new LinkedHashMap<>();
 private static long overflow;
 private static final class Entry {String path;String kind;long count;Entry(String path,String kind){this.path=path;this.kind=kind;}}
 private MissingResourceReport(){}
 public static synchronized void record(String path,String kind){
  String safe=path==null?"<null>":path;String key=kind+":"+safe.replace('/','\\').toLowerCase(Locale.ROOT);
  Entry e=missing.get(key);
  if(e==null){if(missing.size()>=LIMIT){overflow++;return;}e=new Entry(safe,kind);missing.put(key,e);if(Gdx.app!=null)Gdx.app.log("War3Missing",kind+" "+safe);}
  e.count++;
 }
 public static synchronized String snapshotJson(){
  com.badlogic.gdx.utils.JsonValue root=new com.badlogic.gdx.utils.JsonValue(com.badlogic.gdx.utils.JsonValue.ValueType.object);
  root.addChild("unique",new com.badlogic.gdx.utils.JsonValue(missing.size()));root.addChild("overflow_events",new com.badlogic.gdx.utils.JsonValue(overflow));
  com.badlogic.gdx.utils.JsonValue rows=new com.badlogic.gdx.utils.JsonValue(com.badlogic.gdx.utils.JsonValue.ValueType.array);
  for(Entry e:missing.values()){com.badlogic.gdx.utils.JsonValue row=new com.badlogic.gdx.utils.JsonValue(com.badlogic.gdx.utils.JsonValue.ValueType.object);row.addChild("path",new com.badlogic.gdx.utils.JsonValue(e.path));row.addChild("kind",new com.badlogic.gdx.utils.JsonValue(e.kind));row.addChild("count",new com.badlogic.gdx.utils.JsonValue(e.count));rows.addChild(row);}root.addChild("entries",rows);
  return root.toJson(com.badlogic.gdx.utils.JsonWriter.OutputType.json);
 }
 public static synchronized void reset(){missing.clear();overflow=0;}
 public static void flush(){if(Gdx.files==null)return;try{Gdx.files.local("diag/resources/missing.json").writeString(snapshotJson(),false,"UTF-8");}catch(Exception e){if(Gdx.app!=null)Gdx.app.error("War3Missing","Cannot write missing resource summary",e);}}
}
