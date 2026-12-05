package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.darkranger;

import java.util.ArrayList;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;

/**
 * Black Arrow mark: if the bearer dies before the mark expires, a Dark Minion is raised.
 *
 * <p>
 * The original only raises a minion from non-hero victims, and only while the debuff is still on the
 * corpse, so both are checked here. The minion is spawned where the victim died and gets a timed
 * life buff of {@code DataC} seconds, which removes it when it runs out.
 * </p>
 */
public final class CBuffBlackArrow extends CBuffTimed {
	private final CUnit source;
	private final War3ID minionType;
	private final War3ID minionBuffId;
	private final float minionDuration;

	public CBuffBlackArrow(final int handleId, final War3ID alias, final float duration, final CUnit source,
			final War3ID minionType, final War3ID minionBuffId, final float minionDuration) {
		super(handleId, alias, alias, duration);
		this.source = source;
		this.minionType = minionType;
		this.minionBuffId = minionBuffId;
		this.minionDuration = minionDuration;
	}

	/** Refresh instead of stacking: the original keeps a single mark per victim. */
	public static void replace(final CSimulation game, final CUnit unit, final CBuffBlackArrow buff) {
		for (final CAbility existing : new ArrayList<>(unit.getAbilities())) {
			if ((existing.getClass() == buff.getClass()) && existing.getAlias().equals(buff.getAlias())) {
				unit.remove(game, existing);
			}
		}
		unit.add(game, buff);
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit unit) {
		// The mark is consumed by the death: a second minion must not come from it.
		unit.remove(game, this);
		if ((this.source == null) || (this.minionType == null) || unit.isHero() || this.source.isDead()) {
			return;
		}
		final CUnit minion = game.createUnit(this.minionType, this.source.getPlayerIndex(), unit.getX(), unit.getY(),
				unit.getFacing());
		if ((minion != null) && (this.minionDuration > 0)) {
			minion.add(game, new CBuffTimedLife(game.getHandleIdAllocator().createId(), this.minionBuffId,
					this.minionDuration, false));
		}
	}

	@Override
	public boolean isTimedLifeBar() {
		return false;
	}
}
