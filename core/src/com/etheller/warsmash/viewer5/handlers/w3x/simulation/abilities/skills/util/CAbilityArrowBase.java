package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import java.util.EnumSet;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractGenericSingleIconActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackEffectListenerStacking;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPostDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerPriority;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;

/**
 * Shared behaviour for the "arrow" abilities (Searing Arrows, Black Arrow): a toggleable attack
 * modifier that adds {@code DataA} damage to the next hits and spends {@code Cost} mana per shot.
 *
 * <p>
 * The ability owns two listeners on the caster. The pre-damage listener adds the bonus, the
 * post-damage listener charges the mana and lets the subclass react to the hit, which keeps the
 * mana cost tied to a hit that actually happened instead of to a miss.
 * </p>
 *
 * <p>
 * Deviation from the original: the engine's attack pipeline passes bonus damage to the target as a
 * separate value that never reaches the target's life total, so the arrow damage is merged into the
 * base damage of the hit. As a consequence a critical strike multiplies the arrow damage as well,
 * which the original does not do. The data in this map never puts a critical strike on the heroes
 * that own the arrows, so nothing here changes gameplay today.
 * </p>
 */
public abstract class CAbilityArrowBase extends AbstractGenericSingleIconActiveAbility implements CAbilitySpell {
	private final int baseOrderId;
	private final int autoCastOnOrderId;
	private final int autoCastOffOrderId;

	private boolean autoCastOn;
	private boolean bonusAppliedThisHit;
	private boolean pendingManualShot;
	private float bonusDamage;
	private int manaCost;
	private float castRange;
	private EnumSet<CTargetType> targetsAllowed;

	private final CUnitAttackPreDamageListener bonus;
	private final CUnitAttackPostDamageListener charge;

	protected CAbilityArrowBase(final int handleId, final War3ID code, final War3ID alias, final int baseOrderId,
			final int autoCastOnOrderId, final int autoCastOffOrderId) {
		super(handleId, code, alias);
		this.baseOrderId = baseOrderId;
		this.autoCastOnOrderId = autoCastOnOrderId;
		this.autoCastOffOrderId = autoCastOffOrderId;
		this.bonus = (game, attacker, target, weaponType, attackType, damageType, result) -> {
			// Reset first: a miss never reaches the post-damage listener, so the flag must not
			// survive into the next swing.
			this.bonusAppliedThisHit = false;
			if (!isFiring() || (attacker.getMana() < this.manaCost)) {
				return new CUnitAttackEffectListenerStacking();
			}
			if (this.bonusDamage != 0) {
				result.setBaseDamage(result.getBaseDamage() + this.bonusDamage);
			}
			// Marked even when DataA is 0: object data such as the Orb of Darkness (ANbs) adds no
			// damage but still has to mark the victim and charge its cost.
			this.bonusAppliedThisHit = true;
			return new CUnitAttackEffectListenerStacking();
		};
		this.charge = (game, attacker, target, damage) -> {
			if (!this.bonusAppliedThisHit) {
				return;
			}
			this.bonusAppliedThisHit = false;
			this.pendingManualShot = false;
			if (this.manaCost > 0) {
				attacker.chargeMana(this.manaCost);
			}
			onArrowHit(game, attacker, target, damage);
		};
	}

	@Override
	public final void populate(final GameObject object, final int level) {
		this.bonusDamage = object.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.manaCost = object.getFieldAsInteger(AbilityFields.MANA_COST + level, 0);
		this.castRange = object.getFieldAsFloat(AbilityFields.CAST_RANGE + level, 0);
		this.targetsAllowed = AbstractCAbilityTypeDefinition.getTargetsAllowed(object, level);
		populateArrow(object, level);
	}

	/** Reads the subclass specific level fields; everything shared is already loaded. */
	protected abstract void populateArrow(GameObject object, int level);

	/** Called once per hit that actually spent mana, after the mana was deducted. */
	protected void onArrowHit(final CSimulation game, final CUnit attacker, final AbilityTarget target,
			final float damage) {
	}

	protected final float getBonusDamage() {
		return this.bonusDamage;
	}

