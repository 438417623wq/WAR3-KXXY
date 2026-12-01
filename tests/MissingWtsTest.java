import com.etheller.warsmash.units.custom.*;
import com.etheller.warsmash.util.War3ID;
public final class MissingWtsTest {
 public static void main(String[] args){
  ObjectMap map=new ObjectMap();War3ID unit=War3ID.fromString("hfoo"),field=War3ID.fromString("unam");ObjectDataChangeEntry e=new ObjectDataChangeEntry(unit,unit);map.put(unit,e);
  Change missing=new Change();missing.setStrval("TRIGSTR_999");e.getChanges().add(field,missing);
  Change present=new Change();present.setStrval("TRIGSTR_001");e.getChanges().add(field,present);
  Change numeric=new Change();e.getChanges().add(War3ID.fromString("uhpm"),numeric);
  War3ObjectDataChangeset.inlineWTSTable(map,index->index==1?"Footman":null);
  if(!"TRIGSTR_999".equals(missing.getStrval())||!"Footman".equals(present.getStrval()))throw new AssertionError("WTS reference handling");
  System.out.println("PASS: absent WTS preserves explicit reference; present entry resolves; non-string null ignored");
 }
}
