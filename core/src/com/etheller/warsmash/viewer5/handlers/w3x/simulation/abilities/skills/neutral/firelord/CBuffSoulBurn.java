package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.firelord;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedSpellDamage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** Soul Burn (BNso): damage per second plus a silence for the full duration. */
public final class CBuffSoulBurn extends CBuffTimedSpellDamage {
	private final StateModBuff disableSpells = new StateModBuff(StateModBuffType.DISABLE_SPELLS, 1);

	public CBuffSoulBurn(final int handleId, final War3ID alias, final float duration, final CUnit source,
			final float damagePerSecond) {
		super(handleId, alias, duration, source, damagePerSecond, CDamageType.FIRE);
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		super.onBuffAdd(game, unit);
		unit.addStateModBuff(this.disableSpells);
		unit.computeUnitState(game, StateModBuffType.DISABLE_SPELLS);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		super.onBuffRemove(game, unit);
		unit.removeStateModBuff(this.disableSpells);
		unit.computeUnitState(game, StateModBuffType.DISABLE_SPELLS);
	}

	@Override
	public boolean isTimedLifeBar() {
		return false;
	}
}
