package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.pitlord;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackEffectListenerStacking;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerPriority;

/**
 * Howl of Terror: the affected unit deals a percentage less attack damage for the duration.
 *
 * <p>
 * The reduction is a multiplier on outgoing weapon damage, not a flat bonus, because DataA is a
 * ratio (0.3 / 0.4 / 0.5). It is hooked at the STACKING priority so that it composes with accuracy,
 * critical strike and bash listeners instead of replacing them.
 * </p>
 *
 * <p>
 * Not implemented: the original also shrinks the unit's damage shown in the UI immediately; the
 * engine only applies the multiplier when a hit is resolved.
 * </p>
 */
public final class CBuffHowlOfTerror extends CBuffTimed {
	private final float damageReduction;
	private final CUnitAttackPreDamageListener weaken;

	public CBuffHowlOfTerror(final int handleId, final War3ID alias, final float duration,
			final float damageReduction) {
		super(handleId, alias, alias, duration);
		this.damageReduction = Math.max(0, Math.min(1, damageReduction));
		this.weaken = (game, attacker, target, weaponType, attackType, damageType, result) -> {
			result.addDamageMultiplier(1.0f - this.damageReduction);
			return new CUnitAttackEffectListenerStacking();
		};
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		unit.addPreDamageListener(CUnitAttackPreDamageListenerPriority.STACKING, this.weaken);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		unit.removePreDamageListener(CUnitAttackPreDamageListenerPriority.STACKING, this.weaken);
	}

	public float getDamageReduction() {
		return this.damageReduction;
	}

	@Override
	public boolean isTimedLifeBar() {
		return false;
	}
}
