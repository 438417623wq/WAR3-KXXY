package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.firelord;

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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;

/**
 * Fire Lord Soul Burn (ANso). Unit target, enemy organic: DataA damage per second for Dur
 * (HeroDur on heroes), and the target is silenced for the same time.
 *
 * <p>DataB (1) and DataC (0.5) are not consumed: the engine has no verified meaning for them in
 * this ability and the map data never varies them.
 */
public final class CAbilitySoulBurn extends CAbilityTargetSpellBase {
	private War3ID buffId = War3ID.NONE;
	private float damagePerSecond;

	public CAbilitySoulBurn(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.soulburn;
	}

	@Override
	public void populateData(final GameObject object, final int level) {
		this.damagePerSecond = object.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(object, level);
	}

	@Override
	public boolean doEffect(final CSimulation game, final CUnit caster, final AbilityTarget target) {
		final CUnit unit = target.visit(AbilityTargetVisitor.UNIT);
		if ((unit == null) || unit.isDead() || unit.isUnitAlly(game.getPlayer(caster.getPlayerIndex()))
				|| !unit.canBeTargetedBy(game, caster, getTargetsAllowed())) {
			return false;
		}
		game.createTemporarySpellEffectOnUnit(unit, getAlias(), CEffectType.TARGET);
		CBuffSpellSlow.replace(game, unit, new CBuffSoulBurn(game.getHandleIdAllocator().createId(), this.buffId,
				getDurationForTarget(unit), caster, this.damagePerSecond));
		return false;
	}
}
