import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.*;
public final class RacePreferenceTest {
 public static void main(String[] args){
  CRaceManager manager=new CRaceManager();manager.addRace("Human",1,1);manager.addRace("Orc",2,2);manager.addRace("Undead",3,3);manager.addRace("NightElf",4,4);manager.build();
  check(manager.getRandomRacePreference().getBitMaskValue()==32,"RANDOM uses actual common.j32");
  check(manager.getRacePreference(32)==manager.getRandomRacePreference(),"ConvertRacePref returns canonical random handle");
  check(manager.getRacePreferenceById(6)==manager.getRandomRacePreference(),"ID lookup padded reserved slots");
  for(int bits:new int[]{1,2,4,8})check(manager.getRacePreference(bits)!=null,"Playable preference preserved");
  check(manager.getRacePreference(16)==null,"Reserved DEMON not aliased to random");
  manager.addRace("Custom",8,8);manager.build();check(manager.getRandomRacePreference().getBitMaskValue()==256,"Extended race sets retain next free random bit");
  System.out.println("PASS: classic random32 reserved demon16 canonical identity, playable bits, extended race set");
 }
 static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
