package com.etheller.warsmash.portable;
import java.io.IOException;
import java.nio.*;
import java.util.Arrays;

/** Classic embedded-mipmap BLP1 decoding without ImageIO, Skia, or colour-space conversion. */
public final class ClassicBlp {
 public interface ExternalMip { byte[] read(int level)throws IOException; }
 public static BufferedImage decode(byte[] data)throws IOException { return decode(data,0,null); }
 public static BufferedImage decode(byte[] data,int level,ExternalMip external)throws IOException {
  if(level<0||level>=16)throw new IOException("Invalid BLP mip level: "+level);
  if(data.length>=28&&data[0]=='B'&&data[1]=='L'&&data[2]=='P'&&data[3]=='0') {
   if(external==null)throw new IOException("BLP0 requires external .b00/.b01 mip files");
   ByteBuffer original=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
   int encoding=original.getInt(4),metadataLength;
   if(encoding==0){if(data.length<32)throw new IOException("Missing BLP0 JPEG header size");int header=original.getInt(28);if(header<0||header>1048576||(long)32+header>data.length)throw new IOException("Invalid BLP0 JPEG header");metadataLength=4+header;}
   else if(encoding==1){metadataLength=1024;if(data.length<28+metadataLength)throw new IOException("Truncated BLP0 palette");}
   else throw new IOException("Unsupported BLP0 encoding");
   byte[] mip=external.read(level);if(mip==null||mip.length==0||mip.length>134217728)throw new IOException("Missing/oversized external BLP0 mip "+level);
   int offset=156+metadataLength;byte[] embedded=new byte[offset+mip.length];
   System.arraycopy(data,0,embedded,0,28);embedded[3]='1';
   System.arraycopy(data,28,embedded,156,metadataLength);System.arraycopy(mip,0,embedded,offset,mip.length);
   ByteBuffer table=ByteBuffer.wrap(embedded).order(ByteOrder.LITTLE_ENDIAN);table.putInt(28+level*4,offset);table.putInt(92+level*4,mip.length);
   return decode(embedded,level,null);
  }
  if(data.length<156||data[0]!='B'||data[1]!='L'||data[2]!='P'||data[3]!='1')throw new IOException("Expected classic BLP0/BLP1");
  ByteBuffer b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
  int baseWidth=b.getInt(12),baseHeight=b.getInt(16);
  if(baseWidth<=0||baseHeight<=0)throw new IOException("Invalid BLP dimensions");
  int encoding=b.getInt(4),alpha=b.getInt(8),w=Math.max(1,baseWidth>>>level),h=Math.max(1,baseHeight>>>level),offset=b.getInt(28+level*4),length=b.getInt(92+level*4);
  if(offset==0||length==0)throw new IOException("Missing BLP mip "+level);
  if(w<=0||h<=0||(long)w*h>16777216L||offset<0||length<0||(long)offset+length>data.length)throw new IOException("Invalid BLP1 mip dimensions/range");
  if(alpha!=0&&alpha!=1&&alpha!=4&&alpha!=8)throw new IOException("Invalid BLP1 alpha depth: "+alpha);
  BufferedImage image;
  if(encoding==0){
   if(data.length<160)throw new IOException("Truncated BLP JPEG header size");int header=b.getInt(156);
   if(header<0||header>1048576||(long)160+header>data.length||(long)header+length>134217728L)throw new IOException("Invalid shared JPEG header range");
   if(alpha!=0&&alpha!=8)throw new IOException("JPEG BLP1 requires 0 or 8 alpha bits");
   byte[] jpeg=Arrays.copyOfRange(data,160,160+header+length);
   System.arraycopy(data,offset,jpeg,header,length);
   RawJpeg.Frame frame=RawJpeg.decode(jpeg);
   if(frame.width!=w||frame.height!=h||(frame.componentCount()!=4&&frame.componentCount()!=3)||alpha==8&&frame.componentCount()!=4)throw new IOException("BLP JPEG component/dimension mismatch");
   image=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
   // The desktop plugin preserves JPEG's fourth component even when the BLP
   // header says alpha=0 (e.g. Campaign-Fade.blp). Keep the actual channel.
   for(int y=0;y<h;y++)for(int x=0;x<w;x++){
    int blue=frame.sample(0,x,y),green=frame.sample(1,x,y),red=frame.sample(2,x,y),a=frame.componentCount()==4?frame.sample(3,x,y):255;
    image.setRGB(x,y,(a<<24)|(red<<16)|(green<<8)|blue);
   }
   return image;
  }
  if(encoding!=1||data.length<1180)throw new IOException("Unsupported/truncated BLP1 palette");
  int count=w*h;long alphaBytes=((long)count*alpha+7)/8;
  if((long)offset+count+alphaBytes>data.length||length<count+alphaBytes)throw new IOException("Truncated BLP1 index/alpha plane");
  image=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
  for(int i=0;i<count;i++){int palette=data[offset+i]&255,rgb=b.getInt(156+palette*4)&0xffffff,a=255;
   if(alpha==8)a=data[offset+count+i]&255;
   else if(alpha!=0){int bit=i*alpha;a=((data[offset+count+bit/8]>>>(bit%8))&((1<<alpha)-1))*255/((1<<alpha)-1);}
   image.setRGB(i%w,i/w,(a<<24)|rgb);
  }
  return image;
 }
}
