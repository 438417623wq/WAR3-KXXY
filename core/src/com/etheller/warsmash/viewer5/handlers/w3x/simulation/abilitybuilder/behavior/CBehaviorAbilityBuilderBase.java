package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior;

import java.util.Map;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CAbstractRangedBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.CSpellCastEvents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

public class CBehaviorAbilityBuilderBase extends CAbstractRangedBehavior implements ABBehavior {
	private Map<String, Object> localStore;
	private AbilityBuilderActiveAbility ability;
	private ABAbilityTargetStillTargetableVisitor preCastTargetableVisitor;
	
	private int castStartTick = -1;
	private final CSpellCastEvents castEvents;
	private int castBehaviorNotifyTick = 0;
	private boolean doneEffect = false;
	private boolean channeling = false;
	private boolean preventReInterrupt = false;
	
	private int castId = 0;
	private int orderId;
	
	private boolean instant = false;
	private CBehaviorCategory behaviorCategory = null;

	public CBehaviorAbilityBuilderBase(final CUnit unit,
			final Map<String, Object> localStore, AbilityBuilderActiveAbility ability) {
		super(unit);
		this.localStore = localStore;
		this.ability = ability;
		this.castEvents = new CSpellCastEvents(unit, ability);
		this.preCastTargetableVisitor = new ABAbilityTargetStillTargetableVisitor();
		
	}
	
	public void setInstant(boolean instant) {
		this.instant = instant;
	}
	
	public void setBehaviorCategory(CBehaviorCategory behaviorCategory) {
		this.behaviorCategory = behaviorCategory;
	}

	public CBehavior reset(final CSimulation game, final CWidget target) {
		this.doneEffect = false;
		this.channeling = false;
		this.castEvents.reset(target);
		this.castStartTick = -1;
		this.localStore.put(ABLocalStoreKeys.CHANNELING, false);
		this.orderId = this.ability.getBaseOrderId();
		this.preventReInterrupt = false;
		return innerReset(game, target, false);
	}

	public CBehavior reset(final CSimulation game, final CWidget target, int orderId) {
		this.doneEffect = false;
		this.channeling = false;
		this.castEvents.reset(target);
		this.castStartTick = -1;
		this.localStore.put(ABLocalStoreKeys.CHANNELING, false);
		this.orderId = orderId;
		this.preventReInterrupt = false;
		return innerReset(game, target, false);
	}

	public CBehavior reset(final CSimulation game, final AbilityPointTarget target) {
		this.doneEffect = false;
		this.channeling = false;
		this.castEvents.reset(target);
		this.castStartTick = -1;
		this.localStore.put(ABLocalStoreKeys.CHANNELING, false);
		this.orderId = this.ability.getBaseOrderId();
		this.preventReInterrupt = false;
		return innerReset(game, target, false);
	}

	public CBehavior reset(final CSimulation game, final AbilityPointTarget target, int orderId) {
		this.doneEffect = false;
		this.channeling = false;
		this.castEvents.reset(target);
		this.castStartTick = -1;
		this.localStore.put(ABLocalStoreKeys.CHANNELING, false);
		this.orderId = orderId;
		this.preventReInterrupt = false;
		return innerReset(game, target, false);
	}

	public ABBehavior reset() {
		return null;
	}

	public ABBehavior reset(int orderId) {
		return null;
	}

	@Override
	public CBehavior update(final CSimulation game, boolean withinFacingWindow) {
		if (!this.castEvents.start(game, this)) {
			return this.castEvents.interruptedBehavior(game, this);
		}
		if (this.castStartTick == -1) {
			this.castStartTick = game.getGameTurnTick();
			this.castBehaviorNotifyTick = (int) (this.castStartTick + 0.5/WarsmashConstants.SIMULATION_STEP_TIME);
			
			if (!this.target.visit(this.preCastTargetableVisitor.reset(game, this.unit, ability, false, orderId))) {
				return this.unit.pollNextOrderBehavior(game);
			}
			
			if (!this.unit.chargeMana(this.ability.getChargedManaCost())) {
				game.getCommandErrorListener().showInterfaceError(this.unit.getPlayerIndex(),
						CommandStringErrorKeys.NOT_ENOUGH_MANA);
				return this.unit.pollNextOrderBehavior(game);
			}
			this.ability.startCooldown(game, this.unit);
			
			this.ability.runBeginCastingActions(game, unit, orderId);
			if (!this.castEvents.isActive(this)) {
				return this.castEvents.interruptedBehavior(game, this);
			}

			CBehavior newBehavior = (CBehavior) localStore.get(ABLocalStoreKeys.NEWBEHAVIOR);
			if (newBehavior != null) {
				cleanupInputs();
				localStore.remove(ABLocalStoreKeys.NEWBEHAVIOR);
				return newBehavior;
			}
			if (!instant) {
				this.unit.getUnitAnimationListener().playAnimation(false, this.ability.getCastingPrimaryTag(),
						this.ability.getCastingSecondaryTags(), 1.0f, true);
			}
			this.channeling = (boolean) localStore.get(ABLocalStoreKeys.CHANNELING);
		}
		

		if (instant) {
			CBehavior beh = tryDoEffect(game);
			if (beh != null) {
				return beh;
			}
			CBehavior newBehavior = (CBehavior) localStore.get(ABLocalStoreKeys.NEWBEHAVIOR);
			if (newBehavior != null) {
				cleanupInputs();
				localStore.remove(ABLocalStoreKeys.NEWBEHAVIOR);
				return newBehavior;
			}
			
			if (!this.channeling) {
				this.castEvents.complete();
				cleanupInputs();
				return this.unit.pollNextOrderBehavior(game);
			}
		} else {
			final int ticksSinceCast = game.getGameTurnTick() - this.castStartTick;
			final int castPointTicks = (int) (this.unit.getUnitType().getCastPoint()
					/ WarsmashConstants.SIMULATION_STEP_TIME);
			final int backswingTicks = (int) (this.unit.getUnitType().getCastBackswingPoint()
					/ WarsmashConstants.SIMULATION_STEP_TIME);
			if ((ticksSinceCast >= castPointTicks) || (ticksSinceCast >= backswingTicks)) {
				CBehavior beh = tryDoEffect(game);
				if (beh != null) {
					return beh;
				}
				CBehavior newBehavior = (CBehavior) localStore.get(ABLocalStoreKeys.NEWBEHAVIOR);
				if (newBehavior != null) {
					cleanupInputs();
					localStore.remove(ABLocalStoreKeys.NEWBEHAVIOR);
					return newBehavior;
				}
			}
			if ((ticksSinceCast >= backswingTicks) && !this.channeling) {
				this.castEvents.complete();
				cleanupInputs();
				return this.unit.pollNextOrderBehavior(game);
			}
		}
		return this;
	}
	
