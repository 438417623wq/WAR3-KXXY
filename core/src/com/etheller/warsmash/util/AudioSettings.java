package com.etheller.warsmash.util;

import java.util.*;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;

/** Common policy before either audio backend; only live looping channels are tracked. */
public final class AudioSettings {
    public enum Category { EFFECT, SPEECH, AMBIENT }
    private static final Map<Sound,Map<Long,Channel>> LOOPS = new WeakHashMap<>();
    private static boolean listening;
    private AudioSettings() { }
    private static final class Channel {
        final float volume; final Category category;
        Channel(float volume,Category category){this.volume=volume;this.category=category;}
    }
    public static Category categoryForPath(String path) {
        String normalized=path==null?"":path.replace('\\','/').toLowerCase(Locale.ROOT);
        return normalized.contains("/ambient/") || normalized.startsWith("ambient/")
                || normalized.contains("/ambience/") ? Category.AMBIENT : Category.EFFECT;
    }
    public static float volume(float requested,Category category) {
        GameSettings settings=GameSettings.get();
        if(!settings.enableSound || category==Category.SPEECH&&!settings.enableUnitSpeech
                || category==Category.AMBIENT&&!settings.enableAmbientSound) return 0f;
        return requested*settings.sfxVolume;
    }
    public static boolean speechEnabled() {
        boolean enabled=GameSettings.get().enableSound&&GameSettings.get().enableUnitSpeech;
        if(!enabled&&Boolean.getBoolean("warsmash.diag.audio"))System.out.println("[War3Audio] SPEECH_SKIPPED");
        return enabled;
    }
    public static synchronized void track(Sound sound,long id,float requested,Category category,boolean looping) {
        if(!looping||id<0)return;
        if(!listening){GameSettings.get().addListener(settings->refresh());listening=true;}
        LOOPS.computeIfAbsent(sound,key->new HashMap<>()).put(id,new Channel(requested,category));
    }
    private static synchronized void refresh() {
        for(Map.Entry<Sound,Map<Long,Channel>> sound:LOOPS.entrySet())
            for(Map.Entry<Long,Channel> channel:sound.getValue().entrySet())
                sound.getKey().setVolume(channel.getKey(),volume(channel.getValue().volume,channel.getValue().category));
    }
    public static synchronized void forget(Sound sound){LOOPS.remove(sound);}
    public static synchronized void forget(Sound sound,long id){Map<Long,Channel> channels=LOOPS.get(sound);if(channels!=null)channels.remove(id);}
}
