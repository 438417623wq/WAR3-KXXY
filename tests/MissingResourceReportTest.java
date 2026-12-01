import com.etheller.warsmash.util.MissingResourceReport;
import com.badlogic.gdx.utils.*;
public final class MissingResourceReportTest {
 public static void main(String[] args){
  MissingResourceReport.reset();MissingResourceReport.record("Textures/TEST.blp","typed");MissingResourceReport.record("textures\\test.BLP","typed");MissingResourceReport.record("Textures/TEST.blp","generic");
  JsonValue root=new JsonReader().parse(MissingResourceReport.snapshotJson());if(root.getInt("unique")!=2||root.get("entries").get(0).getLong("count")!=2)throw new AssertionError("Case/separator dedup or kind separation");
  for(int i=0;i<3000;i++)MissingResourceReport.record("missing"+i,"typed");root=new JsonReader().parse(MissingResourceReport.snapshotJson());if(root.getInt("unique")!=2048||root.getLong("overflow_events")!=954)throw new AssertionError("Unbounded diagnostics");
  MissingResourceReport.reset();if(new JsonReader().parse(MissingResourceReport.snapshotJson()).getInt("unique")!=0)throw new AssertionError("Cross-map reset");
  System.out.println("PASS: case/separator dedup, preserved kind/count, bounded memory and explicit per-map reset");
 }
}
