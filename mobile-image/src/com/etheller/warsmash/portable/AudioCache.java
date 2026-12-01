package com.etheller.warsmash.portable;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.Locale;

/** Content identity prevents different MPQ overlays sharing a path from reusing old sound bytes. */
public final class AudioCache {
 private AudioCache(){}
 public static File store(File directory,String extension,InputStream input)throws IOException {
  if(input==null)throw new IOException("Missing audio stream");
  String suffix=extension==null?"wav":extension.toLowerCase(Locale.ROOT);
  if(!suffix.matches("[a-z0-9]{1,8}"))suffix="wav";
  Path temp=null;
  try(InputStream in=input){
   Files.createDirectories(directory.toPath());temp=Files.createTempFile(directory.toPath(),"audio-",".partial");
   MessageDigest digest;
   try{digest=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new IOException(e);}
   try(OutputStream out=Files.newOutputStream(temp)){
    byte[] buffer=new byte[16384];int count;while((count=in.read(buffer))!=-1){out.write(buffer,0,count);digest.update(buffer,0,count);}
   }
   StringBuilder key=new StringBuilder();for(byte b:digest.digest())key.append(String.format(Locale.ROOT,"%02x",b&255));
   Path dest=directory.toPath().resolve(key+"."+suffix);
   if(!Files.isRegularFile(dest))Files.move(temp,dest,StandardCopyOption.REPLACE_EXISTING);
   return dest.toFile();
  }finally{if(temp!=null)Files.deleteIfExists(temp);}
 }
}
