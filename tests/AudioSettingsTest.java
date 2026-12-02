import java.lang.reflect.*;
import java.util.*;
import com.badlogic.gdx.audio.Sound;
import com.etheller.warsmash.util.*;

public final class AudioSettingsTest {
    static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args) {
        GameSettings settings=GameSettings.get();settings.resetDefaults();settings.sfxVolume=0.5f;
        require(AudioSettings.volume(0.8f,AudioSettings.Category.EFFECT)==0.4f,"effect volume");
        settings.enableUnitSpeech=false;require(!AudioSettings.speechEnabled(),"speech gate");
        require(AudioSettings.volume(1,AudioSettings.Category.SPEECH)==0,"speech muted");
        require(AudioSettings.volume(1,AudioSettings.Category.EFFECT)==0.5f,"combat sound independent");
        settings.enableAmbientSound=false;require(AudioSettings.volume(1,AudioSettings.Category.AMBIENT)==0,"ambient gate");
        require(AudioSettings.categoryForPath("Sound\\Ambient\\Ashenvale\\night.wav")==AudioSettings.Category.AMBIENT,"path classification");
        Map<Long,Float> volumes=new HashMap<>();
        Sound sound=(Sound)Proxy.newProxyInstance(AudioSettingsTest.class.getClassLoader(),new Class[]{Sound.class},(proxy,method,values)->{
            if(method.getName().equals("hashCode"))return System.identityHashCode(proxy);
            if(method.getName().equals("equals"))return proxy==values[0];
            if(method.getName().equals("setVolume")){volumes.put((Long)values[0],(Float)values[1]);return null;}
            if(method.getReturnType()==long.class)return 1L;return null;
        });
        AudioSettings.track(sound,11,0.8f,AudioSettings.Category.AMBIENT,true);settings.apply();
        require(volumes.get(11L)==0,"existing ambient loop mutes on apply");
        GameSettings.Snapshot before=settings.snapshot();settings.enableAmbientSound=true;settings.apply();require(volumes.get(11L)==0.4f,"existing loop resumes");
        settings.revert(before);require(volumes.get(11L)==0,"cancel restores loop policy");
        AudioSettings.forget(sound);settings.enableAmbientSound=true;settings.apply();require(volumes.get(11L)==0,"stopped channel not touched");
        System.out.println("AUDIO_SETTINGS_TEST PASS classification, speech/effect isolation, loop apply/revert");
    }
}
