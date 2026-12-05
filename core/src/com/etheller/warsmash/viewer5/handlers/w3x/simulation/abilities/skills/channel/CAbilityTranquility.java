package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.channel;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

/** AEtq: each pulse heals eligible units around the channeling Keeper. */
public final class CAbilityTranquility extends CAbilityNoTargetSpellBase {
    private float healing;
    private float interval;
    private float buildingReduction;
    private float areaOfEffect;
    private War3ID effectId;
    private final ChannelSpellClock clock = new ChannelSpellClock();
    private SimulationRenderComponent effect;

    public CAbilityTranquility(final int handleId, final War3ID alias) {
        super(handleId, alias);
    }

    @Override
    public void populateData(final GameObject data, final int level) {
        this.healing = Math.max(0, data.getFieldAsFloat(AbilityFields.DATA_A + level, 0));
        this.interval = Math.max(WarsmashConstants.SIMULATION_STEP_TIME,
                data.getFieldAsFloat(AbilityFields.DATA_B + level, 0));
        this.buildingReduction = Math.max(0, data.getFieldAsFloat(AbilityFields.DATA_C + level, 0));
        this.areaOfEffect = Math.max(0, data.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0));
        this.effectId = AbstractCAbilityTypeDefinition.getEffectId(data, level);
    }

    @Override
    public int getBaseOrderId() {
        return OrderIds.tranquility;
    }

    @Override
    public boolean doEffect(final CSimulation game, final CUnit caster, final AbilityTarget target) {
        doChannelEnd(game, caster, target, true);
        this.clock.start(game, getDuration(), this.interval);
        if (this.clock.continues(game) && !War3ID.NONE.equals(this.effectId)) {
            this.effect = game.spawnSpellEffectOnPoint(caster.getX(), caster.getY(), 0, this.effectId,
                    CEffectType.EFFECT, 0);
        }
        return this.clock.continues(game);
    }

    @Override
    public boolean doChannelTick(final CSimulation game, final CUnit caster, final AbilityTarget target) {
        if (caster.isDead() || caster.isHidden() || caster.isRemoved() || isDisabled()) {
            doChannelEnd(game, caster, target, true);
            return false;
        }
        if (this.clock.pulse(game)) {
            game.getWorldCollision().enumUnitsInRange(caster.getX(), caster.getY(), this.areaOfEffect, unit -> {
                if (!unit.isDead() && !unit.isHidden() && !unit.isRemoved()
                        && unit.canBeTargetedBy(game, caster, false, getTargetsAllowed(),
                                BooleanAbilityTargetCheckReceiver.getInstance())) {
                    unit.heal(game, this.healing * (unit.isBuilding() ? this.buildingReduction : 1));
                }
                return false;
            });
        }
        if (!this.clock.continues(game)) {
            doChannelEnd(game, caster, target, false);
            return false;
        }
        return true;
    }

    @Override
    public void doChannelEnd(final CSimulation game, final CUnit caster, final AbilityTarget target,
            final boolean interrupted) {
        this.clock.stop();
        if (this.effect != null) {
            this.effect.remove();
            this.effect = null;
        }
    }

    @Override
    public void onRemove(final CSimulation game, final CUnit caster) {
        doChannelEnd(game, caster, null, true);
    }

    @Override
    public void onDeath(final CSimulation game, final CUnit caster) {
        doChannelEnd(game, caster, null, true);
    }

    @Override
    public float getUIAreaOfEffect() {
        return this.areaOfEffect;
    }
}
