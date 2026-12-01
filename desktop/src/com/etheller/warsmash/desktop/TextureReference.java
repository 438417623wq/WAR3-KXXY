package com.etheller.warsmash.desktop;

import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import com.etheller.warsmash.datasources.*;
import com.etheller.warsmash.util.ImageUtils;

/** Produces real MPQ fixtures and the desktop plugin reference; assets stay local. */
public final class TextureReference {
 public static void main(String[] args)throws Exception {
  Path game=Paths.get(args[0]),out=Paths.get(args[1]);Files.createDirectories(out);
  List<DataSource> sources=new ArrayList<>();
  try {
   for(String archive:new String[]{"war3.mpq","War3x.mpq","War3xLocal.mpq"})sources.add(new MpqDataSourceDescriptor(game.resolve(archive).toString()).createDataSource());
   Set<String> paths=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);for(DataSource ds:sources){Collection<String> names=ds.getListfile();if(names!=null)paths.addAll(names);}
   String[] groups={"TerrainArt\\","ReplaceableTextures\\LordaeronTree\\","Textures\\","UI\\Glues\\","UI\\Widgets\\","ReplaceableTextures\\TeamColor\\","Units\\"};
   List<String> selected=new ArrayList<>();
   for(String prefix:groups){int count=0;for(String name:paths)if(name.regionMatches(true,0,prefix,0,prefix.length())&&name.toLowerCase(Locale.ROOT).endsWith(".blp")){selected.add(name);if(++count==8)break;}}
   // Include the exact textures already dumped by Android for a before/after comparison.
   Path mobile=Paths.get(args[2]);if(Files.isDirectory(mobile))try(java.util.stream.Stream<Path> files=Files.list(mobile)){files.filter(p->p.toString().endsWith(".txt")).sorted().forEach(p->{try{selected.add(Files.readString(p).trim());}catch(IOException e){throw new UncheckedIOException(e);}});}
   List<String> unique=new ArrayList<>(new LinkedHashSet<>(selected));
   List<String> manifest=new ArrayList<>();manifest.add("id\tpath\tencoding\talphaBits\twidth\theight\talphaMin\talphaMax\tstatus");
   int id=0,ok=0;
   for(String name:unique){String stem=String.format(Locale.ROOT,"%03d",id++);try {
    byte[] bytes=null;for(int i=sources.size()-1;i>=0;i--){try(InputStream in=sources.get(i).getResourceAsStream(name)){if(in!=null){bytes=in.readAllBytes();break;}}}
    if(bytes==null)throw new IOException("Fixture missing");Files.write(out.resolve(stem+".blp"),bytes);
    BufferedImage original=ImageIO.read(new ByteArrayInputStream(bytes));if(original==null)throw new IOException("Plugin did not decode");
    // Compare raw plugin colour components, before any linear/sRGB round trip.
    // getRGB on its linear ColorModel would itself introduce an extra rounding step.
    BufferedImage corrected=new BufferedImage(original.getWidth(),original.getHeight(),BufferedImage.TYPE_INT_ARGB);
    int w=corrected.getWidth(),h=corrected.getHeight(),min=255,max=0;byte[] rgba=new byte[w*h*4];
    int[] components=null;
    for(int y=0;y<h;y++)for(int x=0;x<w;x++){
     components=original.getColorModel().getComponents(original.getRaster().getDataElements(x,y,null),components,0);
     int a=original.getColorModel().hasAlpha()?components[3]:255;
     int value=(a<<24)|(components[0]<<16)|(components[1]<<8)|components[2];corrected.setRGB(x,y,value);
     int p=(y*w+x)*4;rgba[p]=(byte)components[0];rgba[p+1]=(byte)components[1];rgba[p+2]=(byte)components[2];rgba[p+3]=(byte)a;min=Math.min(min,a);max=Math.max(max,a);
    }    Files.write(out.resolve(stem+".rgba"),rgba);ImageIO.write(corrected,"png",out.resolve(stem+"-reference.png").toFile());
    ByteBuffer header=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
    manifest.add(stem+"\t"+name+"\t"+header.getInt(4)+"\t"+header.getInt(8)+"\t"+w+"\t"+h+"\t"+min+"\t"+max+"\tOK");ok++;
   }catch(Exception e){manifest.add(stem+"\t"+name+"\t\t\t\t\t\t\tFAIL "+e);}}
   Files.write(out.resolve("manifest.tsv"),manifest);System.out.println("Desktop texture references: "+ok+"/"+selected.size());if(ok<50)throw new IllegalStateException("Need at least 50 real references");
  }finally{for(DataSource ds:sources)ds.close();}
 }
}
