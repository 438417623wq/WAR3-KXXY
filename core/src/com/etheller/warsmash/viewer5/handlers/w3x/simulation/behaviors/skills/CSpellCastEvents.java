package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** One cast's event state, independent of whether its effect happens to channel. */
public final class CSpellCastEvents {
	private final CUnit unit;
	private final CAbility ability;
	private AbilityTarget target;
	private boolean started;
	private boolean cast;
	private boolean effect;
	private boolean completed;
	private boolean ended;

	public CSpellCastEvents(final CUnit unit, final CAbility ability) {
		this.unit = unit;
		this.ability = ability;
	}

	public void reset(final AbilityTarget target) {
		this.target = target;
		this.started = false;
		this.cast = false;
		this.effect = false;
		this.completed = false;
		this.ended = false;
	}

	public boolean start(final CSimulation game, final CBehavior behavior) {
		if (!isActive(behavior)) {
			return false;
		}
		if (!this.started) {
			this.started = true; // Set before callbacks: a stop can reenter end().
			this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL, this.ability, this.target);
		}
		if (!isActive(behavior) || this.unit.isPaused()) {
			return false;
		}
		if (!this.cast) {
			this.cast = true;
			this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, this.ability, this.target);
		}
		return isActive(behavior) && !this.unit.isPaused();
	}

	public boolean effect(final CSimulation game, final CBehavior behavior) {
		if (!isActive(behavior)) {
			return false;
		}
		if (!this.effect) {
			this.effect = true;
			this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, this.ability, this.target);
		}
		return isActive(behavior) && !this.unit.isPaused();
	}

	public boolean isActive(final CBehavior behavior) {
		return !this.ended && (this.unit.getCurrentBehavior() == behavior) && !this.unit.isDead()
				&& !this.unit.isRemoved() && this.unit.getAbilities().contains(this.ability);
	}

	public CBehavior interruptedBehavior(final CSimulation game, final CBehavior behavior) {
		if (this.unit.getCurrentBehavior() != behavior) {
			return this.unit.getCurrentBehavior();
		}
		if (!isActive(behavior)) {
			return this.unit.pollNextOrderBehavior(game);
		}
		return behavior; // A paused trigger resumes this phase without firing it twice.
	}

	public void complete() {
		this.completed = this.effect;
	}

	public void end(final CSimulation game, final boolean interrupted) {
		if (!this.started || this.ended) {
			return;
		}
		this.ended = true;
		// Target responses are only defined during CHANNEL/CAST/EFFECT in Warcraft III.
		if (this.completed && !interrupted) {
			this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, this.ability, null);
		}
		this.unit.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, this.ability, null);
	}
}
