package com.etheller.warsmash.portable;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.audio.*;
import java.io.*;
import java.security.*;
/** Android's audio backend requires its own filesystem FileHandle subtype. */
public final class MobileAudio {
 public static Sound newSound(FileHandle file){return Gdx.audio.newSound(materialize(file));}
 public static Music newMusic(FileHandle file){return Gdx.audio.newMusic(materialize(file));}
 private static FileHandle materialize(FileHandle source){
  try {
   java.io.File cached=AudioCache.store(Gdx.files.local("audio-cache-v2").file(),source.extension(),source.read());
   return Gdx.files.absolute(cached.getAbsolutePath());
  }catch(Exception e){throw new com.badlogic.gdx.utils.GdxRuntimeException("Cannot load audio "+source.path(),e);}
 }
 private static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(java.util.Locale.ROOT,"%02x",v&255));return s.toString();}
}