	protected final EnumSet<CTargetType> getTargetsAllowed() {
		return this.targetsAllowed;
	}

	public final float getCastRange() {
		return this.castRange;
	}

	/** Mana spent per empowered shot; the arrow abilities charge it on the hit, not on the order. */
	public final int getManaCost() {
		return this.manaCost;
	}

	private boolean isFiring() {
		return this.autoCastOn || this.pendingManualShot;
	}

	@Override
	public final int getBaseOrderId() {
		return this.baseOrderId;
	}

	@Override
	public final int getAutoCastOnOrderId() {
		return this.autoCastOnOrderId;
	}

	@Override
	public final int getAutoCastOffOrderId() {
		return this.autoCastOffOrderId;
	}

	@Override
	public final boolean isAutoCastOn() {
		return this.autoCastOn;
	}

	@Override
	public final boolean isToggleOn() {
		return this.autoCastOn;
	}

	@Override
	public final void setAutoCastOn(final CUnit unit, final boolean autoCastOn) {
		this.autoCastOn = autoCastOn;
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		unit.addPreDamageListener(CUnitAttackPreDamageListenerPriority.STACKING, this.bonus);
		unit.addPostDamageListener(this.charge);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		unit.removePreDamageListener(CUnitAttackPreDamageListenerPriority.STACKING, this.bonus);
		unit.removePostDamageListener(this.charge);
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit unit) {
		onRemove(game, unit);
	}

	@Override
	public void onRevive(final CSimulation game, final CUnit unit) {
		// A script that revives the unit keeps the ability on it; the listeners detached by onDeath
		// have to come back, otherwise the revived unit fires plain arrows.
		onAdd(game, unit);
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
	}

	@Override
	protected final void innerCheckCanUse(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityActivationReceiver receiver) {
		receiver.useOk();
	}

	@Override
	protected final void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		if (target.canBeTargetedBy(game, unit, this.targetsAllowed, receiver)) {
			receiver.targetOk(target);
		}
	}

	@Override
	protected final void innerCheckCanSmartTarget(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		innerCheckCanTarget(game, unit, orderId, target, receiver);
	}

	@Override
	protected final void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityPointTarget target, final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	protected final void innerCheckCanSmartTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityPointTarget target, final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	protected final void innerCheckCanTargetNoTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityTargetCheckReceiver<Void> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int orderId, final CWidget target) {
		for (final CUnitAttack attack : caster.getCurrentAttacks()) {
			if (target.canBeTargetedBy(game, caster, attack.getTargetsAllowed())) {
				// A direct order fires one empowered shot even while the toggle is off.
				this.pendingManualShot = true;
				return caster.getAttackBehavior().reset(game, this.baseOrderId, attack, target, false,
						CBehaviorAttackListener.DO_NOTHING);
			}
		}
		return caster.pollNextOrderBehavior(game);
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int orderId,
			final AbilityPointTarget point) {
		return caster.pollNextOrderBehavior(game);
	}

	@Override
	public CBehavior beginNoTarget(final CSimulation game, final CUnit caster, final int orderId) {
		return caster.pollNextOrderBehavior(game);
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int orderId, final CWidget target,
			final AbilityTargetCheckReceiver<CWidget> receiver) {
		if (orderId == this.baseOrderId) {
			innerCheckCanTarget(game, unit, orderId, target, receiver);
		}
		else {
			super.checkCanTarget(game, unit, orderId, target, receiver);
		}
	}

	@Override
	public void onCancelFromQueue(final CSimulation game, final CUnit unit, final int orderId) {
	}

	@Override
	public <T> T visit(final com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityVisitor<T> visitor) {
		return visitor.accept(this);
	}

	@Override
	public boolean isPhysical() {
		return false;
	}

	@Override
	public boolean isUniversal() {
		return false;
	}

	@Override
	public CAbilityCategory getAbilityCategory() {
		return CAbilityCategory.SPELL;
	}

	/** Convenience for subclasses that need the unit behind a target. */
	protected static CUnit unitOf(final AbilityTarget target) {
		return target == null ? null : target.visit(AbilityTargetVisitor.UNIT);
	}
}
