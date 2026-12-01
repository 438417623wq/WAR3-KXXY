import java.io.ByteArrayInputStream;
import java.nio.*;
import com.etheller.warsmash.portable.*;

public final class ImageCodecSmokeTest {
 public static void main(String[] args)throws Exception {
  for(int depth:new int[]{0,1,4,8}) {
   byte[] data=new byte[1180+2+(depth==8?2:depth==0?0:1)];
   ByteBuffer b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
   data[0]='B';data[1]='L';data[2]='P';data[3]='1';b.putInt(4,1);b.putInt(8,depth);b.putInt(12,2);b.putInt(16,1);b.putInt(28,1180);b.putInt(92,data.length-1180);
   b.putInt(156,0x00123456);b.putInt(160,0x00abcdef);data[1180]=0;data[1181]=1;
   if(depth>0){data[1182]=(byte)(depth==8?0:depth==4?0xf0:2);if(depth==8)data[1183]=(byte)255;}
   BufferedImage img=ImageIO.read(new ByteArrayInputStream(data));
   check(img.getRGB(0,0)==(depth==0?0xff123456:0x00123456),"BLP first pixel alpha depth "+depth);
   check(img.getRGB(1,0)==0xffabcdef,"BLP second pixel depth "+depth);
  }
  for(int descriptor:new int[]{0,16,32,48}) {
   byte[] tga=new byte[24];tga[2]=2;tga[12]=1;tga[14]=2;tga[16]=24;tga[17]=(byte)descriptor;
   tga[20]=(byte)255;tga[21]=(byte)255;
   BufferedImage img=ImageIO.tga(tga);int top=(descriptor&32)!=0?0:1;
   check(img.getRGB(0,top)==0xffff0000,"TGA orientation "+descriptor);
   check(img.getRGB(0,1-top)==0xff0000ff,"TGA second row "+descriptor);
  }
  byte[] rle=new byte[23];rle[2]=10;rle[12]=2;rle[14]=1;rle[16]=32;rle[17]=32;rle[18]=(byte)0x81;rle[19]=3;rle[20]=2;rle[21]=1;rle[22]=(byte)128;
  BufferedImage img=ImageIO.tga(rle);check(img.getRGB(0,0)==0x80010203&&img.getRGB(1,0)==0x80010203,"TGA RLE alpha");
  boolean rejected=false;try {ImageIO.tga(new byte[]{1,2});}catch(java.io.IOException e){rejected=true;}check(rejected,"truncated input rejection");
  System.out.println("PASS: BLP alpha 0/1/4/8, TGA orientation/RLE/alpha, truncated data");
 }
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
