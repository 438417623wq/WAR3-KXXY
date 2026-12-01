package com.etheller.warsmash.desktop;
import java.nio.file.*;
import java.io.*;
import java.security.*;
import java.util.*;
import com.etheller.warsmash.datasources.*;

public final class StormArchiveVerification {
 public static void main(String[] args)throws Exception {
  Path game=Paths.get(args[0]),out=Paths.get(args[1]);Files.createDirectories(out);
  String probe=StormProbe.inspect(game.resolve("war3patch.mpq").toString());Files.writeString(out.resolve("probe.txt"),probe);System.out.println(probe);
  List<String> rows=new ArrayList<>();rows.add("path\tstatus\tbytes\tsha256\terror");int passed=0,failed=0;
  try(DataSource ds=new StormDataSource(game.resolve("war3patch.mpq").toString())) {
   for(String name:ds.getListfile()){
    long size=0;MessageDigest digest=MessageDigest.getInstance("SHA-256");
    try(InputStream in=ds.getResourceAsStream(name)){
     if(in==null)throw new IOException("Listfile entry not found");byte[] buffer=new byte[16384];int n;while((n=in.read(buffer))!=-1){size+=n;digest.update(buffer,0,n);}
     rows.add(name+"\tREAD_OK\t"+size+"\t"+hex(digest.digest())+"\t");passed++;
    }catch(Exception e){rows.add(name+"\tREAD_FAILED\t"+size+"\t\t"+e);failed++;}
   }
   List<String> recovered=new ArrayList<>();recovered.add("path\tstatus\tbytes\tsha256\terror");Set<String> known=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
   for(String archive:new String[]{"war3.mpq","War3x.mpq","War3xLocal.mpq"})try(DataSource base=new StormDataSource(game.resolve(archive).toString())){known.addAll(base.getListfile());}
   int resolved=0,readErrors=0;
   for(String name:known){if(!ds.has(name))continue;long size=0;MessageDigest digest=MessageDigest.getInstance("SHA-256");try(InputStream in=ds.getResourceAsStream(name)){byte[] buffer=new byte[16384];int n;while((n=in.read(buffer))!=-1){size+=n;digest.update(buffer,0,n);}recovered.add(name+"\tREAD_OK\t"+size+"\t"+hex(digest.digest())+"\t");resolved++;}catch(Exception e){recovered.add(name+"\tREAD_FAILED\t"+size+"\t\t"+e);readErrors++;}}
   Files.write(out.resolve("patch-known-resource-reads.tsv"),recovered);
   Files.writeString(out.resolve("known-resource-summary.txt"),"known_candidates="+known.size()+"\nresolved_read_ok="+resolved+"\nread_errors="+readErrors+"\n");
   byte[] first=read(ds,"Scripts\\common.j"),other=read(ds,"scripts/common.J");if(!Arrays.equals(first,other))throw new AssertionError("Case/separator resolution mismatch");
  }
  Files.write(out.resolve("patch-entry-reads.tsv"),rows);Files.writeString(out.resolve("summary.txt"),"read_ok="+passed+"\nread_failed="+failed+"\ncase_separator_equal=true\n");
  System.out.println("Listed patch entries: "+passed+" read, "+failed+" failed. Case/separator equivalence passed.");
 }
 private static byte[] read(DataSource ds,String name)throws IOException{try(InputStream in=ds.getResourceAsStream(name)){if(in==null)throw new IOException(name);return in.readAllBytes();}}
 private static String hex(byte[] bytes){StringBuilder b=new StringBuilder();for(byte v:bytes)b.append(String.format(Locale.ROOT,"%02x",v&255));return b.toString();}
}
