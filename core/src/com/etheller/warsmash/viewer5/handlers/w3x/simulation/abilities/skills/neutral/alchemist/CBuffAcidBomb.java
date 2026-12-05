package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.alchemist;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffSpellSlow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/**
 * Acid Bomb: damage over time plus an armor reduction while the acid lasts.
 *
 * <p>
 * The primary target takes DataD per second and every other unit caught in the splash takes DataE
 * per second (Patch 1.29 changed exactly these two numbers, which is how they are labelled in the
 * data: DataD = primary attack damage, DataE = secondary attack damage). DataC is the armor
 * reduction; DataA / DataB are the movement and attack speed reductions and are zero in this map.
 * DataF is the interval between damage applications, so DataE is already a per-second value.
 * </p>
 *
 * <p>
 * The tick damage uses the game's own ACID damage type: in the original the acid burn is not
 * reduced by armor, which is why the spell can lower armor to help physical attacks without the
 * burn itself scaling. Not implemented: the thrown flask projectile (the effect fires at the target
 * immediately).
 * </p>
 */
public final class CBuffAcidBomb extends CBuffSpellSlow {
	private final CUnit source;
	private final float damagePerSecond;
	private final float armorReduction;
	private final NonStackingStatBuff armor;
	private float remaining;
	private int lastTick;
	private boolean active;

	public CBuffAcidBomb(final int handleId, final War3ID alias, final float duration, final CUnit source,
			final float damagePerSecond, final float armorReduction, final float attackSpeedReduction,
			final float movementReduction) {
		super(handleId, alias, duration, attackSpeedReduction, movementReduction);
		this.source = source;
		this.damagePerSecond = damagePerSecond;
		this.armorReduction = armorReduction;
		this.armor = new NonStackingStatBuff(NonStackingStatBuffType.DEF, alias.asStringValue(), -armorReduction);
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		super.onBuffAdd(game, unit);
		if (this.armorReduction != 0) {
			unit.addNonStackingStatBuff(this.armor);
		}
		this.remaining = Math.max(0, getDurationMax());
		this.lastTick = game.getGameTurnTick();
		this.active = true;
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		if (this.armorReduction != 0) {
			unit.removeNonStackingStatBuff(this.armor);
		}
		this.active = false;
		super.onBuffRemove(game, unit);
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (this.active) {
			final int tick = game.getGameTurnTick();
			final float elapsed = Math.min(this.remaining,
					Math.max(0, tick - this.lastTick) * WarsmashConstants.SIMULATION_STEP_TIME);
			this.lastTick = tick;
			this.remaining -= elapsed;
			if ((elapsed > 0) && !unit.isDead()) {
				unit.damage(game, this.source, false, true, CAttackType.SPELLS, CDamageType.ACID,
						CWeaponSoundTypeJass.WHOKNOWS.name(), this.damagePerSecond * elapsed);
			}
		}
		super.onTick(game, unit);
	}

	public float getDamagePerSecond() {
		return this.damagePerSecond;
	}

	public float getArmorReduction() {
		return this.armorReduction;
	}

	@Override
	public boolean isTimedLifeBar() {
		return false;
	}
}
