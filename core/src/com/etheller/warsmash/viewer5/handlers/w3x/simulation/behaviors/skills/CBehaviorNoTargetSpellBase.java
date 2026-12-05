package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

public class CBehaviorNoTargetSpellBase implements CBehavior {
	protected final CUnit unit;
	protected final CAbilitySpellBase ability;
	private final CSpellCastEvents castEvents;
	private int castStartTick = -1;
	private boolean doneEffect;
	private boolean effectApplied;
	private boolean channeling;

	public CBehaviorNoTargetSpellBase(final CUnit unit, final CAbilitySpellBase ability) {
		this.unit = unit;
		this.ability = ability;
		this.castEvents = new CSpellCastEvents(unit, ability);
	}

	public CBehaviorNoTargetSpellBase reset() {
		this.castStartTick = -1;
		this.doneEffect = false;
		this.effectApplied = false;
		this.channeling = false;
		this.castEvents.reset(null);
		return this;
	}

	@Override
	public CBehavior update(final CSimulation simulation) {
		if (!this.castEvents.start(simulation, this)) {
			return this.castEvents.interruptedBehavior(simulation, this);
		}
		this.unit.getUnitAnimationListener().playAnimation(false, this.ability.getCastingPrimaryTag(),
				this.ability.getCastingSecondaryTags(), 1.0f, true);
		if (this.castStartTick == -1) {
			this.castStartTick = simulation.getGameTurnTick();
		}
		final int ticksSinceCast = simulation.getGameTurnTick() - this.castStartTick;
		final int castPointTicks = (int) (this.unit.getUnitType().getCastPoint() / WarsmashConstants.SIMULATION_STEP_TIME);
		final int backswingTicks = (int) (this.unit.getUnitType().getCastBackswingPoint() / WarsmashConstants.SIMULATION_STEP_TIME);
		if ((ticksSinceCast >= castPointTicks) || (ticksSinceCast >= backswingTicks)) {
			if (!this.doneEffect) {
				if (!this.unit.chargeMana(this.ability.getManaCost())) {
					simulation.getCommandErrorListener().showInterfaceError(this.unit.getPlayerIndex(),
							CommandStringErrorKeys.NOT_ENOUGH_MANA);
					return this.unit.pollNextOrderBehavior(simulation);
				}
				this.unit.beginCooldown(simulation, this.ability.getCode(), this.ability.getCooldown());
				this.doneEffect = true;
			}
			if (!this.effectApplied) {
				if (!this.castEvents.effect(simulation, this)) {
					return this.castEvents.interruptedBehavior(simulation, this);
				}
				this.effectApplied = true;
				this.channeling = this.ability.doEffect(simulation, this.unit, null);
				if (!this.castEvents.isActive(this)) {
					checkEndChannel(simulation, true);
					return this.castEvents.interruptedBehavior(simulation, this);
				}
				if (this.channeling) {
					simulation.unitLoopSoundEffectEvent(this.unit, this.ability.getAlias());
				}
				else {
					simulation.unitSoundEffectEvent(this.unit, this.ability.getAlias());
				}
			}
			if (this.channeling) {
				final boolean keepChanneling = this.ability.doChannelTick(simulation, this.unit, null);
				if (this.channeling && !keepChanneling) {
					this.channeling = false;
					endChannel(simulation, false);
				}
			}
		}
		if (!this.castEvents.isActive(this)) {
			return this.castEvents.interruptedBehavior(simulation, this);
		}
		if ((ticksSinceCast >= backswingTicks) && !this.channeling) {
			this.castEvents.complete();
			return this.unit.pollNextOrderBehavior(simulation);
		}
		return this;
	}

	@Override
	public void begin(final CSimulation game) {
	}

	@Override
	public void end(final CSimulation game, final boolean interrupted) {
		checkEndChannel(game, true);
		this.castEvents.end(game, interrupted);
	}

	private void checkEndChannel(final CSimulation game, final boolean interrupted) {
		if (this.channeling) {
			this.channeling = false;
			endChannel(game, interrupted);
		}
	}

	private void endChannel(final CSimulation game, final boolean interrupted) {
		game.unitStopSoundEffectEvent(this.unit, this.ability.getAlias());
		this.ability.doChannelEnd(game, this.unit, null, interrupted);
	}

	@Override
	public int getHighlightOrderId() { return this.ability.getBaseOrderId(); }
	public CAbilitySpellBase getAbility() { return this.ability; }
	@Override
	public boolean interruptable() { return true; }
	@Override
	public <T> T visit(final CBehaviorVisitor<T> visitor) { return visitor.accept(this); }
	@Override
	public CBehaviorCategory getBehaviorCategory() { return CBehaviorCategory.SPELL; }
}
