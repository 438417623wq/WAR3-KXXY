package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.keeper;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedSpellDamage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

public final class CBuffEntanglingRoots extends CBuffTimedSpellDamage {
	private final StateModBuff snare = new StateModBuff(StateModBuffType.SNARED, 1);
	private final StateModBuff disableAttack = new StateModBuff(StateModBuffType.DISABLE_ATTACK, 1);

	public CBuffEntanglingRoots(final int handleId, final War3ID alias, final float duration,
			final CUnit source, final float damagePerSecond) {
		super(handleId, alias, duration, source, damagePerSecond, CDamageType.PLANT);
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		super.onBuffAdd(game, unit);
		unit.addStateModBuff(this.snare);
		unit.addStateModBuff(this.disableAttack);
		unit.computeUnitState(game, StateModBuffType.SNARED);
		unit.computeUnitState(game, StateModBuffType.DISABLE_ATTACK);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		super.onBuffRemove(game, unit);
		unit.removeStateModBuff(this.snare);
		unit.removeStateModBuff(this.disableAttack);
		unit.computeUnitState(game, StateModBuffType.SNARED);
		unit.computeUnitState(game, StateModBuffType.DISABLE_ATTACK);
	}
}
