package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.alchemist;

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
 * Acid Bomb (ANab): unit target, then acid splashes onto every valid enemy in {@code Area}.
 *
 * <p>
 * The primary target burns for DataD per second, splash targets for DataE per second, both for
 * {@code Dur} (heroes use {@code HeroDur}), and all of them lose DataC armor. See
 * {@link CBuffAcidBomb} for the damage type choice.
 * </p>
 */
public final class CAbilityAcidBomb extends CAbilityTargetSpellBase {
	private float area;
	private float primaryDamagePerSecond;
	private float secondaryDamagePerSecond;
	private float armorReduction;
	private float movementReduction;
	private float attackSpeedReduction;
	private War3ID buffId;

	public CAbilityAcidBomb(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.acidbomb;
	}

	@Override
	public void populateData(final GameObject object, final int level) {
		this.area = object.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.primaryDamagePerSecond = object.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.secondaryDamagePerSecond = object.getFieldAsFloat(AbilityFields.DATA_E + level, 0);
		this.armorReduction = object.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.movementReduction = ratio(object.getFieldAsFloat(AbilityFields.DATA_A + level, 0));
		this.attackSpeedReduction = ratio(object.getFieldAsFloat(AbilityFields.DATA_B + level, 0));
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(object, level);
	}

	/** DataA / DataB are percentages in some maps and ratios in others; the engine wants ratios. */
	private static float ratio(final float value) {
		return value > 1 ? value / 100f : value;
	}

	@Override
	public boolean doEffect(final CSimulation game, final CUnit caster, final AbilityTarget target) {
		final CUnit primary = target.visit(AbilityTargetVisitor.UNIT);
		final float x = target.getX();
		final float y = target.getY();
		final float primaryRate = this.primaryDamagePerSecond;
		final float secondaryRate = this.secondaryDamagePerSecond;
		final float armor = this.armorReduction;
		final float movement = this.movementReduction;
		final float attackSpeed = this.attackSpeedReduction;
		final War3ID buff = this.buffId;
		game.getWorldCollision().enumUnitsInRange(x, y, this.area, unit -> {
			if (unit.canBeTargetedBy(game, caster, getTargetsAllowed())) {
				final float rate = (unit == primary) ? primaryRate : secondaryRate;
				CBuffSpellSlow.replace(game, unit, new CBuffAcidBomb(game.getHandleIdAllocator().createId(), buff,
						getDurationForTarget(unit), caster, rate, armor, attackSpeed, movement));
			}
			return false;
		});
		if (primary != null) {
			game.createTemporarySpellEffectOnUnit(primary, getAlias(), CEffectType.TARGET);
		}
		return false;
	}
}
