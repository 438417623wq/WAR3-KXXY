package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.brewmaster;

import java.util.EnumSet;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityUnitOrPointTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffSpellSlow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedSpellDamage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityCollisionProjectileListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;

public final class CAbilityBreathOfFire extends CAbilityUnitOrPointTargetSpellBase {
	private float damage;
	private float maximumDamage;
	private float distance;
	private float startingRadius;
	private float endingRadius;
	private float damagePerSecond;
	private float projectileSpeed;
	private War3ID buffId;

	public CAbilityBreathOfFire(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.breathoffire;
	}

	@Override
	public void populateData(final GameObject object, final int level) {
		this.damage = object.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.maximumDamage = object.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.distance = object.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.endingRadius = object.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.damagePerSecond = object.getFieldAsFloat(AbilityFields.DATA_E + level, 0);
		this.startingRadius = object.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.projectileSpeed = object.getFieldAsFloat(AbilityFields.PROJECTILE_SPEED, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(object, level);
	}

	@Override
	public boolean doEffect(final CSimulation game, final CUnit caster, final AbilityTarget target) {
		if (this.distance <= 0) {
			return false;
		}
		final float originX = caster.getX();
		final float originY = caster.getY();
		final double angle = (target.getX() == originX) && (target.getY() == originY)
				? Math.toRadians(caster.getFacing())
				: Math.atan2(target.getY() - originY, target.getX() - originX);
		final float axisX = (float) Math.cos(angle);
		final float axisY = (float) Math.sin(angle);
		final float length = this.distance;
		final float startRadius = Math.max(0, this.startingRadius);
		final float endRadius = Math.max(0, this.endingRadius);
		final float hitDamage = this.damage;
		final float burnDamage = this.damagePerSecond;
		final float normalDuration = getDuration();
		final float heroDuration = getHeroDuration();
		final War3ID burnBuff = this.buffId;
		final EnumSet<CTargetType> targets = getTargetsAllowed().clone();
		final float offset = Math.min(43, length * 0.5f);
		game.createCollisionProjectile(caster, getAlias(), originX + axisX * offset, originY + axisY * offset,
				(float) angle, this.projectileSpeed > 0 ? this.projectileSpeed : 1050, false,
				new AbilityPointTarget(originX + axisX * length, originY + axisY * length), 0, 1,
				startRadius, endRadius, WarsmashConstants.SIMULATION_STEP_TIME,
				new CAbilityCollisionProjectileListener() {
					private float remainingDamage = Math.max(0, CAbilityBreathOfFire.this.maximumDamage);
					private int unitCount;
					private float damageThisPulse;

					@Override
					public void onLaunch(final CSimulation simulation, final CProjectile projectile,
							final AbilityTarget destination) {
					}

					@Override
					public void onPreHits(final CSimulation simulation, final CProjectile projectile,
							final AbilityPointTarget location) {
						this.damageThisPulse = Math.min(hitDamage,
								this.remainingDamage / Math.max(1, this.unitCount));
					}

					@Override
					public boolean canHitTarget(final CSimulation simulation, final CWidget widget) {
						final CUnit unit = widget.visit(AbilityTargetVisitor.UNIT);
						if ((unit == null) || unit.isUnitAlly(simulation.getPlayer(caster.getPlayerIndex()))
								|| !unit.canBeTargetedBy(simulation, caster, targets)) {
							return false;
						}
						final float along = (unit.getX() - originX) * axisX + (unit.getY() - originY) * axisY;
						final float width = startRadius + (endRadius - startRadius) * along / length;
						return (along >= 0) && (along <= length)
								&& unit.canReach(originX + along * axisX, originY + along * axisY, width);
					}

					@Override
					public void onHit(final CSimulation simulation, final CProjectile projectile,
							final AbilityTarget hitTarget) {
						final CUnit unit = hitTarget.visit(AbilityTargetVisitor.UNIT);
						if (unit == null) {
							return;
						}
						this.remainingDamage = Math.max(0, this.remainingDamage - this.damageThisPulse);
						unit.damage(simulation, caster, false, true, CAttackType.SPELLS, CDamageType.FIRE,
								CWeaponSoundTypeJass.WHOKNOWS.name(), this.damageThisPulse);
						if (!unit.isDead()) {
							for (final CAbility ability : unit.getAbilities()) {
								if (ability instanceof CBuffDrunkenHaze) {
									CBuffSpellSlow.replace(simulation, unit,
											new CBuffTimedSpellDamage(simulation.getHandleIdAllocator().createId(),
													burnBuff, unit.isHero() ? heroDuration : normalDuration,
													caster, burnDamage, CDamageType.FIRE));
									break;
								}
							}
						}
					}

					@Override
					public void setUnitTargets(final int units) {
						this.unitCount = units;
					}

					@Override
					public void setDestructableTargets(final int destructables) {
					}

					@Override
					public void setCurrentLocation(final AbilityPointTarget location) {
					}
				}, true);
		return false;
	}
}
