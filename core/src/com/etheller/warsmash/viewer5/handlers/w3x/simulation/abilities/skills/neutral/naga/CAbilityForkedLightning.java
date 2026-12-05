package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.naga;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;

/**
 * Naga Sea Witch Forked Lightning (ANfl). Unit target, magic damage, "a cone of lightning".
 *
 * <p>DataA damage per unit, DataB maximum units hit, DataC maximum distance from the caster and
 * DataD cone width. Liquipedia lists the target type as unit target with max distance 900, which
 * is why this is not a point-target spell.
 *
 * <p>The cone is modeled as a constant-width corridor of DataD anchored at the caster and pointing
 * at the primary target; the widening shape is not modeled, and the original forked lightning art
 * is not drawn (each hit only plays the ability's own target effect).
 */
public final class CAbilityForkedLightning extends CAbilityTargetSpellBase {
	private float damage;
	private int maximumTargets;
	private float maximumDistance;
	private float coneWidth;

	public CAbilityForkedLightning(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.forkedlightning;
	}

	@Override
	public void populateData(final GameObject object, final int level) {
		this.damage = object.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.maximumTargets = object.getFieldAsInteger(AbilityFields.DATA_B + level, 0);
		this.maximumDistance = object.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.coneWidth = object.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
	}

	@Override
	public boolean doEffect(final CSimulation game, final CUnit caster, final AbilityTarget target) {
		final CUnit primary = target.visit(AbilityTargetVisitor.UNIT);
		if ((primary == null) || primary.isDead()
				|| primary.isUnitAlly(game.getPlayer(caster.getPlayerIndex()))
				|| !primary.canBeTargetedBy(game, caster, getTargetsAllowed())) {
			return false;
		}
		final float originX = caster.getX();
		final float originY = caster.getY();
		final double angle = ((primary.getX() == originX) && (primary.getY() == originY))
				? Math.toRadians(caster.getFacing())
				: Math.atan2(primary.getY() - originY, primary.getX() - originX);
		final float axisX = (float) Math.cos(angle);
		final float axisY = (float) Math.sin(angle);
		final float length = this.maximumDistance > 0 ? this.maximumDistance : getCastRange();
		final float halfWidth = Math.max(0, this.coneWidth) * 0.5f;

		final List<CUnit> others = new ArrayList<>();
		if (length > 0) {
			game.getWorldCollision().enumUnitsInRange(originX, originY, length, enumUnit -> {
				if ((enumUnit != primary) && !enumUnit.isDead()
						&& !enumUnit.isUnitAlly(game.getPlayer(caster.getPlayerIndex()))
						&& enumUnit.canBeTargetedBy(game, caster, getTargetsAllowed())) {
					final float along = (enumUnit.getX() - originX) * axisX + (enumUnit.getY() - originY) * axisY;
					final float perpendicular = Math.abs((enumUnit.getX() - originX) * -axisY
							+ (enumUnit.getY() - originY) * axisX);
					if ((along >= 0) && (along <= length) && (perpendicular <= halfWidth)) {
						others.add(enumUnit);
					}
				}
				return false;
			});
		}
		others.sort(Comparator.comparingDouble(unit -> {
			final float dx = unit.getX() - originX;
			final float dy = unit.getY() - originY;
			return dx * dx + dy * dy;
		}));
		// The cast target is always damageable; the remaining slots fork to the closest units.
		game.createTemporarySpellEffectOnUnit(primary, getAlias(), CEffectType.TARGET);
		primary.damage(game, caster, false, true, CAttackType.SPELLS, CDamageType.MAGIC,
				CWeaponSoundTypeJass.WHOKNOWS.name(), this.damage);
		final int hits = Math.min(Math.max(1, this.maximumTargets) - 1, others.size());
		for (int i = 0; i < hits; i++) {
			final CUnit unit = others.get(i);
			game.createTemporarySpellEffectOnUnit(unit, getAlias(), CEffectType.TARGET);
			unit.damage(game, caster, false, true, CAttackType.SPELLS, CDamageType.MAGIC,
					CWeaponSoundTypeJass.WHOKNOWS.name(), this.damage);
		}
		return false;
	}
}
