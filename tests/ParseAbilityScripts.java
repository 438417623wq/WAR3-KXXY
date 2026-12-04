import java.io.FileReader;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

import com.etheller.interpreter.ast.util.JassProgram;

import net.warsmash.parsers.jass.SmashJassParser;

/** Parses the vJass ability scripts and reports the first syntax failure per file. */
public class ParseAbilityScripts {
	public static void main(final String[] args) throws Exception {
		final List<String> files = new ArrayList<>();
		files.add("resources/Scripts/abilitiesCommon.j");
		files.add("resources/Scripts/abilitiesCommon2.j");
		files.add("resources/Scripts/abilitiesCommon3.j");
		files.add("resources/Scripts/abilitiesUtils.j");
		files.add("resources/Scripts/abilitiesDefaults.j");
		files.add("resources/Scripts/Abilities/Human/Archmage/Blizzard.j");
		files.add("resources/Scripts/Abilities/Human/Archmage/Brilliance.j");
		files.add("resources/Scripts/Abilities/Human/Archmage/MassTeleport.j");
		files.add("resources/Scripts/Abilities/Human/Archmage/SummonWaterElemental.j");
		files.add("resources/Scripts/Abilities/Human/MountainKing/Avatar.j");
		files.add("resources/Scripts/Abilities/Human/MountainKing/StormBolt.j");
		files.add("resources/Scripts/Abilities/Human/MountainKing/ThunderClap.j");
		files.add("resources/Scripts/Abilities/Human/Paladin/Devotion.j");
		files.add("resources/Scripts/Abilities/Human/Paladin/DivineShield.j");
		files.add("resources/Scripts/Abilities/Human/Paladin/HolyLight.j");
		files.add("resources/Scripts/Abilities/Human/Paladin/Resurrect.j");
		files.add("resources/Scripts/Abilities/Orc/TaurenChieftain/AbilityWarStomp.j");
		final JassProgram program = new JassProgram();
		for (final String type : new String[] { "handle", "agent", "event", "player", "widget", "unit", "destructable",
				"item", "ability", "buff", "force", "group", "trigger", "triggercondition", "triggeraction", "timer",
				"location", "region", "rect", "boolexpr", "sound", "conditionfunc", "filterfunc", "unitpool",
				"itempool", "race", "alliancetype", "racepreference", "gamestate", "igamestate", "fgamestate",
				"playerstate", "playerscore", "playergameresult", "unitstate", "aidifficulty", "eventid", "gameevent",
				"playerevent", "playerunitevent", "unitevent", "limitop", "widgetevent", "dialogevent", "unittype",
				"gamespeed", "gamedifficulty", "gametype", "mapflag", "mapvisibility", "mapsetting", "mapdensity",
				"mapcontrol", "playerslotstate", "volumegroup", "camerafield", "camerasetup", "playercolor",
				"placement", "startlocprio", "raritycontrol", "blendmode", "texmapflags", "effect", "effecttype",
				"weathereffect", "terraindeformation", "fogstate", "fogmodifier", "dialog", "button", "quest",
				"questitem", "defeatcondition", "timerdialog", "leaderboard", "multiboard", "multiboarditem",
				"trackable", "gamecache", "version", "itemtype", "texttag", "attacktype", "damagetype", "weapontype",
				"soundtype", "lightning", "pathingtype", "ubersplat", "image", "hashtable", "animtype",
				"subanimtype", "framehandle", "originframetype", "framepointtype", "textaligntype", "frameeventtype",
				"overlay", "abilitybehavior", "orderbutton", "abilitytarget", "abilitytargetvisitor", "projectile",
				"localstore", "abilitytypeleveldata", "gameobject", "targettype", "destructablebuff", "texttagconfigtype",
				"worldeditordatatype", "nonstackingstatbuff", "nonstackingstatbufftype", "abilitybuilderconfiguration",
				"autocasttype", "abconftype", "datafieldletter", "abtimeofdayevent", "abilitydisabletype",
				"resourcetype", "abil", "abc", "structtype" }) {
			try {
				program.getGlobalScope().registerHandleType(type);
			}
			catch (final RuntimeException ignored) {
				// already registered
			}
		}
		int failures = 0;
		for (final String path : files) {
			try (Reader reader = new FileReader(path)) {
				final SmashJassParser parser = new SmashJassParser(reader);
				parser.scanAndParse(path, program);
				System.out.println("OK   " + path);
			}
			catch (final Throwable t) {
				failures++;
				System.out.println("FAIL " + path + " -> " + t);
			}
		}
		System.out.println("failures=" + failures + "/" + files.size());
		try {
			program.initialize(false);
			System.out.println("DEFINE_OK");
		}
		catch (final Throwable t) {
			System.out.println("DEFINE_FAIL " + t);
			t.printStackTrace();
		}
	}
}
