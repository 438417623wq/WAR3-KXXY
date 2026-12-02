import java.nio.file.*;
import java.io.IOException;
import java.util.Arrays;
import com.etheller.warsmash.save.*;

/** Container failure tests; this does not claim world-state restore acceptance. */
public final class SaveContainerTest {
    interface Failing {void run() throws Exception;}
    private static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static void rejects(Failing action,String context)throws Exception {
        try{action.run();throw new AssertionError("Expected rejection: "+context);}
        catch(IOException|IllegalArgumentException expected){System.out.println("REJECTED "+context+" "+expected.getMessage());}
    }
    public static void main(String[] args)throws Exception {
        Path directory=Paths.get(args[0]);
        if(Files.exists(directory))throw new IllegalArgumentException("Evidence directory already exists");
        Files.createDirectories(directory);
        SaveGameManager manager=new SaveGameManager(directory);
        SaveSnapshot snapshot=new SaveSnapshot();snapshot.header.mapPath="Maps/test.w3x";snapshot.header.mapSha256="a".repeat(64);
        snapshot.header.playerName="测试玩家";snapshot.randomState=1234;
        SaveSnapshot.UnitState unit=new SaveSnapshot.UnitState();unit.typeId=123;unit.x=25.5f;unit.inventory=new int[]{42,0,43};snapshot.units.add(unit);
        SaveSnapshot.QuestState quest=new SaveSnapshot.QuestState();quest.title="追踪伊利丹";quest.description="条件一\n条件二";quest.enabled=true;snapshot.quests.add(quest);
        long bytes=manager.save("中文存档",snapshot);
        SaveSnapshot restored=manager.load("中文存档");
        require(restored.units.size()==1&&restored.units.get(0).x==25.5f,"unit DTO round trip");
        require(Arrays.equals(restored.units.get(0).inventory,unit.inventory),"inventory DTO round trip");
        require(restored.quests.get(0).title.equals(quest.title),"UTF8 quest round trip");
        require(restored.randomState==1234,"RNG DTO round trip");
        require(manager.readHeader("中文存档").units==1,"header count");
        require(manager.list().size()==1,"catalog");
        byte[] valid=Files.readAllBytes(directory.resolve("中文存档.wsm"));
        byte[] corrupt=valid.clone();corrupt[corrupt.length-5]^=1;Files.write(directory.resolve("corrupt.wsm"),corrupt);
        require(manager.readHeader("corrupt").quests==1,"catalog does not inflate damaged body");
        rejects(()->manager.load("corrupt"),"corrupt compressed payload");
        byte[] version=valid.clone();version[5]=99;Files.write(directory.resolve("future.wsm"),version);
        rejects(()->manager.readHeader("future"),"future format");
        Files.write(directory.resolve("truncated.wsm"),Arrays.copyOf(valid,8));rejects(()->manager.load("truncated"),"truncated prefix");
        byte[] oversized=valid.clone();oversized[6]=0x7f;Files.write(directory.resolve("oversized.wsm"),oversized);rejects(()->manager.load("oversized"),"oversized declared payload");
        byte[] undersized=valid.clone();undersized[6]=0;undersized[7]=0;undersized[8]=0;undersized[9]=1;Files.write(directory.resolve("undersized.wsm"),undersized);rejects(()->manager.load("undersized"),"decompression size bound");
        rejects(()->manager.save("../escape",snapshot),"path traversal");rejects(()->manager.save("NUL",snapshot),"reserved filename");
        Files.write(directory.resolve("中文存档.wsm.tmp"),new byte[]{1,2,3});
        require(manager.load("中文存档").units.size()==1,"interrupted temporary write preserves old save");
        snapshot.units.add(new SaveSnapshot.UnitState());manager.save("中文存档",snapshot);
        require(manager.load("中文存档").units.size()==2,"atomic overwrite");
        require(manager.list().stream().anyMatch(e->e.name.equals("future")&&e.error!=null),"catalog retains friendly corruption entry");
        System.out.println("SAVE_CONTAINER_TEST PASS bytes="+bytes+"; world restore remains separate acceptance");
    }
}
