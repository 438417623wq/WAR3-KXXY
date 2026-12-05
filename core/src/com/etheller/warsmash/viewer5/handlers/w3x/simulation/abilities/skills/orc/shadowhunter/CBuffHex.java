package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.shadowhunter;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * Hex (BOhx): the target cannot attack or cast spells.
 *
 * <p>Not implemented: the original replaces the unit with a random critter from DataB. The engine
 * route for that is {@code CUnit.setTypeId}, which drops every ability the new type does not list
 * and rescales life/mana; applying it to a hero would lose learned skills, so this buff keeps the
 * unit's own type and only applies the mechanical part of the debuff.
 */
public final class CBuffHex extends CBuffTimed {
	private final StateModBuff disableSpells = new StateModBuff(StateModBuffType.DISABLE_SPELLS, 1);
	private final StateModBuff disableAttack = new StateModBuff(StateModBuffType.DISABLE_ATTACK, 1);

	public CBuffHex(final int handleId, final War3ID alias, final float duration) {
		super(handleId, alias, alias, duration);
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		unit.addStateModBuff(this.disableSpells);
		unit.addStateModBuff(this.disableAttack);
		unit.computeUnitState(game, StateModBuffType.DISABLE_SPELLS);
		unit.computeUnitState(game, StateModBuffType.DISABLE_ATTACK);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		unit.removeStateModBuff(this.disableSpells);
		unit.removeStateModBuff(this.disableAttack);
		unit.computeUnitState(game, StateModBuffType.DISABLE_SPELLS);
		unit.computeUnitState(game, StateModBuffType.DISABLE_ATTACK);
	}

	@Override
	public boolean isTimedLifeBar() {
		return false;
	}
}
