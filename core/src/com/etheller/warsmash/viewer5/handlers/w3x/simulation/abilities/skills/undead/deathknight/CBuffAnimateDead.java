package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.deathknight;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** Animate Dead's unpurgeable lifetime and optional invulnerability, independent of the caster. */
public final class CBuffAnimateDead extends CBuffTimed {
	private final StateModBuff invulnerability;

	public CBuffAnimateDead(final int handleId, final War3ID alias, final float duration,
			final boolean invulnerable) {
		super(handleId, alias, alias, duration);
		this.invulnerability = invulnerable ? new StateModBuff(StateModBuffType.INVULNERABLE, 1) : null;
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		// The original corpse has been consumed. Neither expiry nor a scripted early
		// death may produce another corpse for resurrection/Animate Dead/Raise Dead.
		unit.setRaisable(false);
		unit.setDecays(false);
		// The corpse already paid its techtree cost when it first died; the expiry death
		// below must not subtract the same limit again.
		unit.setAnimatedDead(true);
		if (this.invulnerability != null) {
			unit.addStateModBuff(this.invulnerability);
			unit.computeUnitState(game, StateModBuffType.INVULNERABLE);
		}
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		if (this.invulnerability != null) {
			unit.removeStateModBuff(this.invulnerability);
			unit.computeUnitState(game, StateModBuffType.INVULNERABLE);
		}
		// kill() bypasses damage immunity and is harmless if onDeath removed the buff.
		unit.kill(game);
	}

	@Override
	public boolean isTimedLifeBar() {
		return true;
	}

	@Override
	public boolean isPhysical() {
		return true;
	}

	@Override
	public boolean isUniversal() {
		return true;
	}
}
