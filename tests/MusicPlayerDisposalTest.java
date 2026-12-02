import java.lang.reflect.*;
import com.badlogic.gdx.audio.Music;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MusicPlayerLibGDX;

/** Checks resource ownership without an audio device or asset substitutions. */
public final class MusicPlayerDisposalTest {
    public static void main(String[] args)throws Exception {
        int[] stopped={0},disposed={0},paused={0};
        Music stream=(Music)Proxy.newProxyInstance(MusicPlayerDisposalTest.class.getClassLoader(),new Class[]{Music.class},(proxy,method,values)->{
            if(method.getName().equals("stop"))stopped[0]++;
            if(method.getName().equals("dispose"))disposed[0]++;
            if(method.getName().equals("pause"))paused[0]++;
            if(method.getReturnType()==boolean.class)return false;
            if(method.getReturnType()==float.class)return 0f;
            return null;
        });
        MusicPlayerLibGDX player=new MusicPlayerLibGDX(null,null);
        Field tracks=MusicPlayerLibGDX.class.getDeclaredField("currentMusics");tracks.setAccessible(true);tracks.set(player,new Music[]{stream});
        Field active=MusicPlayerLibGDX.class.getDeclaredField("currentMusicActive");active.setAccessible(true);active.set(player,true);
        player.stopMusic();if(paused[0]!=1||disposed[0]!=0)throw new AssertionError("Pause must retain stream");
        player.dispose();player.dispose();
        if(stopped[0]!=1||disposed[0]!=1||tracks.get(player)!=null||(Boolean)active.get(player))throw new AssertionError("Dispose must stop and release each owned stream once");
        player.update();
        System.out.println("MUSIC_DISPOSAL_TEST PASS pause retains stream; dispose stops/releases once; update stays inactive");
    }
}
