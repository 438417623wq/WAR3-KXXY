package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.alchemist;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

/**
 * The remaining waves of a Healing Spray cast, carried by the caster so that killing the Alchemist
 * stops the spray like the original's channel.
 *
 * <p>
 * A wave heals up to {@code maxTargets} organic units inside {@code area} for {@code healPerWave}
 * each, but never more than {@code capPerWave} total, closest units first. Which units are legal is
 * decided by the ability's own target flags.
 * </p>
 */
public final class CBuffHealingSpray extends CBuffTimed {
	private final CUnit caster;
	private final AbilityPointTarget point;
	private final float area;
	private final float healPerWave;
	private final float capPerWave;
	private final int maxTargets;
	private final EnumSet<CTargetType> targetsAllowed;
	private final int intervalTicks;
	private int remainingWaves;
	private int nextWaveTick;
	private boolean active;

	public CBuffHealingSpray(final int handleId, final War3ID alias, final CUnit caster,
			final AbilityPointTarget point, final float area, final float healPerWave, final float capPerWave,
			final int maxTargets, final EnumSet<CTargetType> targetsAllowed, final int remainingWaves,
			final float interval) {
		super(handleId, alias, alias, Math.max(0.01f, remainingWaves * interval));
		this.caster = caster;
		this.point = new AbilityPointTarget(point.getX(), point.getY());
		this.area = area;
		this.healPerWave = healPerWave;
		this.capPerWave = capPerWave;
		this.maxTargets = maxTargets;
		this.targetsAllowed = targetsAllowed.clone();
		this.remainingWaves = remainingWaves;
		this.intervalTicks = Math.max(1, Math.round(interval / WarsmashConstants.SIMULATION_STEP_TIME));
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		this.active = true;
		this.nextWaveTick = game.getGameTurnTick() + this.intervalTicks;
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		this.active = false;
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (this.active) {
			final int tick = game.getGameTurnTick();
			while ((this.remainingWaves > 0) && (tick >= this.nextWaveTick)) {
				applyWave(game, this.caster, this.point, this.area, this.healPerWave, this.capPerWave,
						this.maxTargets, this.targetsAllowed);
				this.remainingWaves--;
				this.nextWaveTick += this.intervalTicks;
			}
		}
		super.onTick(game, unit);
	}

	/**
	 * Heals one wave. Public so that the first wave of a cast can use the same code as the rest
	 * without waiting for the buff's first tick.
	 */
	public static void applyWave(final CSimulation game, final CUnit caster, final AbilityPointTarget point,
			final float area, final float healPerWave, final float capPerWave, final int maxTargets,
			final EnumSet<CTargetType> targetsAllowed) {
		final List<CUnit> candidates = new ArrayList<>();
		game.getWorldCollision().enumUnitsInRange(point.getX(), point.getY(), area, unit -> {
			if (!unit.isDead() && unit.canBeTargetedBy(game, caster, targetsAllowed)) {
				candidates.add(unit);
			}
			return false;
		});
		candidates.sort(Comparator.comparingDouble(unit -> {
			final float dx = unit.getX() - point.getX();
			final float dy = unit.getY() - point.getY();
			return (dx * dx) + (dy * dy);
		}));
		float cap = (capPerWave > 0) ? capPerWave : Float.MAX_VALUE;
		final int count = (maxTargets > 0) ? Math.min(maxTargets, candidates.size()) : candidates.size();
		for (int i = 0; (i < count) && (cap > 0); i++) {
			final CUnit unit = candidates.get(i);
			final float before = unit.getLife();
			unit.heal(game, Math.min(healPerWave, cap));
			cap -= Math.max(0, unit.getLife() - before);
		}
	}

	@Override
	public boolean isTimedLifeBar() {
		return false;
	}
}
