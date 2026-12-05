package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.brewmaster;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffSpellSlow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackEffectListenerStacking;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerPriority;

/** The actual Drunken Haze debuff also serves as Breath of Fire's ignition marker. */
public final class CBuffDrunkenHaze extends CBuffSpellSlow {
	private final CUnitAttackPreDamageListener accuracy;

	public CBuffDrunkenHaze(final int handleId, final War3ID alias, final float duration,
			final float missChance, final float movementReduction, final float attackReduction) {
		super(handleId, alias, duration, attackReduction, movementReduction);
		this.accuracy = (game, attacker, target, weapon, attackType, damageType, result) -> {
			if (game.getSeededRandom().nextFloat() < missChance) {
				result.setMiss(true);
			}
			return new CUnitAttackEffectListenerStacking();
		};
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		super.onBuffAdd(game, unit);
		unit.addPreDamageListener(CUnitAttackPreDamageListenerPriority.ACCURACY, this.accuracy);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		unit.removePreDamageListener(CUnitAttackPreDamageListenerPriority.ACCURACY, this.accuracy);
		super.onBuffRemove(game, unit);
	}
}
