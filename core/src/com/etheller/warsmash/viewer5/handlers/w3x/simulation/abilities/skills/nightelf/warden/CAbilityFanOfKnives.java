package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.warden;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;

/**
 * Fan of Knives (AEfk): instant, no target, damages organic enemies around the Warden.
 *
 * <p>
 * DataA is the damage each target takes, DataB the most damage the whole cast may deal and DataC a
 * target limit (0 = unlimited). DataD is the "maximum speed adjustment" and is 100 here, i.e. no
 * slow; the original's optional slow is therefore not wired. Targets are picked closest first so
 * that the total damage cap is deterministic.
 * </p>
 */
public final class CAbilityFanOfKnives extends CAbilityNoTargetSpellBase {
	private float area;
	private float damagePerTarget;
	private float maxTotalDamage;
	private int maxTargets;

	public CAbilityFanOfKnives(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.fanofknives;
	}

	@Override
	public void populateData(final GameObject object, final int level) {
		this.area = object.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.damagePerTarget = object.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.maxTotalDamage = object.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.maxTargets = object.getFieldAsInteger(AbilityFields.DATA_C + level, 0);
	}

	@Override
	public boolean doEffect(final CSimulation game, final CUnit caster, final AbilityTarget target) {
		final List<CUnit> candidates = new ArrayList<>();
		game.getWorldCollision().enumUnitsInRange(caster.getX(), caster.getY(), this.area, unit -> {
			if (!unit.isDead() && !unit.isUnitAlly(game.getPlayer(caster.getPlayerIndex()))
					&& unit.canBeTargetedBy(game, caster, getTargetsAllowed())) {
				candidates.add(unit);
			}
			return false;
		});
		candidates.sort(Comparator.comparingDouble(unit -> {
			final float dx = unit.getX() - caster.getX();
			final float dy = unit.getY() - caster.getY();
			return (dx * dx) + (dy * dy);
		}));
		float remaining = (this.maxTotalDamage > 0) ? this.maxTotalDamage : Float.MAX_VALUE;
		final int count = (this.maxTargets > 0) ? Math.min(this.maxTargets, candidates.size()) : candidates.size();
		for (int i = 0; (i < count) && (remaining > 0); i++) {
			final float amount = Math.min(this.damagePerTarget, remaining);
			if (amount <= 0) {
				break;
			}
			final CUnit unit = candidates.get(i);
			unit.damage(game, caster, false, true, CAttackType.SPELLS, CDamageType.MAGIC,
					CWeaponSoundTypeJass.WHOKNOWS.name(), amount);
			remaining -= amount;
		}
		game.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		return false;
	}
}
