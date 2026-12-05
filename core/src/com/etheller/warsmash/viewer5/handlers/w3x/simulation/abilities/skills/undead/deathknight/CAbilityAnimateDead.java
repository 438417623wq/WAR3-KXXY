package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.deathknight;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

/** AUan: corpses become controllable, temporary units rather than permanent revivals. */
public final class CAbilityAnimateDead extends CAbilityNoTargetSpellBase {
	private int numberOfCorpsesRaised;
	private boolean raisedUnitsAreInvulnerable;
	private float areaOfEffect;
	private War3ID buffId;

	public CAbilityAnimateDead(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.animatedead;
	}

	@Override
	public void populateData(final GameObject object, final int level) {
		this.numberOfCorpsesRaised = Math.max(0, object.getFieldAsInteger(AbilityFields.DATA_A + level, 0));
		this.raisedUnitsAreInvulnerable = object.getFieldAsInteger(AbilityFields.DATA_B + level, 0) != 0;
		this.areaOfEffect = object.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(object, level);
	}

	private List<CUnit> findCorpses(final CSimulation game, final CUnit caster) {
		final List<CUnit> corpses = new ArrayList<>();
		if (this.numberOfCorpsesRaised == 0) {
			return corpses;
		}
		game.getWorldCollision().enumCorpsesInRange(caster.getX(), caster.getY(), this.areaOfEffect, corpse -> {
			if (!corpse.isRemoved() && !corpse.isHidden() && corpse.isDead() && !corpse.isHero()
					&& !corpse.isBuilding() && corpse.canBeTargetedBy(game, caster, getTargetsAllowed())
					&& !corpses.contains(corpse)) {
				corpses.add(corpse);
			}
			return corpses.size() >= this.numberOfCorpsesRaised;
		});
		return corpses;
	}

	@Override
	protected void innerCheckCanUseSpell(final CSimulation game, final CUnit caster, final int orderId,
			final AbilityActivationReceiver receiver) {
		if (findCorpses(game, caster).isEmpty()) {
			receiver.activationCheckFailed(CommandStringErrorKeys.THERE_ARE_NO_USABLE_CORPSES_NEARBY);
		}
		else {
			receiver.useOk();
		}
	}

	@Override
	public boolean doEffect(final CSimulation game, final CUnit caster, final AbilityTarget target) {
		// Collect first: resurrect moves units between collision indices.
		for (final CUnit corpse : findCorpses(game, caster)) {
			corpse.setPlayerIndex(game, caster.getPlayerIndex(), true);
			corpse.resurrect(game);
			corpse.add(game, new CBuffAnimateDead(game.getHandleIdAllocator().createId(), this.buffId,
					getDuration(), this.raisedUnitsAreInvulnerable));
		}
		game.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		return false;
	}

	public int getNumberOfCorpsesRaised() {
		return this.numberOfCorpsesRaised;
	}

	public boolean isRaisedUnitsAreInvulnerable() {
		return this.raisedUnitsAreInvulnerable;
	}

	public float getAreaOfEffect() {
		return this.areaOfEffect;
	}

	public War3ID getBuffId() {
		return this.buffId;
	}
}
