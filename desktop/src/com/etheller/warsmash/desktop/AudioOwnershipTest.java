package com.etheller.warsmash.desktop;
import java.lang.reflect.*;
import com.badlogic.gdx.audio.*;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.*;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MusicPlayerLibGDX;

public final class AudioOwnershipTest {
 public static void main(String[] args) {
  int[] counters=new int[3];
  AudioFactory.setBackend(new AudioFactory.Backend(){
   public Sound sound(FileHandle source){throw new AssertionError("Unexpected sound factory");}
   public Music music(FileHandle source){counters[0]++;return (Music)Proxy.newProxyInstance(Music.class.getClassLoader(),new Class[]{Music.class},(proxy,method,values)->{
    if(method.getName().equals("dispose"))counters[1]++;if(method.getName().equals("pause"))counters[2]++;
    if(method.getReturnType()==boolean.class)return false;if(method.getReturnType()==float.class)return 0f;return null;
   });}
  });
  DataSource data=(DataSource)Proxy.newProxyInstance(DataSource.class.getClassLoader(),new Class[]{DataSource.class},(proxy,method,values)->method.getName().equals("has")&&!values[0].equals("missing.mp3"));
  MusicPlayerLibGDX player=new MusicPlayerLibGDX(data,new DataTable(StringBundle.EMPTY));
  player.playMusicEx("first.mp3",false,0,0,0);check(counters[0]==1&&counters[1]==0,"Initial track ownership");
  player.stopMusic();check(counters[1]==0,"Pause must preserve resumable handle");player.resumeMusic();
  player.playMusicEx("second.mp3",false,99,0,0);check(counters[0]==2&&counters[1]==1,"Replacing track disposes previous exactly once");
  check(player.playMusicEx("missing.mp3",false,0,0,0)==null,"Empty list returns null");check(counters[1]==2,"Missing replacement frees previous handle");
  player.playMusicEx(null,false,0,0,0);check(counters[1]==2,"Repeated empty stop does not double dispose");
  System.out.println("PASS: factory routing, pause/resume ownership, replacement disposal, missing track and index bounds");
 }
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
