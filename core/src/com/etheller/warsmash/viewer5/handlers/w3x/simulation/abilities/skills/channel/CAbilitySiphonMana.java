package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.channel;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

/** AHdr: enemy mana drain and allied mana transfer. Rates and break distance are object data. */
public final class CAbilitySiphonMana extends CAbilityTargetSpellBase {
    private float manaDrainedPerSecond;
    private float manaTransferredPerSecond;
    private float interval;
    private float breakRange;
    private War3ID lightningId;
    private final ChannelSpellClock clock = new ChannelSpellClock();
    private CUnit channelTarget;
    private boolean transferring;
    private SimulationRenderComponent lightning;

    public CAbilitySiphonMana(final int handleId, final War3ID alias) {
        super(handleId, alias);
    }

    @Override
    public void populateData(final GameObject data, final int level) {
        this.manaDrainedPerSecond = Math.max(0, data.getFieldAsFloat(AbilityFields.DATA_B + level, 0));
        this.manaTransferredPerSecond = Math.max(0, data.getFieldAsFloat(AbilityFields.DATA_E + level, 0));
        this.interval = Math.max(WarsmashConstants.SIMULATION_STEP_TIME,
                data.getFieldAsFloat(AbilityFields.DATA_C + level, 0));
        this.breakRange = Math.max(0, data.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0));
        this.lightningId = AbstractCAbilityTypeDefinition.getLightningId(data, level);
    }

    @Override
    public int getBaseOrderId() {
        return OrderIds.drain;
    }

    @Override
    protected void innerCheckCanTargetSpell(final CSimulation game, final CUnit caster, final int orderId,
            final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
        final CUnit unit = target.visit(AbilityTargetVisitor.UNIT);
        if (unit == null || unit == caster || unit.getMaximumMana() <= 0) {
            receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_MANA);
        }
        else if (unit.isUnitAlly(game.getPlayer(caster.getPlayerIndex()))
                && unit.getMana() >= unit.getMaximumMana()) {
            receiver.targetCheckFailed(CommandStringErrorKeys.ALREADY_AT_FULL_MANA);
        }
        else if (!unit.isUnitAlly(game.getPlayer(caster.getPlayerIndex())) && unit.getMana() <= 0) {
            receiver.targetCheckFailed(CommandStringErrorKeys.NOT_ENOUGH_MANA_TO_ABSORB);
        }
        else {
            receiver.targetOk(target);
        }
    }

    @Override
    public boolean doEffect(final CSimulation game, final CUnit caster, final AbilityTarget target) {
        doChannelEnd(game, caster, target, true);
        final CUnit unit = target == null ? null : target.visit(AbilityTargetVisitor.UNIT);
        if (unit == null || unit == caster || unit.getMaximumMana() <= 0
                || !caster.canReach(unit, getCastRange()) || !unit.canBeTargetedBy(game, caster, getTargetsAllowed())) {
            return false;
        }
        this.channelTarget = unit;
        this.transferring = unit.isUnitAlly(game.getPlayer(caster.getPlayerIndex()));
        this.clock.start(game, getDurationForTarget(unit), this.interval);
        if (!War3ID.NONE.equals(this.lightningId)) {
            this.lightning = game.createLightning(caster, this.lightningId, unit);
        }
        return this.clock.continues(game);
    }

    @Override
    public boolean doChannelTick(final CSimulation game, final CUnit caster, final AbilityTarget target) {
        final CUnit unit = this.channelTarget;
        if (unit == null || caster.isDead() || caster.isHidden() || caster.isRemoved() || isDisabled()
                || unit.isDead() || unit.isHidden() || unit.isRemoved()
                || !caster.canReach(unit, this.breakRange) || !unit.canBeTargetedBy(game, caster, getTargetsAllowed())
                || this.transferring != unit.isUnitAlly(game.getPlayer(caster.getPlayerIndex()))) {
            doChannelEnd(game, caster, target, true);
            return false;
        }
        final CUnit donor = this.transferring ? caster : unit;
        final CUnit recipient = this.transferring ? unit : caster;
        if (this.clock.pulse(game)) {
            final float amount = Math.min(donor.getMana(), Math.min(
                    (this.transferring ? this.manaTransferredPerSecond : this.manaDrainedPerSecond) * this.interval,
                    Math.max(0, recipient.getMaximumMana() - recipient.getMana())));
            if (amount > 0) {
                donor.setMana(Math.max(0, donor.getMana() - amount));
                recipient.restoreMana(game, amount);
            }
        }
        if (!this.clock.continues(game) || donor.getMana() <= 0
                || recipient.getMana() >= recipient.getMaximumMana()) {
            doChannelEnd(game, caster, target, false);
            return false;
        }
        return true;
    }

    @Override
    public void doChannelEnd(final CSimulation game, final CUnit caster, final AbilityTarget target,
            final boolean interrupted) {
        this.clock.stop();
        this.channelTarget = null;
        if (this.lightning != null) {
            this.lightning.remove();
            this.lightning = null;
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
}
