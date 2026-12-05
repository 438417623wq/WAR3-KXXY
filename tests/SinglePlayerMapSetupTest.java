import java.util.Objects;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapFlag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRacePreference;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup.SinglePlayerMapSetup;

/** Pure configuration regressions; no game data, renderer, networking or preferences. */
public final class SinglePlayerMapSetupTest {
    private static int checks;

    public static void main(String[] args) {
        for (int maxPlayers : new int[] {16, 28}) {
            scenarioDefaults(maxPlayers);
            fixedSettings(maxPlayers);
            authorSettings(maxPlayers);
            localPlayerSelection(maxPlayers);
        }
        equal(-1, SinglePlayerMapSetup.findLocalPlayer(null, 16), "failed selection has no local player");
        System.out.println("PASS SinglePlayerMapSetupTest: " + checks
                + " assertions (16/28 slots, scenario, fixed computers, author settings, local selection)");
    }

    private static void scenarioDefaults(int maxPlayers) {
        War3MapConfig config = new War3MapConfig(maxPlayers);
        slot(config, 0, CMapControl.USER, CPlayerSlotState.EMPTY);
        slot(config, 1, CMapControl.USER, CPlayerSlotState.PLAYING);
        slot(config, 2, CMapControl.USER, CPlayerSlotState.LEFT);
        slot(config, 3, CMapControl.COMPUTER, CPlayerSlotState.EMPTY);
        slot(config, 4, CMapControl.COMPUTER, CPlayerSlotState.EMPTY);
        slot(config, 5, CMapControl.NONE, CPlayerSlotState.EMPTY);
        slot(config, 6, CMapControl.NONE, CPlayerSlotState.PLAYING);
        config.getPlayer(1).setName("Second human");
        config.getPlayer(3).setName("Scenario computer");
        config.setPlayerCount(5);

        equal(0, SinglePlayerMapSetup.initialize(config, maxPlayers, false, "Local profile"), "first human index");
        state(config, 0, CPlayerSlotState.PLAYING, "first human occupied");
        state(config, 1, CPlayerSlotState.EMPTY, "extra active human emptied");
        state(config, 2, CPlayerSlotState.EMPTY, "extra departed human emptied");
        state(config, 3, CPlayerSlotState.PLAYING, "first non-fixed computer occupied");
        state(config, 4, CPlayerSlotState.EMPTY, "second non-fixed computer stays empty");
        state(config, 5, CPlayerSlotState.EMPTY, "unused slot stays unused");
        state(config, 6, CPlayerSlotState.PLAYING, "closed NONE slot stays closed");
        equal(CMapControl.USER, config.getPlayer(1).getController(), "empty human retains map controller");
        equal(CMapControl.NONE, config.getPlayer(6).getController(), "closed slot is not converted to AI");
        equal("Local profile", config.getPlayer(0).getName(), "local profile name applied");
        equal("Second human", config.getPlayer(1).getName(), "other human name retained");
        equal("Scenario computer", config.getPlayer(3).getName(), "computer name retained");
        equal(1, activeHumans(config, maxPlayers), "exactly one human in single player");
        equal(5, config.getPlayerCount(), "authored player count retained");
    }

    private static void fixedSettings(int maxPlayers) {
        War3MapConfig config = new War3MapConfig(maxPlayers);
        slot(config, 0, CMapControl.COMPUTER, CPlayerSlotState.EMPTY);
        slot(config, 2, CMapControl.USER, CPlayerSlotState.EMPTY);
        slot(config, 4, CMapControl.COMPUTER, CPlayerSlotState.EMPTY);
        slot(config, 7, CMapControl.USER, CPlayerSlotState.PLAYING);
        slot(config, maxPlayers - 5, CMapControl.COMPUTER, CPlayerSlotState.EMPTY);
        config.setPlayerCount(5);
        equal(2, SinglePlayerMapSetup.initialize(config, maxPlayers, true, "Fixed profile"), "sparse first human index");
        for (int index : new int[] {0, 4, maxPlayers - 5}) {
            state(config, index, CPlayerSlotState.PLAYING, "every fixed computer occupied at " + index);
        }
        state(config, 7, CPlayerSlotState.EMPTY, "fixed settings do not invent a second human");
        equal(1, activeHumans(config, maxPlayers), "fixed map has one local human");
        equal(2, SinglePlayerMapSetup.findLocalPlayer(config, maxPlayers), "fixed local slot is not player zero");
    }

