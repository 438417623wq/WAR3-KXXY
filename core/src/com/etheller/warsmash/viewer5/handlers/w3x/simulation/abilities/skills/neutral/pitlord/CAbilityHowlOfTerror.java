package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.pitlord;

import java.util.ArrayList;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;

/**
 * Howl of Terror (ANht): no target, every enemy in {@code Area} deals {@code DataA} less damage.
 *
 * <p>
 * DataA is the damage reduction ratio (0.3 / 0.4 / 0.5 for 30 / 40 / 50 percent), {@code Dur} /
 * {@code HeroDur} is the debuff length, and {@code BuffID} is BNht. The original also reduces
 * attack speed and movement speed only when the map's data says so (DataB / DataC are 0 here), and
 * this map does not use those fields, so only the damage component is wired.
 * </p>
 */
public final class CAbilityHowlOfTerror extends CAbilityNoTargetSpellBase {
	private float area;
	private float damageReduction;
	private War3ID buffId;

	public CAbilityHowlOfTerror(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.howlofterror;
	}

	@Override
	public void populateData(final GameObject object, final int level) {
		this.area = object.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.damageReduction = object.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(object, level);
	}

	@Override
	public boolean doEffect(final CSimulation game, final CUnit caster, final AbilityTarget target) {
		final float reduction = this.damageReduction;
		final War3ID buff = this.buffId;
		game.getWorldCollision().enumUnitsInRange(caster.getX(), caster.getY(), this.area, unit -> {
			if (!unit.isUnitAlly(game.getPlayer(caster.getPlayerIndex()))
					&& unit.canBeTargetedBy(game, caster, getTargetsAllowed())) {
				replace(game, unit, new CBuffHowlOfTerror(game.getHandleIdAllocator().createId(), buff,
						getDurationForTarget(unit), reduction));
			}
			return false;
		});
		game.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		return false;
	}

	/** One Howl per target: recasting refreshes the duration instead of stacking multipliers. */
	private static void replace(final CSimulation game, final CUnit unit, final CBuffHowlOfTerror buff) {
		for (final CAbility existing : new ArrayList<>(unit.getAbilities())) {
			if ((existing.getClass() == buff.getClass()) && existing.getAlias().equals(buff.getAlias())) {
				unit.remove(game, existing);
			}
		}
		unit.add(game, buff);
	}
}
