package com.etheller.warsmash.desktop;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import com.etheller.warsmash.datasources.*;
import com.etheller.warsmash.util.MapMetadataProbe;
import com.google.gson.Gson;

public final class MapMetadataBatch {
 public static void main(String[] args)throws Exception {
  Path root=Paths.get(args[0]).toAbsolutePath(),out=Paths.get(args[1]);Files.createDirectories(out);
  List<Path> files=new ArrayList<>();try(java.util.stream.Stream<Path> stream=Files.walk(root)){stream.filter(Files::isRegularFile).filter(p->{String n=p.toString().toLowerCase(Locale.ROOT);return n.endsWith(".w3x")||n.endsWith(".w3m");}).forEach(files::add);}files.sort(Comparator.comparing(p->p.toString().toLowerCase(Locale.ROOT)));
  Gson gson=new Gson();int passed=0,failed=0;Map<String,Integer> failures=new TreeMap<>();
  try(BufferedWriter writer=Files.newBufferedWriter(out.resolve("desktop-metadata.jsonl"));DataSource base=new CompoundDataSource(Collections.emptyList())) {
   for(Path file:files){String name="Maps/"+root.relativize(file).toString().replace('\\','/');
    MapMetadataProbe.Result result=MapMetadataProbe.inspect(base,file.toFile(),name);
    writer.write(gson.toJson(result));writer.newLine();writer.flush();
    if(result.metadataComplete)passed++;else {failed++;failures.merge(result.failedStage,1,Integer::sum);}
    if((passed+failed)%25==0){System.out.println("Metadata progress "+(passed+failed)+"/"+files.size()+" passed="+passed+" failed="+failed);System.gc();}
   }
  }
  Map<String,Object> summary=new LinkedHashMap<>();summary.put("maps",files.size());summary.put("metadata_complete",passed);summary.put("metadata_failed",failed);summary.put("backend",System.getProperty("warsmash.mpq.backend","java"));summary.put("failure_stages",failures);summary.put("runtime_300_ticks_tested",0);summary.put("note","Metadata parsing only; missing optional WPM/DOO can fail this strict probe. Does not establish gameplay compatibility or desktop/native backend parity.");
  Files.writeString(out.resolve("desktop-metadata-summary.json"),gson.toJson(summary));System.out.println(gson.toJson(summary));
 }
}
