package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import java.util.ArrayList;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/** A removable spell slow that leaves the unit's base speed and other modifiers intact. */
public class CBuffSpellSlow extends CBuffTimed {
	private final NonStackingStatBuff movement;
	private final NonStackingStatBuff attack;

	public CBuffSpellSlow(final int handleId, final War3ID alias, final float duration,
			final float attackReduction, final float movementReduction) {
		super(handleId, alias, alias, duration);
		this.movement = new NonStackingStatBuff(NonStackingStatBuffType.MVSPDPCT,
				alias.asStringValue(), -movementReduction);
		this.attack = new NonStackingStatBuff(NonStackingStatBuffType.ATKSPD,
				alias.asStringValue(), -attackReduction);
	}

	/** Refresh the same kind/alias instead of accumulating modifiers or damage instances. */
	public static void replace(final CSimulation game, final CUnit unit, final CBuffTimed buff) {
		for (final CAbility existing : new ArrayList<>(unit.getAbilities())) {
			if ((existing.getClass() == buff.getClass()) && existing.getAlias().equals(buff.getAlias())) {
				unit.remove(game, existing);
			}
		}
		unit.add(game, buff);
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		unit.addNonStackingStatBuff(this.movement);
		unit.addNonStackingStatBuff(this.attack);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		unit.removeNonStackingStatBuff(this.movement);
		unit.removeNonStackingStatBuff(this.attack);
	}

	@Override
	public boolean isTimedLifeBar() {
		return false;
	}
}
