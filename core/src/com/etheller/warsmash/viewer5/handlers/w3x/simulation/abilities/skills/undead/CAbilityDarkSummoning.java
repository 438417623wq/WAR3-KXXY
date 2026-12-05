package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityUnitOrPointTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;

/** AUds: bring units in the selected area to the caster; the caster stays put. */
public final class CAbilityDarkSummoning extends CAbilityUnitOrPointTargetSpellBase {
    private int numberOfUnits;
    private float castingDelay;
    private boolean useTeleportClustering;
    private float areaOfEffect;
    private float sourceX, sourceY;
    private int channelEndTick;
    private boolean channeling;
    private SimulationRenderComponentModel areaEffect;

    public CAbilityDarkSummoning(final int handleId, final War3ID alias) {
        super(handleId, alias);
    }

    @Override public int getBaseOrderId() { return OrderIds.darksummoning; }

    @Override public boolean isUniversal() { return true; }

    @Override public void populateData(final GameObject object, final int level) {
        this.numberOfUnits = object.getFieldAsInteger(AbilityFields.DATA_A + level, 0);
        this.castingDelay = object.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
        this.useTeleportClustering = object.getFieldAsBoolean(AbilityFields.DATA_C + level, 0);
        this.areaOfEffect = object.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
    }

    @Override public boolean doEffect(final CSimulation game, final CUnit caster, final AbilityTarget target) {
        clearEffect();
        this.sourceX = target.getX();
        this.sourceY = target.getY();
        this.channelEndTick = game.getGameTurnTick()
                + (int) StrictMath.ceil(Math.max(0, this.castingDelay) / WarsmashConstants.SIMULATION_STEP_TIME);
        this.channeling = true;
        this.areaEffect = game.spawnSpellEffectOnPoint(this.sourceX, this.sourceY, 0, getAlias(), CEffectType.AREA_EFFECT, 0);
        game.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
        return true;
    }

    @Override public boolean doChannelTick(final CSimulation game, final CUnit caster, final AbilityTarget target) {
        if (!this.channeling) return false;
        if (game.getGameTurnTick() < this.channelEndTick) return true;
        this.channeling = false;
        if (this.numberOfUnits <= 0 || caster.isDead() || caster.isRemoved()) return false;
        final List<CUnit> candidates = new ArrayList<>();
        game.getWorldCollision().enumUnitsInRange(this.sourceX, this.sourceY, this.areaOfEffect, unit -> {
            if (unit != caster && !unit.isDead() && !unit.isRemoved() && !unit.isHidden()
                    && unit.canBeTargetedBy(game, caster, false, getTargetsAllowed(),
                            BooleanAbilityTargetCheckReceiver.<CWidget>getInstance().reset())) {
                candidates.add(unit);
            }
            return false;
        });
        // A one-unit derivative must bring the unit at the selected point, rather
        // than whichever neighbour happens to be first in the collision tree.
        candidates.sort(Comparator.comparingDouble((CUnit unit) -> {
            final double dx = unit.getX() - this.sourceX, dy = unit.getY() - this.sourceY;
            return dx * dx + dy * dy;
        }).thenComparingInt(CUnit::getHandleId));
        final float destinationX = caster.getX(), destinationY = caster.getY();
        for (int i = 0; i < Math.min(this.numberOfUnits, candidates.size()); i++) {
            final CUnit unit = candidates.get(i);
            final float offsetX = this.useTeleportClustering ? 0 : unit.getX() - this.sourceX;
            final float offsetY = this.useTeleportClustering ? 0 : unit.getY() - this.sourceY;
            game.spawnSpellEffectOnPoint(unit.getX(), unit.getY(), 0, getAlias(), CEffectType.SPECIAL, 0).remove();
            unit.setPointAndCheckUnstuck(destinationX + offsetX, destinationY + offsetY, game);
            game.spawnSpellEffectOnPoint(unit.getX(), unit.getY(), 0, getAlias(), CEffectType.TARGET, 0).remove();
        }
        return false;
    }

    @Override public void doChannelEnd(final CSimulation game, final CUnit caster, final AbilityTarget target,
            final boolean interrupted) {
        this.channeling = false;
        clearEffect();
    }

    @Override public void onRemove(final CSimulation game, final CUnit caster) {
        this.channeling = false;
        clearEffect();
    }

    @Override public void onDeath(final CSimulation game, final CUnit caster) {
        this.channeling = false;
        clearEffect();
    }

    private void clearEffect() {
        if (this.areaEffect != null) { this.areaEffect.remove(); this.areaEffect = null; }
    }

    public int getNumberOfUnits() { return this.numberOfUnits; }
    public float getCastingDelay() { return this.castingDelay; }
    public float getAreaOfEffect() { return this.areaOfEffect; }
    public boolean isUseTeleportClustering() { return this.useTeleportClustering; }
}
