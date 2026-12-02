import java.util.Random;
import com.etheller.warsmash.util.StatefulRandom;
import com.etheller.warsmash.viewer5.handlers.w3x.CineFilter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quests.*;

public final class R3StateTest {
    private static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args) {
        for(long seed:new long[]{0,1,-1,1337,Long.MAX_VALUE}) {
            Random original=new Random(seed);StatefulRandom stateful=new StatefulRandom(seed);
            for(int i=0;i<10000;i++)require(original.nextInt()==stateful.nextInt(),"Random sequence mismatch");
            long state=stateful.getState();int first=stateful.nextInt();stateful.restoreState(state);require(first==stateful.nextInt(),"RNG resume mismatch");
        }
        int[] revision={0};CQuest quest=new CQuest(101,()->revision[0]++);
        quest.setTitle("测试任务");quest.setDiscovered(true);CQuestItem item=quest.createItem(102);item.setDescription("生存");item.setCompleted(true);
        require(quest.isEnabled()&&quest.isDiscovered()&&item.isCompleted(),"quest values");
        int before=revision[0];quest.destroy();item.setCompleted(false);quest.setTitle("stale mutation");
        require(quest.isDestroyed()&&quest.getItems().isEmpty()&&item.isCompleted()&&revision[0]==before+1,"destroyed handle semantics");
        CineFilter filter=new CineFilter();filter.setStartColor(0,0,0,255);filter.setEndColor(0,0,0,0);filter.setDuration(2);filter.display(true,100);
        require(filter.colorAt(100)[3]==1f,"fade start");require(Math.abs(filter.colorAt(120)[3]-0.5f)<0.001,"fade midpoint");
        require(filter.colorAt(1000)[3]==0f&&filter.isDisplaying(),"hold end color");filter.display(false,1001);require(!filter.isDisplaying(),"hide immediately");
        System.out.println("R3_STATE_TEST PASS RNG 50000 comparisons, quest invalidation, cine interpolation");
    }
}
