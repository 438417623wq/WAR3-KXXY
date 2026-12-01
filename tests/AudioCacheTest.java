import java.io.*;
import java.nio.file.*;
import java.util.*;
import com.etheller.warsmash.portable.AudioCache;
public final class AudioCacheTest {
 static class Tracked extends ByteArrayInputStream {int closes;Tracked(byte[]b){super(b);}public void close()throws IOException{closes++;super.close();}}
 public static void main(String[]args)throws Exception {
  Path root=Files.createTempDirectory(Paths.get(args[0]),"audio-cache-test-");
  Tracked one=new Tracked(new byte[]{1,2,3}),two=new Tracked(new byte[]{3,2,1}),again=new Tracked(new byte[]{1,2,3});
  File a=AudioCache.store(root.toFile(),"WAV",one),b=AudioCache.store(root.toFile(),"wav",two),c=AudioCache.store(root.toFile(),"wav",again);
  if(a.equals(b)||!a.equals(c)||one.closes!=1||two.closes!=1||again.closes!=1)throw new AssertionError("Content identity or stream ownership");
  if(!Arrays.equals(Files.readAllBytes(a.toPath()),new byte[]{1,2,3})||!Arrays.equals(Files.readAllBytes(b.toPath()),new byte[]{3,2,1}))throw new AssertionError("Cache bytes");
  try{AudioCache.store(root.toFile(),"wav",new InputStream(){public int read()throws IOException{throw new IOException("fixture read error");}});throw new AssertionError("Read failure suppressed");}catch(IOException expected){}
  try(java.util.stream.Stream<Path> files=Files.list(root)){if(files.anyMatch(p->p.toString().endsWith(".partial")))throw new AssertionError("Partial file leaked");}
  System.out.println("PASS: distinct map audio bytes isolated, identical content reused, streams closed and failed copies leave no partial cache");
 }
}
