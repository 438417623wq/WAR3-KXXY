package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.priestess;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CAbilityArrowBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Searing Arrows (AHfa): every attack costs {@code Cost} mana and deals {@code DataA} extra damage
 * (10 / 20 / 30).
 *
 * <p>
 * The order ids are the ones the original uses for this ability: the command strings are
 * {@code flamingarrows} / {@code unflamingarrows}, and the attack order behind a manual cast is
 * {@code flamingarrowstarg}. The bonus damage uses the attack type of the shot, so armor and the
 * armor/damage-type table apply to it exactly like the rest of the hit, which matches the original
 * ("damage type is the same as the normal attack").
 * </p>
 */
public final class CAbilitySearingArrows extends CAbilityArrowBase {
	public CAbilitySearingArrows(final int handleId, final War3ID alias) {
		super(handleId, alias, alias, OrderIds.flamingarrowstarg, OrderIds.flamingarrows, OrderIds.unflamingarrows);
	}

	@Override
	protected void populateArrow(final GameObject object, final int level) {
		// Searing Arrows only carries the shared fields: DataA bonus damage, Cost mana per shot.
	}
}
