import java.io.*;
import java.nio.file.*;
import java.lang.reflect.*;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.portable.*;

public final class Blp0SourceTest {
 public static void main(String[] args)throws Exception{
  Path dir=Paths.get(args[0]);int[] counts=new int[2];
  DataSource source=(DataSource)Proxy.newProxyInstance(DataSource.class.getClassLoader(),new Class[]{DataSource.class},(proxy,method,values)->{
   if(method.getName().equals("getResourceAsStream")){
    String name=(String)values[0];if(!name.equals("Textures\\000.b00"))throw new AssertionError("Wrong sibling path "+name);counts[0]++;
    return new FilterInputStream(Files.newInputStream(dir.resolve("000.b00"))){public void close()throws IOException{counts[1]++;super.close();}};
   }
   throw new AssertionError("Unexpected resource call "+method);
  });
  BufferedImage img;try(InputStream in=Files.newInputStream(dir.resolve("000.blp"))){img=BlpSourceReader.read(source,"Textures\\000.blp",in);}
  if(img.getWidth()!=512||counts[0]!=1||counts[1]!=1)throw new AssertionError("Resolver size/lifetime");
  System.out.println("PASS: BLP0 sibling resolved through DataSource with exact .b00 path and stream closed");
 }
}
