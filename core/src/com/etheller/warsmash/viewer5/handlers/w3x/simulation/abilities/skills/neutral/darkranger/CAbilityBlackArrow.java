package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.darkranger;

import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CAbilityArrowBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Black Arrow (ANba): an empowered shot that deals {@code DataA} extra damage and marks the target;
 * if the marked unit dies, a Dark Minion of {@code UnitID} is raised for {@code DataC} seconds.
 *
 * <p>
 * The mark is the {@code BNba} buff and lasts {@code Dur} (2 seconds on every level). The minion is
 * a normal unit created for the archer's player with a {@code BNdm} timed life, which is how the
 * original expires it as well. Both ids come out of the single {@code BuffID} field, which this map
 * stores as the pair {@code BNba,BNdm}; the engine reads that field as a comma separated list, so
 * the mark takes index 0 and the minion index 1.
 * </p>
 *
 * <p>
 * The data leaves {@code HeroDur} at 0 while {@code Dur} is 2. The engine's
 * {@code getDurationForTarget} would hand back that 0 for a hero and the mark would vanish on the
 * same tick, so the hero duration falls back to {@code Dur} when it is not positive.
 * </p>
 */
public final class CAbilityBlackArrow extends CAbilityArrowBase {
	private War3ID markBuffId;
	private War3ID minionType;
	private War3ID minionBuffId;
	private float markDuration;
	private float markHeroDuration;
	private float minionDuration;

	public CAbilityBlackArrow(final int handleId, final War3ID alias) {
		super(handleId, alias, alias, OrderIds.blackarrow, OrderIds.blackarrowon, OrderIds.blackarrowoff);
	}

	@Override
	protected void populateArrow(final GameObject object, final int level) {
		this.markDuration = object.getFieldAsFloat(AbilityFields.DURATION + level, 0);
		this.markHeroDuration = object.getFieldAsFloat(AbilityFields.HERO_DURATION + level, 0);
		if (this.markHeroDuration <= 0) {
			this.markHeroDuration = this.markDuration;
		}
		this.minionDuration = object.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.minionType = object.getFieldAsWar3ID(AbilityFields.UNIT_ID + level, -1);
		this.markBuffId = AbstractCAbilityTypeDefinition.getBuffId(object, level, 0);
		// Reading index 1 of a single valued field hands back index 0 again, so the list length
		// decides whether a separate minion buff exists.
		final List<String> buffIds = object.getFieldAsList(AbilityFields.BUFF + level);
		this.minionBuffId = buffIds.size() > 1 ? War3ID.fromString(buffIds.get(1)) : this.markBuffId;
	}

	@Override
	protected void onArrowHit(final CSimulation game, final CUnit attacker, final AbilityTarget target,
			final float damage) {
		final CUnit unit = unitOf(target);
		if ((unit == null) || unit.isDead() || (this.markBuffId == null)) {
			return;
		}
		final float duration = unit.isHero() ? this.markHeroDuration : this.markDuration;
		CBuffBlackArrow.replace(game, unit, new CBuffBlackArrow(game.getHandleIdAllocator().createId(),
				this.markBuffId, duration, attacker, this.minionType, this.minionBuffId, this.minionDuration));
	}

	public War3ID getMinionType() {
		return this.minionType;
	}

	public War3ID getMinionBuffId() {
		return this.minionBuffId;
	}

	public float getMarkDuration() {
		return this.markDuration;
	}

	public float getMarkHeroDuration() {
		return this.markHeroDuration;
	}

	public float getMinionDuration() {
		return this.minionDuration;
	}
}
