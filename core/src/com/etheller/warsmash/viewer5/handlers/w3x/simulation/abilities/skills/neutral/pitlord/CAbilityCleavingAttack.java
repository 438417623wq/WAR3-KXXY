package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.pitlord;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackEffectListenerStacking;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPostDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerPriority;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;

/**
 * Cleaving Attack (ANca): every melee hit also damages enemies within {@code Area} of the victim for
 * {@code DataA} of the dealt damage (30% / 55% / 80%).
 *
 * <p>
 * The splash is computed from the damage the victim actually took ({@code onHit} hands back the
 * applied amount), not from the attack's nominal damage, so armor and damage reduction are already
 * part of the number that gets shared out — that is what the original does as well.
 * </p>
 *
 * <p>
 * The post damage listener is not told which weapon fired, so a pre damage listener records the
 * weapon type and the splash is skipped for ranged weapons. {@code CWeaponType.isRanged()} cannot
 * be used for this: its constructor never assigns the flag, so it reports {@code false} for every
 * weapon. The melee/ranged split is therefore read straight off the enum.
 * </p>
 *
 * <p>
 * Not implemented: the original ignores the splash when the attack misses or hits a ward/ethereal
 * unit; here those cases are covered only in so far as the hit produced damage. Cleave damage is
 * dealt as ordinary physical damage and can therefore be reduced by armor a second time, which the
 * original also does.
 * </p>
 */
public final class CAbilityCleavingAttack extends CAbilityPassiveSpellBase {
	private float factor;
	private float area;
	private CWeaponType lastWeaponType;
	private final CUnitAttackPreDamageListener recordWeapon;
	private final CUnitAttackPostDamageListener cleave;

	public CAbilityCleavingAttack(final int handleId, final War3ID alias) {
		super(handleId, alias, alias);
		this.recordWeapon = (game, attacker, target, weaponType, attackType, damageType, result) -> {
			this.lastWeaponType = weaponType;
			return new CUnitAttackEffectListenerStacking();
		};
		this.cleave = (game, attacker, target, damage) -> {
			if ((attacker == null) || attacker.isDead() || (damage <= 0) || (this.factor <= 0)
					|| (this.area <= 0) || !isMelee(this.lastWeaponType)) {
				return;
			}
			final CUnit victim = target.visit(AbilityTargetVisitor.UNIT);
			if ((victim == null) || (victim == attacker)) {
				return;
			}
			final float share = damage * this.factor;
			// Collect first, damage afterwards: a splash can kill a bystander, and CUnit.kill removes
			// the unit from the collision world while enumUnitsInRange is still walking it.
			final List<CUnit> targets = new ArrayList<>();
			game.getWorldCollision().enumUnitsInRange(victim.getX(), victim.getY(), this.area, unit -> {
				if ((unit != victim) && !unit.isDead() && unit.canBeTargetedBy(game, attacker, getTargetsAllowed())) {
					targets.add(unit);
				}
				return false;
			});
			for (final CUnit unit : targets) {
				if (!unit.isDead()) {
					unit.damage(game, attacker, false, false, CAttackType.NORMAL, CDamageType.NORMAL,
							CWeaponSoundTypeJass.WHOKNOWS.name(), share);
				}
			}
		};
	}

	@Override
	public void populateData(final GameObject object, final int level) {
		this.factor = object.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		// DataA is delivered as a ratio by this map; older object data stores it as a percentage.
		if (this.factor > 1) {
			this.factor /= 100f;
		}
		this.area = object.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		unit.addPreDamageListener(CUnitAttackPreDamageListenerPriority.STACKING, this.recordWeapon);
		unit.addPostDamageListener(this.cleave);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		unit.removePreDamageListener(CUnitAttackPreDamageListenerPriority.STACKING, this.recordWeapon);
		unit.removePostDamageListener(this.cleave);
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit unit) {
		onRemove(game, unit);
	}

	@Override
	public void onRevive(final CSimulation game, final CUnit unit) {
		// A script that revives the unit keeps the ability on it; the listeners detached by onDeath
		// have to come back, otherwise the revived unit cleaves nothing.
		onAdd(game, unit);
	}

	private static boolean isMelee(final CWeaponType weaponType) {
		return (weaponType == CWeaponType.NORMAL) || (weaponType == CWeaponType.INSTANT);
	}

	public float getFactor() {
		return this.factor;
	}

	public float getCleaveArea() {
		return this.area;
	}
}
