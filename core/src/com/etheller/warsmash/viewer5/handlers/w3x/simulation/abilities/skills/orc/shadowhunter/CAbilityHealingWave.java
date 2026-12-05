package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.shadowhunter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

/**
 * Shadow Hunter Healing Wave (AOhw). Unit target, friendly organic.
 *
 * <p>DataA heals the primary target, DataB is the total number of units healed (primary included)
 * and DataC is the per-jump reduction. Each jump looks for the closest not-yet-healed ally within
 * Area of the previous target. All jumps resolve inside the cast, matching the total healing of the
 * original; the original's staggered wave travel and its lightning art are not reproduced.
 */
public final class CAbilityHealingWave extends CAbilityTargetSpellBase {
	private float healAmount;
	private int totalTargets;
	private float jumpReduction;
	private float jumpRadius;

	public CAbilityHealingWave(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.healingwave;
	}

	@Override
	public void populateData(final GameObject object, final int level) {
		this.healAmount = object.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.totalTargets = object.getFieldAsInteger(AbilityFields.DATA_B + level, 0);
		this.jumpReduction = object.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.jumpRadius = object.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
	}

	@Override
	protected void innerCheckCanTargetSpell(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if ((targetUnit == null) || !targetUnit.isUnitAlly(game.getPlayer(unit.getPlayerIndex()))) {
			receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_THIS_ACTION);
			return;
		}
		super.innerCheckCanTargetSpell(game, unit, orderId, target, receiver);
	}

	@Override
	public boolean doEffect(final CSimulation game, final CUnit caster, final AbilityTarget target) {
		final CUnit primary = target.visit(AbilityTargetVisitor.UNIT);
		if ((primary == null) || primary.isDead()
				|| !primary.isUnitAlly(game.getPlayer(caster.getPlayerIndex()))
				|| !primary.canBeTargetedBy(game, caster, getTargetsAllowed())) {
			return false;
		}
		final Set<CUnit> healed = new HashSet<>();
		float amount = this.healAmount;
		CUnit current = primary;
		for (int jump = 0; (jump < Math.max(1, this.totalTargets)) && (current != null); jump++) {
			healed.add(current);
			current.heal(game, amount);
			game.createTemporarySpellEffectOnUnit(current, getAlias(), CEffectType.TARGET);
			amount = Math.max(0, amount * (1.0f - this.jumpReduction));
			current = findNextTarget(game, caster, current, this.jumpRadius, healed);
		}
		return false;
	}

	private CUnit findNextTarget(final CSimulation game, final CUnit caster, final CUnit from, final float radius,
			final Set<CUnit> healed) {
		final List<CUnit> candidates = new ArrayList<>();
		game.getWorldCollision().enumUnitsInRange(from.getX(), from.getY(), radius, enumUnit -> {
			if (!healed.contains(enumUnit) && !enumUnit.isDead()
					&& enumUnit.isUnitAlly(game.getPlayer(caster.getPlayerIndex()))
					&& enumUnit.canBeTargetedBy(game, caster, getTargetsAllowed())) {
				candidates.add(enumUnit);
			}
			return false;
		});
		CUnit closest = null;
		float closestDistance = Float.MAX_VALUE;
		for (final CUnit candidate : candidates) {
			final float dx = candidate.getX() - from.getX();
			final float dy = candidate.getY() - from.getY();
			final float distance = dx * dx + dy * dy;
			if (distance < closestDistance) {
				closestDistance = distance;
				closest = candidate;
			}
		}
		return closest;
	}
}
