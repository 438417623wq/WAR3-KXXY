package com.etheller.warsmash.datasources;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
/** Independent probe; never changes the engine backend or silently falls back. */
public final class StormProbe {
 private StormProbe() {}
 public static String inspect(String path)throws Exception {
  StringBuilder report=new StringBuilder("StormLib "+StormNative.version()+"\narchive="+path+"\n");
  long archive=StormNative.openArchive(path);
  try {
   for(String name:new String[]{"(listfile)","Scripts\\common.j","Scripts\\Blizzard.j"}){
    long file=StormNative.openFile(archive,name);if(file==0){report.append(name).append(" MISSING\n");continue;}
    try {
     long expected=StormNative.fileSize(file),total=0;MessageDigest hash=MessageDigest.getInstance("SHA-256");byte[] buffer=new byte[16384];int lines=0;int count;
     while((count=StormNative.read(file,buffer,0,buffer.length))!=-1){hash.update(buffer,0,count);total+=count;for(int i=0;i<count;i++)if(buffer[i]=='\n')lines++;}
     if(total!=expected)throw new IOException("Size mismatch: "+name+" expected="+expected+" got="+total);
     report.append(name).append(" bytes=").append(total).append(" lines=").append(lines).append(" sha256=");for(byte b:hash.digest())report.append(String.format(java.util.Locale.ROOT,"%02x",b&255));report.append('\n');
    }finally{StormNative.closeFile(file);}
   }
  }finally{StormNative.closeArchive(archive);}
  return report.toString();
 }
}