	private void cleanupInputs() {
		this.localStore.remove(ABLocalStoreKeys.ABILITYTARGETEDUNIT + castId);
		this.localStore.remove(ABLocalStoreKeys.ABILITYTARGETEDDESTRUCTABLE + castId);
		this.localStore.remove(ABLocalStoreKeys.ABILITYTARGETEDITEM + castId);
		this.localStore.remove(ABLocalStoreKeys.ABILITYTARGETEDLOCATION + castId);
	}
	
	private CBehavior tryDoEffect(CSimulation game) {
		if (!this.doneEffect) {
			if (!this.castEvents.effect(game, this)) {
				return this.castEvents.interruptedBehavior(game, this);
			}
			this.doneEffect = true;
			if (this.channeling) {
				game.unitLoopSoundEffectEvent(this.unit, this.ability.getAlias());
			}
			else {
				game.unitSoundEffectEvent(this.unit, this.ability.getAlias());
			}
			this.ability.runEndCastingActions(game, unit, orderId);
			this.channeling = (boolean) localStore.get(ABLocalStoreKeys.CHANNELING);
		}
		if (!this.castEvents.isActive(this)) {
			checkEndChannel(game, true);
			return this.castEvents.interruptedBehavior(game, this);
		}
		if (this.channeling) {
			final boolean keepChanneling = this.doChannelTick(game, this.unit, this.target);
			if (this.channeling && !keepChanneling) {
				this.channeling = false;
				endChannel(game, false);
			}
		}
		if (!this.castEvents.isActive(this)) {
			return this.castEvents.interruptedBehavior(game, this);
		}
		return null;
	}

	@Override
	public void begin(final CSimulation game) {
	}

	public boolean doChannelTick(CSimulation game, CUnit caster, AbilityTarget target) {
		this.ability.runChannelTickActions(game, caster, orderId);
		return (boolean) localStore.get(ABLocalStoreKeys.CHANNELING);
	}

	@Override
	public void end(final CSimulation game, boolean interrupted) {
		checkEndChannel(game, true);
		cleanupInputs();
		this.castEvents.end(game, interrupted);
	}

	private void checkEndChannel(final CSimulation game, final boolean interrupted) {
		if (this.channeling) {
			this.channeling = false;
			this.localStore.put(ABLocalStoreKeys.CHANNELING, false);
			endChannel(game, interrupted);
		}
	}

	private void endChannel(CSimulation game, boolean interrupted) {
		this.localStore.put(ABLocalStoreKeys.INTERRUPTED, interrupted);
		game.unitStopSoundEffectEvent(this.unit, this.ability.getAlias());
		this.ability.runEndChannelActions(game, unit, orderId);
		cleanupInputs();
	}

	@Override
	public int getHighlightOrderId() {
		return this.ability.getBaseOrderId();
	}

	@Override
	public boolean isWithinRange(CSimulation simulation) {
		return this.unit.canReach(this.target, this.ability.getCastRange());
	}

	@Override
	public void endMove(CSimulation game, boolean interrupted) {
		if (interrupted && !preventReInterrupt) {
			preventReInterrupt = true;
			this.ability.runCancelPreCastActions(game, unit, orderId);
			end(game, true);
		}
	}

	@Override
	protected CBehavior updateOnInvalidTarget(CSimulation simulation) {
		return this.unit.pollNextOrderBehavior(simulation);
	}

	@Override
	protected boolean checkTargetStillValid(CSimulation simulation) {
		return this.doneEffect || this.target.visit(this.preCastTargetableVisitor.reset(simulation, this.unit, this.ability, this.channeling, orderId));
	}

	@Override
	protected void resetBeforeMoving(CSimulation simulation) {
		this.castStartTick = -1;
	}
	
	public void setCastId(int castId) {
		this.castId = castId;
	}

	@Override
	public boolean interruptable() {
		return true;
	}

	@Override
	public CBehaviorCategory getBehaviorCategory() {
		if (this.behaviorCategory != null) {
			return this.behaviorCategory ;
		}
		return CBehaviorCategory.SPELL;
	}

	@Override
	public CAbility getAbility() {
		return ability;
	}

}
