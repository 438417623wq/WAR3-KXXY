package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.lich;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffSpellSlow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;

public final class CAbilityFrostNova extends CAbilityTargetSpellBase {
	// Frost Nova uses the standard frost slow, not extra DataC/DataD ability fields.
	private static final float FROST_MOVEMENT_REDUCTION = 0.5f;
	private static final float FROST_ATTACK_REDUCTION = 0.25f;
	private float primaryDamage;
	private float areaDamage;
	private float area;
	private War3ID buffId;

	public CAbilityFrostNova(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.frostnova;
	}

	@Override
	public void populateData(final GameObject object, final int level) {
		this.areaDamage = object.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.primaryDamage = object.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.area = object.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(object, level);
	}

	@Override
	public boolean doEffect(final CSimulation game, final CUnit caster, final AbilityTarget target) {
		final CUnit primary = target.visit(AbilityTargetVisitor.UNIT);
		if ((primary == null) || primary.isUnitAlly(game.getPlayer(caster.getPlayerIndex()))
				|| !primary.canBeTargetedBy(game, caster, getTargetsAllowed())) {
			return false;
		}
		final float x = primary.getX();
		final float y = primary.getY();
		game.createTemporarySpellEffectOnUnit(primary, getAlias(), CEffectType.TARGET);
		// Apply the primary once, even when its collision shape is absent from range enumeration.
		hit(game, caster, primary, this.primaryDamage + this.areaDamage);
		game.getWorldCollision().enumUnitsInRange(x, y, this.area, unit -> {
			if ((unit != primary) && !unit.isUnitAlly(game.getPlayer(caster.getPlayerIndex()))
					&& unit.canBeTargetedBy(game, caster, getTargetsAllowed())) {
				hit(game, caster, unit, this.areaDamage);
			}
			return false;
		});
		return false;
	}

	private void hit(final CSimulation game, final CUnit caster, final CUnit unit, final float damage) {
		unit.damage(game, caster, false, true, CAttackType.SPELLS, CDamageType.COLD,
				CWeaponSoundTypeJass.WHOKNOWS.name(), damage);
		if (!unit.isDead()) {
			CBuffSpellSlow.replace(game, unit, new CBuffSpellSlow(game.getHandleIdAllocator().createId(),
					this.buffId, getDurationForTarget(unit), FROST_ATTACK_REDUCTION, FROST_MOVEMENT_REDUCTION));
		}
	}
}
