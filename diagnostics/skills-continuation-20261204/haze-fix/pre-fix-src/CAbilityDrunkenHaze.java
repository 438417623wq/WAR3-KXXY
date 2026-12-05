package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.brewmaster;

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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Copy of the pre-fix implementation, kept only to reproduce the rejected point order. */
public final class CAbilityDrunkenHaze extends CAbilityTargetSpellBase {
	private float area;
	private float missChance;
	private float movementReduction;
	private float attackReduction;
	private War3ID buffId;

	public CAbilityDrunkenHaze(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.drunkenhaze;
	}

	@Override
	public void populateData(final GameObject object, final int level) {
		this.area = object.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.missChance = object.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.movementReduction = object.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.attackReduction = object.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(object, level);
	}

	@Override
	public boolean doEffect(final CSimulation game, final CUnit caster, final AbilityTarget target) {
		final CUnit primary = target.visit(AbilityTargetVisitor.UNIT);
		if ((primary == null) || !primary.canBeTargetedBy(game, caster, getTargetsAllowed())) {
			return false;
		}
		apply(game, caster, primary);
		game.getWorldCollision().enumUnitsInRange(primary.getX(), primary.getY(), this.area, unit -> {
			if (unit != primary) {
				apply(game, caster, unit);
			}
			return false;
		});
		return false;
	}

	private void apply(final CSimulation game, final CUnit caster, final CUnit unit) {
		if (!unit.isUnitAlly(game.getPlayer(caster.getPlayerIndex()))
				&& unit.canBeTargetedBy(game, caster, getTargetsAllowed())) {
			CBuffSpellSlow.replace(game, unit, new CBuffDrunkenHaze(game.getHandleIdAllocator().createId(),
					this.buffId, getDurationForTarget(unit), this.missChance, this.movementReduction,
					this.attackReduction));
		}
	}
}
