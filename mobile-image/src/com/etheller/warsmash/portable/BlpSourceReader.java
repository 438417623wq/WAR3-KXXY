package com.etheller.warsmash.portable;
import java.io.*;
import java.util.Locale;
import com.etheller.warsmash.datasources.DataSource;
/** Resolve BLP0 siblings through the same MPQ/folder precedence as the parent image. */
public final class BlpSourceReader {
 private BlpSourceReader(){}
 public static BufferedImage read(DataSource source,String path,InputStream input)throws IOException {
  return ImageIO.read(input,level->{
   if(path==null||!path.toLowerCase(Locale.ROOT).endsWith(".blp"))throw new IOException("BLP0 source needs a .blp resource path");
   String sibling=path.substring(0,path.length()-4)+String.format(Locale.ROOT,".b%02d",level);
   try(InputStream mip=source.getResourceAsStream(sibling)){
    if(mip==null)throw new IOException("Missing BLP0 sibling: "+sibling);
    ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] chunk=new byte[16384];int n;
    while((n=mip.read(chunk))!=-1){if(out.size()>134217728-n)throw new IOException("BLP0 sibling too large");out.write(chunk,0,n);}return out.toByteArray();
   }
  });
 }
}
