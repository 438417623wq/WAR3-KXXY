import java.nio.*;
import java.nio.file.*;
import java.io.*;
import com.etheller.warsmash.datasources.*;

public final class FolderResourceTest {
 public static void main(String[] args)throws Exception {
  Path base=Paths.get(args[0]).toAbsolutePath();Path data=base.resolve("root-"+System.nanoTime());Files.createDirectories(data.resolve("UI/FrameDef"));
  Files.write(data.resolve("UI/FrameDef/Example.FDF"),new byte[]{1,2,3});Files.write(base.resolve("outside.txt"),new byte[]{9});
  try(DataSource source=new FolderDataSource(data)){
   check(source.has("ui\\framedef\\example.fdf"),"Mixed separators/case");
   check(source.getFile("UI/FRAMEDEF/EXAMPLE.fdf").getName().equals("Example.FDF"),"Preserve host path");
   try(InputStream input=source.getResourceAsStream("uI/FrameDEF/Example.fdf")){check(input.read()==1,"Stream bytes");}
   ByteBuffer bytes=source.read("ui/framedef/example.fdf");check(bytes.get(2)==3,"Read bytes");
   check(source.getDirectory("ui/FRAMEDEF")!=null,"Case insensitive directory");
   check(!source.has("../outside.txt")&&source.getFile(base.resolve("outside.txt").toString())==null,"Traversal and absolute path");
   check(!source.has("C:/outside.txt")&&!source.has("missing.fdf")&&!source.has(""),"Drive/missing/directory not file");
   check(source.has("UI/../UI/FrameDef/Example.FDF"),"Internal relative normalization");
   Files.write(data.resolve("new.map"),new byte[]{4});check(source.has("new.map"),"Exact file created after scan");
   check(source.getListfile().size()==1,"Stable inventory snapshot");
  }
  System.out.println("PASS: case/separator stream+file+directory+buffer, path confinement, dynamic exact lookup");
 }
 static void check(boolean condition,String label){if(!condition)throw new AssertionError(label);}
}
