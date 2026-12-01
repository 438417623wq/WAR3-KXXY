package com.etheller.warsmash.portable;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import java.io.*;
/** Real files provide FreeType an accurate length and avoid growing temporary heap byte arrays. */
public final class MobileFiles {
 public static FileHandle font(FileHandle source){
  String name=Integer.toHexString(source.path().hashCode())+"-"+source.name();
  FileHandle file=Gdx.files.local("font-cache/"+name);
  if(!file.exists()){file.parent().mkdirs();try(InputStream in=source.read();OutputStream out=file.write(false)) {byte[] chunk=new byte[16384];int n;while((n=in.read(chunk))!=-1)out.write(chunk,0,n);}catch(IOException e){file.delete();throw new com.badlogic.gdx.utils.GdxRuntimeException("Font extraction failed",e);}}
  return Gdx.files.absolute(file.file().getAbsolutePath());
 }
}
