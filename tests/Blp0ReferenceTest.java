import java.nio.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.*;
import com.etheller.warsmash.portable.ClassicBlp;

/** Convert real BLP1 fixtures to spec-equivalent BLP0 + .b00, compare reference reader. */
public final class Blp0ReferenceTest {
 public static void main(String[] args)throws Exception {
  Path fixtures=Paths.get(args[0]),out=Paths.get(args[1]);Files.createDirectories(out);int passed=0;
  for(String id:new String[]{"000","012","024","033","040","093"}){
   byte[] source=Files.readAllBytes(fixtures.resolve(id+".blp"));ByteBuffer b=ByteBuffer.wrap(source).order(ByteOrder.LITTLE_ENDIAN);
   int encoding=b.getInt(4),metadata=encoding==0?4+b.getInt(156):1024,offset=b.getInt(28),length=b.getInt(92);
   byte[] header=new byte[28+metadata];System.arraycopy(source,0,header,0,28);header[3]='0';System.arraycopy(source,156,header,28,metadata);
   byte[] mip=Arrays.copyOfRange(source,offset,offset+length);Path blp=out.resolve(id+".blp");Files.write(blp,header);Files.write(out.resolve(id+".b00"),mip);
   ImageReader reader=ImageIO.getImageReadersBySuffix("blp").next();java.awt.image.BufferedImage expected;
   try{reader.setInput(blp.toFile());expected=reader.read(0);}finally{reader.dispose();}
   com.etheller.warsmash.portable.BufferedImage actual=ClassicBlp.decode(header,0,level->level==0?mip:null);
   int max=0;int[] components=null;
   for(int y=0;y<actual.getHeight();y++)for(int x=0;x<actual.getWidth();x++){
    components=expected.getColorModel().getComponents(expected.getRaster().getDataElements(x,y,null),components,0);int value=actual.getRGB(x,y);
    for(int c=0;c<4;c++){int wanted=c==3?(expected.getColorModel().hasAlpha()?components[3]:255):components[c];int got=(value>>>(c==0?16:c==1?8:c==2?0:24))&255;max=Math.max(max,Math.abs(got-wanted));}
   }
   if(max>1)throw new AssertionError(id+" BLP0 maxError="+max);passed++;
   boolean rejected=false;try{ClassicBlp.decode(header);}catch(java.io.IOException e){rejected=true;}if(!rejected)throw new AssertionError("Missing external resolver must reject");
   System.out.println(id+" BLP0 reference maxError="+max);
  }
  byte[] palette=new byte[156+1024+4+1];ByteBuffer p=ByteBuffer.wrap(palette).order(ByteOrder.LITTLE_ENDIAN);palette[0]='B';palette[1]='L';palette[2]='P';palette[3]='1';p.putInt(4,1);p.putInt(12,4);p.putInt(16,4);p.putInt(28+4,1180);p.putInt(92+4,4);p.putInt(28+8,1184);p.putInt(92+8,1);p.putInt(156,0x00112233);
  if(ClassicBlp.decode(palette,1,null).getWidth()!=2||ClassicBlp.decode(palette,2,null).getWidth()!=1)throw new AssertionError("Mip dimensions");
  System.out.println("PASS: "+passed+" BLP0 external mip fixtures, missing resolver, embedded mip dimensions");
 }
}
