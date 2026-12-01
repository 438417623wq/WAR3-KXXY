import java.io.*;
import java.util.Arrays;
import com.google.common.io.LittleEndianDataInputStream;
import com.etheller.warsmash.util.ParseUtils;
public final class MapStringReadTest {
 static LittleEndianDataInputStream fragmented(byte[] bytes){return new LittleEndianDataInputStream(new ByteArrayInputStream(bytes){public synchronized int read(byte[] b,int off,int len){return super.read(b,off,Math.min(len,1));}});}
 public static void main(String[]args)throws Exception{
  byte[] recycled=new byte[]{99,99,99,99};try(LittleEndianDataInputStream in=fragmented(new byte[]{65,66,0,0,7})){if(!"AB".equals(ParseUtils.readString(in,recycled))||in.read()!=7)throw new AssertionError("Short read left stale bytes or wrong stream position");}
  try(LittleEndianDataInputStream in=fragmented(new byte[]{65,66})){try{ParseUtils.readString(in,new byte[4]);throw new AssertionError("Truncated field accepted");}catch(EOFException expected){}}
  byte[] unicode="地图".getBytes("UTF-8");byte[] terminated=Arrays.copyOf(unicode,unicode.length+1);try(LittleEndianDataInputStream in=fragmented(terminated)){if(!"地图".equals(ParseUtils.readUntilNull(in)))throw new AssertionError("UTF8 regression");}
  try(LittleEndianDataInputStream in=fragmented(new byte[]{65})){try{ParseUtils.readUntilNull(in);throw new AssertionError("Unterminated string accepted");}catch(EOFException expected){}}
  try(LittleEndianDataInputStream in=fragmented(new byte[]{0,9})){if(!ParseUtils.readUntilNull(in).isEmpty()||in.read()!=9)throw new AssertionError("Empty string boundary");}
  System.out.println("PASS: fragmented fixed reads complete, truncated fields/strings reject, UTF8 and empty terminators preserved");
 }
}
