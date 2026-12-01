package com.etheller.warsmash.datasources;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** Read-only streaming StormLib archive. Individual file handles own their cursor. */
public final class StormDataSource implements DataSource {
 private long archive;
 private final String path;
 private Collection<String> list;
 public StormDataSource(String path)throws IOException {this.path=path;archive=StormNative.openArchive(path);}
 private static String normalize(String path){return path.replace('/','\\');}
 @Override public synchronized InputStream getResourceAsStream(String name)throws IOException {
  if(archive==0)throw new IOException("Archive is closed: "+path);
  final long file=StormNative.openFile(archive,normalize(name));if(file==0)return null;
  return new InputStream(){long handle=file;final byte[] one=new byte[1];
   public int read()throws IOException{int n=read(one,0,1);return n==-1?-1:one[0]&255;}
   public int read(byte[] data,int off,int len)throws IOException{if(handle==0)throw new IOException("MPQ stream closed");if(off<0||len<0||off>data.length-len)throw new IndexOutOfBoundsException();return StormNative.read(handle,data,off,len);}
   public void close(){if(handle!=0){StormNative.closeFile(handle);handle=0;}}
  };
 }
 @Override public synchronized boolean has(String name){
  try{if(archive==0)return false;long file=StormNative.openFile(archive,normalize(name));if(file==0)return false;StormNative.closeFile(file);return true;}catch(IOException e){throw new java.io.UncheckedIOException(e);}
 }
 @Override public ByteBuffer read(String name)throws IOException {
  try(InputStream input=getResourceAsStream(name)){if(input==null)return null;ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[16384];int count;while((count=input.read(b))!=-1){if(out.size()>134217728-count)throw new IOException("MPQ entry exceeds memory read limit: "+name);out.write(b,0,count);}ByteBuffer result=ByteBuffer.wrap(out.toByteArray());result.position(result.limit());return result;}
 }
 @Override public File getFile(String name)throws IOException {
  try(InputStream in=getResourceAsStream(name)){
   if(in==null)return null;
   String key;
   try{byte[] digest=MessageDigest.getInstance("SHA-256").digest((new File(path).getAbsolutePath()+"\n"+new File(path).lastModified()+"\n"+normalize(name).toLowerCase(Locale.ROOT)).getBytes(StandardCharsets.UTF_8));StringBuilder b=new StringBuilder();for(byte v:digest)b.append(String.format(Locale.ROOT,"%02x",v&255));key=b.toString();}catch(java.security.NoSuchAlgorithmException e){throw new IOException(e);}
   String leaf=normalize(name);leaf=leaf.substring(leaf.lastIndexOf('\\')+1).replaceAll("[^A-Za-z0-9._-]","_");if(leaf.isEmpty())leaf="entry.bin";
   Path folder=Paths.get(System.getProperty("java.io.tmpdir"),"warsmash-storm",key);Files.createDirectories(folder);Path target=folder.resolve(leaf);
   if(!Files.isRegularFile(target)){Path temp=Files.createTempFile(folder,"extract-",".tmp");try{Files.copy(in,temp,StandardCopyOption.REPLACE_EXISTING);Files.move(temp,target,StandardCopyOption.REPLACE_EXISTING);}finally{Files.deleteIfExists(temp);}}
   return target.toFile();
  }
 }
 @Override public File getDirectory(String path){return null;}
 @Override public synchronized Collection<String> getListfile(){
  if(list!=null)return list;Set<String> names=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
  try(InputStream in=getResourceAsStream("(listfile)")){
   if(in!=null)try(BufferedReader reader=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null){line=line.trim();if(!line.isEmpty())names.add(normalize(line));}}
  }catch(IOException e){throw new UncheckedIOException("Cannot enumerate "+path,e);}
  list=Collections.unmodifiableSet(names);return list;
 }
 @Override public synchronized void close(){if(archive!=0){StormNative.closeArchive(archive);archive=0;list=null;}}
}
