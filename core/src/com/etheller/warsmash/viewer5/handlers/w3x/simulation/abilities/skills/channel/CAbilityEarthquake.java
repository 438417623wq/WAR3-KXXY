package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.channel;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPointTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffSlow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

/** AOeq: building-only damage; ground units receive a movement-only slow. */
public final class CAbilityEarthquake extends CAbilityPointTargetSpellBase {
    private float interval;
    private float buildingDamagePerSecond;
    private float movementSpeedReduction;
    private float areaOfEffect;
    private float finalArea;
    private War3ID slowBuffId;
    private War3ID effectId;
    private float targetX;
    private float targetY;
    private final ChannelSpellClock clock = new ChannelSpellClock();
    private final Map<CUnit, CBuffSlow> slows = new IdentityHashMap<>();
    private SimulationRenderComponent effect;

    public CAbilityEarthquake(final int handleId, final War3ID alias) {
        super(handleId, alias);
    }

    @Override
    public void populateData(final GameObject data, final int level) {
        this.interval = Math.max(WarsmashConstants.SIMULATION_STEP_TIME,
                data.getFieldAsFloat(AbilityFields.DATA_A + level, 0));
        this.buildingDamagePerSecond = Math.max(0, data.getFieldAsFloat(AbilityFields.DATA_B + level, 0));
        this.movementSpeedReduction = data.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
        this.finalArea = Math.max(0, data.getFieldAsFloat(AbilityFields.DATA_D + level, 0));
        this.areaOfEffect = Math.max(0, data.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0));
        this.slowBuffId = AbstractCAbilityTypeDefinition.getBuffId(data, level);
        this.effectId = AbstractCAbilityTypeDefinition.getEffectId(data, level);
    }

    @Override
    public int getBaseOrderId() {
        return OrderIds.earthquake;
    }

    @Override
    public boolean doEffect(final CSimulation game, final CUnit caster, final AbilityTarget target) {
        doChannelEnd(game, caster, target, true);
        if (target == null) {
            return false;
        }
        this.targetX = target.getX();
        this.targetY = target.getY();
        this.clock.start(game, getDuration(), this.interval);
        if (this.clock.continues(game) && !War3ID.NONE.equals(this.effectId)) {
            this.effect = game.spawnSpellEffectOnPoint(this.targetX, this.targetY, 0, this.effectId,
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
        final float radius = this.areaOfEffect + (this.finalArea - this.areaOfEffect) * this.clock.progress(game);
        // Remove our slow as soon as a unit leaves the area; never retain a stale buff reference.
        for (final CUnit unit : new ArrayList<>(this.slows.keySet())) {
            if (!eligible(game, caster, unit) || !unit.canReach(this.targetX, this.targetY, radius)) {
                removeSlow(game, unit);
            }
        }
        if (this.clock.pulse(game)) {
            game.getWorldCollision().enumUnitsInRange(this.targetX, this.targetY, radius, unit -> {
                if (eligible(game, caster, unit)) {
                    if (unit.isBuilding()) {
                        unit.damage(game, caster, false, true, CAttackType.SPELLS, CDamageType.UNIVERSAL,
                                CWeaponSoundTypeJass.WHOKNOWS.name(), this.buildingDamagePerSecond * this.interval);
                    }
                    else {
                        applySlow(game, unit);
                    }
                }
                return false;
            });
            game.getWorldCollision().enumDestructablesInRange(this.targetX, this.targetY, radius, destructable -> {
                if (!destructable.isDead() && destructable.canBeTargetedBy(game, caster, getTargetsAllowed())) {
                    destructable.damage(game, caster, false, true, CAttackType.SPELLS, CDamageType.UNIVERSAL,
                            CWeaponSoundTypeJass.WHOKNOWS.name(), destructable.getLife());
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

    private boolean eligible(final CSimulation game, final CUnit caster, final CUnit unit) {
        return !unit.isDead() && !unit.isHidden() && !unit.isRemoved()
                && unit.canBeTargetedBy(game, caster, false, getTargetsAllowed(),
                        BooleanAbilityTargetCheckReceiver.getInstance());
    }

    private void applySlow(final CSimulation game, final CUnit unit) {
        removeSlow(game, unit);
        // Same raw buff must refresh rather than compound its movement penalty.
        for (final CAbility ability : new ArrayList<>(unit.getAbilities())) {
            if (ability instanceof CBuffSlow && ability.getAlias().equals(this.slowBuffId)) {
                unit.remove(game, ability);
            }
        }
        final float speed = unit.getSpeed();
        final float reduction = speed <= 0 ? 0 : Math.min(this.movementSpeedReduction,
                Math.max(0, 1 - game.getGameplayConstants().getMinUnitSpeed() / speed));
        final CBuffSlow slow = new CBuffSlow(game.getHandleIdAllocator().createId(), this.slowBuffId,
                this.interval + WarsmashConstants.SIMULATION_STEP_TIME, 0, reduction);
        unit.add(game, slow);
        this.slows.put(unit, slow);
    }

    private void removeSlow(final CSimulation game, final CUnit unit) {
        final CBuffSlow slow = this.slows.remove(unit);
        if (slow != null && unit.getAbilities().contains(slow)) {
            unit.remove(game, slow);
        }
    }

    @Override
    public void doChannelEnd(final CSimulation game, final CUnit caster, final AbilityTarget target,
            final boolean interrupted) {
        this.clock.stop();
        for (final CUnit unit : new ArrayList<>(this.slows.keySet())) {
            removeSlow(game, unit);
        }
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
