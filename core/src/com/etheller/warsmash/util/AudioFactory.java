package com.etheller.warsmash.util;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;

/** Platform seam: Android may materialize MPQ streams; desktop keeps its native backend. */
public final class AudioFactory {
 public interface Backend {Sound sound(FileHandle source);Music music(FileHandle source);}
 private static Backend backend=new Backend(){public Sound sound(FileHandle source){return Gdx.audio.newSound(source);}public Music music(FileHandle source){return Gdx.audio.newMusic(source);}};
 private AudioFactory(){}
 public static void setBackend(Backend replacement){if(replacement==null)throw new IllegalArgumentException("Missing audio backend");backend=replacement;}
 public static Sound newSound(FileHandle source){return backend.sound(source);}
 public static Music newMusic(FileHandle source){return backend.music(source);}
}
