import com.etheller.warsmash.util.MapCompatReport;
import com.badlogic.gdx.utils.*;
public final class MapStageOwnerTest {
 static JsonValue stages(){return new JsonReader().parse(MapCompatReport.snapshotJson()).get("stages");}
 public static void main(String[] args){
  Object active=new Object(),preview=new Object(),sameNameDifferentDirectory=new Object();
  MapCompatReport.begin("Maps/Example.w3x");MapCompatReport.bind(active,"E:/Game/Maps/Example.w3x");MapCompatReport.bind(preview,"Maps/Another.w3x");MapCompatReport.bind(sameNameDifferentDirectory,"Maps/Other/Example.w3x");
  MapCompatReport.stage(preview,"PREVIEW");MapCompatReport.stage(sameNameDifferentDirectory,"WRONG_FOLDER");MapCompatReport.stage(active,"W3I_PARSED");
  if(stages().has("PREVIEW")||stages().has("WRONG_FOLDER")||!stages().has("W3I_PARSED"))throw new AssertionError("Wrong map stage attribution");
  MapCompatReport.begin("Maps/Example.w3x");MapCompatReport.stage(active,"OLD_RUN");if(stages().has("OLD_RUN"))throw new AssertionError("Stale map instance accepted");
  Object current=new Object();MapCompatReport.bind(current,"maps\\EXAMPLE.w3x");MapCompatReport.stage(current,"CURRENT");if(!stages().has("CURRENT"))throw new AssertionError("Case/separator match");
  System.out.println("PASS: unrelated preview and stale run excluded; full path and generation binding preserved");
 }
}
