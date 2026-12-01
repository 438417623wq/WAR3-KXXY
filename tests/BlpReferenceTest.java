import java.nio.file.*;
import java.util.*;
import com.etheller.warsmash.portable.*;

public final class BlpReferenceTest {
 public static void main(String[] args)throws Exception {
  Path folder=Paths.get(args[0]);List<String> rows=Files.readAllLines(folder.resolve("manifest.tsv"));
  List<String> result=new ArrayList<>();result.add("id\tpath\tmaxError\tmeanError\talphaMaxError\tchannelsOverOne\tstatus");int pass=0,fail=0;
  long start=System.nanoTime();
  for(int line=1;line<rows.size();line++){
   String[] f=rows.get(line).split("\t",-1);if(!f[f.length-1].equals("OK"))continue;String id=f[0];
   try{
    BufferedImage image=ClassicBlp.decode(Files.readAllBytes(folder.resolve(id+".blp")));
    int w=Integer.parseInt(f[4]),h=Integer.parseInt(f[5]);if(image.getWidth()!=w||image.getHeight()!=h)throw new AssertionError("Wrong size");
    byte[] reference=Files.readAllBytes(folder.resolve(id+".rgba")),actual=new byte[w*h*4];int max=0,alphaMax=0,over=0;long sum=0;
    for(int y=0;y<h;y++)for(int x=0;x<w;x++) {int p=(y*w+x)*4,value=image.getRGB(x,y);actual[p]=(byte)(value>>>16);actual[p+1]=(byte)(value>>>8);actual[p+2]=(byte)value;actual[p+3]=(byte)(value>>>24);}
    for(int i=0;i<actual.length;i++){int d=Math.abs((actual[i]&255)-(reference[i]&255));max=Math.max(max,d);sum+=d;if(i%4==3)alphaMax=Math.max(alphaMax,d);if(d>1)over++;}
    Files.write(folder.resolve(id+"-portable.rgba"),actual);
    result.add(id+"\t"+f[1]+"\t"+max+"\t"+((double)sum/actual.length)+"\t"+alphaMax+"\t"+over+"\t"+(max<=1?"PASS":"FAIL"));
    if(max<=1)pass++;else fail++;
   }catch(Exception|AssertionError e){result.add(id+"\t"+f[1]+"\t\t\t\t\tERROR "+e);fail++;}
  }
  Files.write(folder.resolve("portable-comparison.tsv"),result);System.out.println("Portable BLP vs desktop: pass="+pass+" fail="+fail+" seconds="+((System.nanoTime()-start)/1e9));
  if(fail>0||pass<50)throw new AssertionError("BLP reference acceptance not met");
 }
}
