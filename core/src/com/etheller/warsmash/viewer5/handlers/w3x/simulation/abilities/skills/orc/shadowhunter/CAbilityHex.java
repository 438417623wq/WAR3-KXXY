package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.shadowhunter;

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
 * Shadow Hunter Hex (AOhx). Unit target, enemy organic: the target is hexed for Dur (HeroDur on
 * heroes) and cannot attack or cast spells (see {@link CBuffHex} for the model-swap gap).
 */
public final class CAbilityHex extends CAbilityTargetSpellBase {
	private War3ID buffId = War3ID.NONE;

	public CAbilityHex(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.hex;
	}

	@Override
	public void populateData(final GameObject object, final int level) {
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
		CBuffSpellSlow.replace(game, unit, new CBuffHex(game.getHandleIdAllocator().createId(), this.buffId,
				getDurationForTarget(unit)));
		return false;
	}
}