    private static void authorSettings(int maxPlayers) {
        War3MapConfig config = new War3MapConfig(maxPlayers);
        slot(config, 0, CMapControl.COMPUTER, CPlayerSlotState.EMPTY);
        slot(config, 1, CMapControl.COMPUTER, CPlayerSlotState.PLAYING);
        slot(config, 2, CMapControl.COMPUTER, CPlayerSlotState.LEFT);
        int human = maxPlayers - 5;
        slot(config, human, CMapControl.USER, CPlayerSlotState.EMPTY);
        config.getPlayer(human).setName("Authored local name");
        config.setPlayerCount(1); // Count is not an upper bound on sparse slot IDs.
        config.setTeamCount(3);
        config.setMapFlag(CMapFlag.MAP_LOCK_ALLIANCE_CHANGES, true);
        CRacePreference race = new CRacePreference(3);
        CBasePlayer authoredComputer = config.getPlayer(1);
        authoredComputer.setName("Scripted ally");
        authoredComputer.setTeam(2);
        authoredComputer.setColor(9);
        authoredComputer.setStartLocationIndex(7);
        authoredComputer.setRacePref(race);
        authoredComputer.setRaceSelectable(false);
        authoredComputer.setOnScoreScreen(true);
        authoredComputer.setAIDifficulty(AIDifficulty.INSANE);
        authoredComputer.setAlliance(human, CAllianceType.PASSIVE, true);
        authoredComputer.setTaxRate(human, CPlayerState.RESOURCE_GOLD, 20);
        slot(config, maxPlayers, CMapControl.USER, CPlayerSlotState.PLAYING);
        config.getPlayer(maxPlayers).setName("Compatibility extra slot");
        for (int index = maxPlayers - 4; index < maxPlayers; index++) {
            config.getPlayer(index).setSlotState(CPlayerSlotState.PLAYING);
        }

        equal(human, SinglePlayerMapSetup.initialize(config, maxPlayers, false, null), "sparse late human selected");
        state(config, 1, CPlayerSlotState.PLAYING, "authored non-fixed computer remains active");
        state(config, 2, CPlayerSlotState.LEFT, "other non-fixed computer retains special state");
        equal("Authored local name", config.getPlayer(human).getName(), "null profile preserves authored name");
        equal("Scripted ally", authoredComputer.getName(), "AI name preserved");
        equal(2, authoredComputer.getTeam(), "team preserved");
        equal(9, authoredComputer.getColor(), "color preserved");
        equal(7, authoredComputer.getStartLocationIndex(), "start location preserved");
        equal(true, authoredComputer.isRacePrefSet(race), "race preserved");
        equal(false, authoredComputer.isRaceSelectable(), "fixed race setting preserved");
        equal(true, authoredComputer.isOnScoreScreen(), "score screen setting preserved");
        equal(AIDifficulty.INSANE, authoredComputer.getAIDifficulty(), "AI difficulty preserved");
        equal(true, authoredComputer.hasAlliance(human, CAllianceType.PASSIVE), "alliance preserved");
        equal(20, authoredComputer.getTaxRate(human, CPlayerState.RESOURCE_GOLD), "tax rate preserved");
        equal(3, config.getTeamCount(), "team count preserved");
        equal(true, config.isMapFlagSet(CMapFlag.MAP_LOCK_ALLIANCE_CHANGES), "map flags preserved");
        equal("Compatibility extra slot", config.getPlayer(maxPlayers).getName(), "out-of-range name untouched");
        state(config, maxPlayers, CPlayerSlotState.PLAYING, "out-of-range slot untouched");
        for (int index = maxPlayers - 4; index < maxPlayers; index++) {
            equal(CMapControl.NEUTRAL, config.getPlayer(index).getController(), "reserved neutral controller preserved");
            state(config, index, CPlayerSlotState.PLAYING, "reserved neutral state preserved");
        }

        for (CMapControl controller : new CMapControl[] {
                CMapControl.NONE, CMapControl.RESCUABLE, CMapControl.CREEP, CMapControl.NEUTRAL}) {
            for (CPlayerSlotState state : CPlayerSlotState.values()) {
                for (boolean fixed : new boolean[] {false, true}) {
                    War3MapConfig special = new War3MapConfig(maxPlayers);
                    slot(special, 0, CMapControl.USER, CPlayerSlotState.EMPTY);
                    slot(special, 1, controller, state);
                    SinglePlayerMapSetup.initialize(special, maxPlayers, fixed, "Local");
                    equal(controller, special.getPlayer(1).getController(), "special controller preserved");
                    state(special, 1, state, "special slot preserved, including neutral unit owners");
                }
            }
        }
    }

