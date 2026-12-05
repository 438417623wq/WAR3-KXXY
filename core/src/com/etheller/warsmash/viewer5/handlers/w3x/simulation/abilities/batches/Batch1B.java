package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.batches;

import java.util.Map;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.alchemist.CAbilityAcidBomb;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.alchemist.CAbilityHealingSpray;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.pitlord.CAbilityHowlOfTerror;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.warden.CAbilityFanOfKnives;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.CAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionSpellBase;

/** Hero presets batch 1B: Alchemist Acid Bomb / Healing Spray, Pit Lord Howl of Terror, Warden Fan of Knives. */
public final class Batch1B {
	private Batch1B() {
	}

	public static void register(final Map<War3ID, CAbilityTypeDefinition> registry) {
		registry.put(War3ID.fromString("ANab"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityAcidBomb(handleId, alias)));
		registry.put(War3ID.fromString("ANhs"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityHealingSpray(handleId, alias)));
		registry.put(War3ID.fromString("ANht"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityHowlOfTerror(handleId, alias)));
		registry.put(War3ID.fromString("AEfk"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityFanOfKnives(handleId, alias)));
	}
}
