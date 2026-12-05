package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;

/** Spell DPS integrated over simulation time, including the final partial tick. */
public class CBuffTimedSpellDamage extends CBuffTimed {
	private final CUnit source;
	private final float damagePerSecond;
	private final CDamageType damageType;
	private float remaining;
	private int lastTick;
	private boolean active;

	public CBuffTimedSpellDamage(final int handleId, final War3ID alias, final float duration,
			final CUnit source, final float damagePerSecond, final CDamageType damageType) {
		super(handleId, alias, alias, duration);
		this.source = source;
		this.damagePerSecond = damagePerSecond;
		this.damageType = damageType;
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		this.remaining = Math.max(0, getDurationMax());
		this.lastTick = game.getGameTurnTick();
		this.active = true;
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		this.active = false;
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (!this.active) {
			return;
		}
		final int tick = game.getGameTurnTick();
		final float elapsed = Math.min(this.remaining,
				Math.max(0, tick - this.lastTick) * WarsmashConstants.SIMULATION_STEP_TIME);
		this.lastTick = tick;
		this.remaining -= elapsed;
		if ((elapsed > 0) && !unit.isDead()) {
			unit.damage(game, this.source, false, true, CAttackType.SPELLS, this.damageType,
					CWeaponSoundTypeJass.WHOKNOWS.name(), this.damagePerSecond * elapsed);
		}
		if (this.active && ((this.remaining <= 0.000001f) || unit.isDead())) {
			unit.remove(game, this);
		}
	}

	@Override
	public boolean isTimedLifeBar() {
		return false;
	}
}
