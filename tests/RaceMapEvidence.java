import java.nio.file.*;
import java.io.*;
import java.util.*;
import com.etheller.warsmash.datasources.*;
import com.etheller.warsmash.parsers.w3x.*;
import com.etheller.warsmash.parsers.w3x.w3i.*;
public final class RaceMapEvidence {
 public static void main(String[] args)throws Exception{
  System.setProperty("warsmash.mpq.backend","storm");Path root=Paths.get(args[0]),out=Paths.get(args[1]);Files.createDirectories(out);
  try(DataSource patch=new StormDataSource(root.resolve("war3patch.mpq").toString());InputStream common=patch.getResourceAsStream("Scripts\\common.j")){
   Files.copy(common,out.resolve("patch-common.j"),StandardCopyOption.REPLACE_EXISTING);
  }
  try(DataSource base=new CompoundDataSource(Collections.emptyList())){
   for(String name:new String[]{"(4)HearthglenHills.w3x","(4)PhantomGrove.w3x","Scenario/(4)Monolith.w3x"})try(War3Map map=new War3Map(base,root.resolve("Maps/FrozenThrone/"+name).toFile())){
    War3MapW3i info=map.readMapInformation();StringBuilder metadata=new StringBuilder();
    for(Player player:info.getPlayers())metadata.append("id=").append(player.getId()).append(" race=").append(player.getRace()).append(" name=").append(player.getName()).append('\n');
    String outputName=name.replace('/','_');
    Files.writeString(out.resolve(outputName+"-players.txt"),metadata);
    String script=map.has("war3map.j")?"war3map.j":"Scripts\\war3map.j";
    try(InputStream input=map.getResourceAsStream(script)){Files.copy(input,out.resolve(outputName+".j"),StandardCopyOption.REPLACE_EXISTING);}
   }
  }
 }
}
