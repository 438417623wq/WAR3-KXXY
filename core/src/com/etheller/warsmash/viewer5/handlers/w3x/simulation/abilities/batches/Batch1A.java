package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.batches;

import java.util.Map;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.firelord.CAbilitySoulBurn;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.naga.CAbilityForkedLightning;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.shadowhunter.CAbilityHealingWave;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.shadowhunter.CAbilityHex;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.CAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionSpellBase;

/** Hero presets batch 1A: Shadow Hunter Hex / Healing Wave, Fire Lord Soul Burn, Naga Forked Lightning. */
public final class Batch1A {
	private Batch1A() {
	}

	public static void register(final Map<War3ID, CAbilityTypeDefinition> registry) {
		registry.put(War3ID.fromString("AOhx"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityHex(handleId, alias)));
		registry.put(War3ID.fromString("AOhw"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityHealingWave(handleId, alias)));
		registry.put(War3ID.fromString("ANso"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilitySoulBurn(handleId, alias)));
		registry.put(War3ID.fromString("ANfl"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityForkedLightning(handleId, alias)));
	}
}
