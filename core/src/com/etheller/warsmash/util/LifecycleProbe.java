package com.etheller.warsmash.util;

import com.badlogic.gdx.*;
import com.etheller.warsmash.*;

/** Explicit opt-in same-process lifecycle probe, separate from isolated map compatibility. */
public final class LifecycleProbe {
 private static int completed;
 private static boolean returning;
 private LifecycleProbe(){}
 public static void at300Ticks(){
  int target=Integer.getInteger("warsmash.probe.cycles",0);if(target<=0||returning)return;
  ApplicationListener listener=Gdx.app.getApplicationListener();
  if(!(listener instanceof Game)||!(((Game)listener).getScreen() instanceof WarsmashGdxMapScreen))return;
  returning=true;completed++;
  Gdx.app.log("War3Lifecycle","CYCLE_RUNNING_COMPLETE "+completed+"/"+target);
  ((WarsmashGdxMapScreen)((Game)listener).getScreen()).returnToMenu();
 }
 public static void returnedToMenu(){
  int target=Integer.getInteger("warsmash.probe.cycles",0);if(target<=0||!returning)return;
  System.gc();
  com.badlogic.gdx.utils.Timer.schedule(new com.badlogic.gdx.utils.Timer.Task(){@Override public void run(){
   Runtime r=Runtime.getRuntime();long used=r.totalMemory()-r.freeMemory();
   String row="{\"cycle\":"+completed+",\"java_used_bytes\":"+used+",\"java_committed_bytes\":"+r.totalMemory()+",\"returned_to_menu\":true}";
   Gdx.files.local("diag/lifecycle/cycles.jsonl").writeString(row+"\n",true,"UTF-8");Gdx.app.log("War3Lifecycle",row);
   if(completed>=target){Gdx.files.local("diag/lifecycle/complete.txt").writeString("cycles="+completed+"\n",false);Gdx.app.exit();return;}
   returning=false;
   ApplicationListener listener=Gdx.app.getApplicationListener();
   if(listener instanceof Game&&((Game)listener).getScreen() instanceof WarsmashGdxMenuScreen){((WarsmashGdxMenuScreen)((Game)listener).getScreen()).startMap(System.getProperty("warsmash.probe.map","Maps/FrozenThrone/(2)EchoIsles.w3x"));}
  }},1.0f);
 }
}
