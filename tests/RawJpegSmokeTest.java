import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import com.etheller.warsmash.portable.*;

public final class RawJpegSmokeTest {
 static void segment(DataOutputStream out,int marker,byte[] payload)throws Exception{out.writeShort(0xff00|marker);out.writeShort(payload.length+2);out.write(payload);}
 static byte[] jpeg(int components,boolean restarts,boolean separate)throws Exception{
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);out.writeShort(0xffd8);
  byte[] q=new byte[65];Arrays.fill(q,(byte)1);q[0]=0;segment(out,0xdb,q);
  byte[] h=new byte[36];h[0]=0;h[1]=1;h[17]=0;h[18]=16;h[19]=1;h[35]=0;segment(out,0xc4,h);
  ByteArrayOutputStream frame=new ByteArrayOutputStream();DataOutputStream f=new DataOutputStream(frame);f.writeByte(8);f.writeShort(8);f.writeShort(restarts?16:8);f.writeByte(components);
  for(int i=0;i<components;i++){f.writeByte(i+1);f.writeByte(17);f.writeByte(0);}segment(out,0xc0,frame.toByteArray());
  if(restarts)segment(out,0xdd,new byte[]{0,1});
  for(int scan=0;scan<(separate?components:1);scan++){
   ByteArrayOutputStream scanBytes=new ByteArrayOutputStream();DataOutputStream s=new DataOutputStream(scanBytes);s.writeByte(separate?1:components);
   for(int i=0;i<(separate?1:components);i++){s.writeByte(separate?scan+1:i+1);s.writeByte(0);}s.write(new byte[]{0,63,0});segment(out,0xda,scanBytes.toByteArray());
   int bits=(separate?1:components)*2;out.writeByte((1<<(8-bits))-1);
   if(restarts){out.writeShort(0xffd0);out.writeByte((1<<(8-bits))-1);}
  }
  out.writeShort(0xffd9);return bytes.toByteArray();
 }
 public static void main(String[] args)throws Exception{
  for(int n:new int[]{1,3,4})for(boolean restart:new boolean[]{false,true})for(boolean separate:new boolean[]{false,true}){
   byte[] data=jpeg(n,restart,separate);RawJpeg.Frame frame=RawJpeg.decode(data);check(frame.componentCount()==n,"component count");
   for(int c=0;c<n;c++)for(int y=0;y<frame.height;y++)for(int x=0;x<frame.width;x++)check(frame.sample(c,x,y)==128,"DC/restart/separate pixels");
   byte[] broken=data.clone();for(int i=0;i<broken.length-1;i++)if((broken[i]&255)==255&&(broken[i+1]&255)==192){broken[i+1]=(byte)194;break;}
   reject(broken,"progressive frame must reject");
   for(int i=0;i<data.length;i+=Math.max(1,data.length/17))reject(Arrays.copyOf(data,i),"truncated JPEG must reject");
  }
  byte[] actual=Files.readAllBytes(Paths.get(args[0]));BufferedImage img=ClassicBlp.decode(actual);check(img.getWidth()>0,"actual fixture");
  for(int i=0;i<156;i+=7)rejectBlp(Arrays.copyOf(actual,i));
  byte[] invalid=actual.clone();ByteBuffer.wrap(invalid).order(ByteOrder.LITTLE_ENDIAN).putInt(156,Integer.MAX_VALUE);rejectBlp(invalid);
  System.out.println("PASS: JPEG 1/3/4 raw components, DC blocks, restart markers, non-interleaved scans, truncation/progressive and corrupt BLP headers");
 }
 static void reject(byte[] d,String message)throws Exception{try{RawJpeg.decode(d);throw new AssertionError(message);}catch(IOException expected){}}
 static void rejectBlp(byte[] d)throws Exception{try{ClassicBlp.decode(d);throw new AssertionError("Invalid BLP accepted");}catch(IOException expected){}}
 static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
