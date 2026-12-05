package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.alchemist;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPointTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;

/**
 * Healing Spray (ANhs): point target, {@code DataF} waves of healing.
 *
 * <p>
 * DataA is the heal per wave, DataD the total heal cap per wave, DataC the number of units a wave
 * can touch (0 = all), DataB the delay between waves and DataF the wave count. The first wave
 * lands immediately, the rest are carried by {@link CBuffHealingSpray}.
 * </p>
 *
 * <p>
 * Who gets healed is decided by the ability's target flags. This map's data lists ground, air and
 * organic but no friend flag, i.e. the pre-1.29 behaviour where the spray also healed enemies; a
 * 1.29+ data set would add the friend flag and the same code heals allies only. Magic immune units
 * are excluded by the engine's usual NON_MAGIC_IMMUNE rule.
 * </p>
 */
public final class CAbilityHealingSpray extends CAbilityPointTargetSpellBase {
	private float area;
	private float healPerWave;
	private int maxTargets;
	private float capPerWave;
	private int waves;
	private float waveInterval;
	private War3ID buffId;

	public CAbilityHealingSpray(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.healingspray;
	}

	@Override
	public void populateData(final GameObject object, final int level) {
		this.area = object.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.healPerWave = object.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.maxTargets = object.getFieldAsInteger(AbilityFields.DATA_C + level, 0);
		this.capPerWave = object.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.waves = Math.max(1, object.getFieldAsInteger(AbilityFields.DATA_F + level, 0));
		final float interval = object.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.waveInterval = (interval > 0) ? interval : 1.0f;
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(object, level);
	}

	@Override
	public boolean doEffect(final CSimulation game, final CUnit caster, final AbilityTarget target) {
		final AbilityPointTarget point = new AbilityPointTarget(target.getX(), target.getY());
		CBuffHealingSpray.applyWave(game, caster, point, this.area, this.healPerWave, this.capPerWave,
				this.maxTargets, getTargetsAllowed());
		if (this.waves > 1) {
			caster.add(game, new CBuffHealingSpray(game.getHandleIdAllocator().createId(), this.buffId, caster,
					point, this.area, this.healPerWave, this.capPerWave, this.maxTargets, getTargetsAllowed(),
					this.waves - 1, this.waveInterval));
		}
		game.spawnTemporarySpellEffectOnPoint(point.getX(), point.getY(), 0, getAlias(), CEffectType.CASTER, 0);
		game.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		return false;
	}
}