    private static void localPlayerSelection(int maxPlayers) {
        War3MapConfig config = new War3MapConfig(maxPlayers);
        slot(config, 0, CMapControl.COMPUTER, CPlayerSlotState.PLAYING);
        slot(config, 1, CMapControl.USER, CPlayerSlotState.EMPTY);
        slot(config, 2, CMapControl.USER, CPlayerSlotState.LEFT);
        slot(config, 3, CMapControl.NONE, CPlayerSlotState.PLAYING);
        slot(config, 5, CMapControl.USER, CPlayerSlotState.PLAYING);
        slot(config, 8, CMapControl.USER, CPlayerSlotState.PLAYING);
        config.getPlayer(5).setName("Saved/edited player");
        equal(5, SinglePlayerMapSetup.findLocalPlayer(config, maxPlayers), "first currently active human selected");
        state(config, 1, CPlayerSlotState.EMPTY, "selection does not re-enable an empty human");
        state(config, 2, CPlayerSlotState.LEFT, "selection does not re-enable a departed human");
        state(config, 8, CPlayerSlotState.PLAYING, "selection does not normalize an edited or saved lobby");
        equal("Saved/edited player", config.getPlayer(5).getName(), "selection does not rename the player");
        config.getPlayer(5).setSlotState(CPlayerSlotState.EMPTY);
        equal(8, SinglePlayerMapSetup.findLocalPlayer(config, maxPlayers), "selection follows local slot changes");
        config.getPlayer(8).setSlotState(CPlayerSlotState.EMPTY);
        equal(-1, SinglePlayerMapSetup.findLocalPlayer(config, maxPlayers), "no active user has no player-zero fallback");

        War3MapConfig noHuman = new War3MapConfig(maxPlayers);
        slot(noHuman, 0, CMapControl.COMPUTER, CPlayerSlotState.EMPTY);
        equal(-1, SinglePlayerMapSetup.initialize(noHuman, maxPlayers, true, "Local"), "AI-only map has no human");
        equal(CMapControl.COMPUTER, noHuman.getPlayer(0).getController(), "AI-only map is not rewritten as a human");
        equal(-1, SinglePlayerMapSetup.findLocalPlayer(noHuman, maxPlayers), "AI cannot be local player");
    }

    private static void slot(War3MapConfig config, int index, CMapControl controller, CPlayerSlotState state) {
        config.getPlayer(index).setController(controller);
        config.getPlayer(index).setSlotState(state);
    }

    private static int activeHumans(War3MapConfig config, int maxPlayers) {
        int count = 0;
        for (int i = 0; i < maxPlayers; i++) {
            if ((config.getPlayer(i).getController() == CMapControl.USER)
                    && (config.getPlayer(i).getSlotState() == CPlayerSlotState.PLAYING)) {
                count++;
            }
        }
        return count;
    }

    private static void state(War3MapConfig config, int index, CPlayerSlotState expected, String message) {
        equal(expected, config.getPlayer(index).getSlotState(), message);
    }

    private static void equal(Object expected, Object actual, String message) {
        checks++;
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(message + ": expected=" + expected + ", actual=" + actual);
        }
    }
}
