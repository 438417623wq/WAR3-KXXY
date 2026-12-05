package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.batches;

import java.util.Map;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.darkranger.CAbilityBlackArrow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.pitlord.CAbilityCleavingAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.priestess.CAbilitySearingArrows;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.lich.CAbilityFrostArmor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.CAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionSpellBase;

/** Hero presets batch 1C: Lich Frost Armor, Priestess Searing Arrows, Dark Ranger Black Arrow, Pit Lord Cleaving Attack. */
public final class Batch1C {
	private Batch1C() {
	}

	public static void register(final Map<War3ID, CAbilityTypeDefinition> registry) {
		registry.put(War3ID.fromString("AUfu"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityFrostArmor(handleId, alias)));
		// AUfa is the same hero spell without the autocast flag and carries identical data; maps that
		// define their own Frost Armor alias (WarChasers' ACfa) inherit it.
		registry.put(War3ID.fromString("AUfa"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityFrostArmor(handleId, alias)));
		registry.put(War3ID.fromString("AHfa"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilitySearingArrows(handleId, alias)));
		registry.put(War3ID.fromString("ANba"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityBlackArrow(handleId, alias)));
		registry.put(War3ID.fromString("ANca"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityCleavingAttack(handleId, alias)));
	}
}
