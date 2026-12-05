package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

/** ANpi: always-on immolation, with no activation order or mana drain. */
public final class CAbilityPermanentImmolation extends CAbilityPassiveSpellBase {
	private float damagePerInterval;
	private int damageIntervalTicks;
	private int nextDamageTick;
	private War3ID buffId;
	private boolean attached;
	private SimulationRenderComponent casterEffect;

	public CAbilityPermanentImmolation(final int handleId, final War3ID alias) {
		super(handleId, War3ID.fromString("ANpi"), alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.damagePerInterval = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		// Dur is the damage interval, not a lifetime. DamageA is damage per interval.
		this.damageIntervalTicks = Math.max(1,
				(int) Math.ceil(getDuration() / WarsmashConstants.SIMULATION_STEP_TIME));
		final War3ID newBuffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
		if (!newBuffId.equals(this.buffId)) {
			removeCasterEffect();
			this.buffId = newBuffId;
		}
		getTargetsAllowed().add(CTargetType.NON_MAGIC_IMMUNE);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		this.attached = true;
		this.nextDamageTick = game.getGameTurnTick();
		if (!unit.isDead() && !unit.isHidden() && !isDisabled()) {
			ensureCasterEffect(game, unit);
		}
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		this.attached = false;
		removeCasterEffect();
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit unit) {
		removeCasterEffect();
	}

	@Override
	public void onTick(final CSimulation game, final CUnit caster) {
		if (!this.attached || isDisabled() || caster.isDead() || caster.isHidden()) {
			removeCasterEffect();
			return;
		}
		// A resurrected owner keeps its ability, but needs its persistent effect again.
		ensureCasterEffect(game, caster);
		final int currentTick = game.getGameTurnTick();
		if (currentTick < this.nextDamageTick) {
			return;
		}
		this.nextDamageTick = currentTick + this.damageIntervalTicks;
		if ((this.damagePerInterval <= 0) || (getAreaOfEffect() <= 0)) {
			return;
		}
		game.getWorldCollision().enumUnitsInRange(caster.getX(), caster.getY(), getAreaOfEffect(), target -> {
			// Damage callbacks may remove this ability or kill its owner during enumeration.
			if (!this.attached || isDisabled() || caster.isDead() || caster.isHidden()) {
				return true;
			}
			if ((target != caster) && target.canBeTargetedBy(game, caster, false, getTargetsAllowed(),
					BooleanAbilityTargetCheckReceiver.<CWidget>getInstance().reset())) {
				// Keep the owner as damage source: map death triggers use GetKillingUnit.
				target.damage(game, caster, false, true, CAttackType.SPELLS, CDamageType.FIRE,
						CWeaponSoundTypeJass.WHOKNOWS.name(), this.damagePerInterval);
				if (!War3ID.NONE.equals(this.buffId)) {
					game.createPersistentSpellEffectOnUnit(target, this.buffId, CEffectType.SPECIAL, 0).remove();
				}
			}
			return false;
		});
	}

	private void ensureCasterEffect(final CSimulation game, final CUnit caster) {
		if ((this.casterEffect == null) && !War3ID.NONE.equals(this.buffId)) {
			this.casterEffect = game.createPersistentSpellEffectOnUnit(caster, this.buffId, CEffectType.TARGET, 0);
		}
	}

	private void removeCasterEffect() {
		if (this.casterEffect != null) {
			this.casterEffect.remove();
			this.casterEffect = null;
		}
	}

	@Override
	public boolean isPhysical() {
		return false;
	}

	public float getDamagePerInterval() {
		return this.damagePerInterval;
	}

	public War3ID getBuffId() {
		return this.buffId;
	}
}
