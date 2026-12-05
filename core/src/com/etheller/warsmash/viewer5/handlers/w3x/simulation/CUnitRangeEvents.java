package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.trigger.RemovableTriggerEvent;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** Spatially bounded, edge-triggered unit range registrations for one simulation. */
public final class CUnitRangeEvents {
	private final CSimulation simulation;
	private final List<RangeEvent> events = new ArrayList<>();
	private CTimer timer;

	public CUnitRangeEvents(final CSimulation simulation) {
		this.simulation = simulation;
	}

	public RemovableTriggerEvent register(final GlobalScope globalScope, final Trigger trigger, final CUnit center,
			final float radius, final TriggerBooleanExpression filter) {
		if ((trigger == null) || (center == null) || center.isRemoved() || !Float.isFinite(radius) || (radius < 0)) {
			return null;
		}
		final RangeEvent event = new RangeEvent(globalScope, trigger, center, radius, filter);
		// Existing occupants have not entered the newly registered range.
		event.collect(event.inside);
		this.events.add(event);
		if (this.timer == null) {
			this.timer = new CTimer() {
				@Override
				public void onFire(final CSimulation game) {
					if (CUnitRangeEvents.this.timer != this) {
						return;
					}
					// Actions may register/destroy triggers or remove the center unit.
					for (final RangeEvent current : new ArrayList<>(CUnitRangeEvents.this.events)) {
						current.update();
					}
					if (CUnitRangeEvents.this.timer == this) {
						start(game);
					}
				}
			};
			this.timer.setTimeoutTime(WarsmashConstants.SIMULATION_STEP_TIME);
			this.timer.start(this.simulation);
		}
		return event;
	}

	public void unitRemoved(final CUnit unit) {
		for (final RangeEvent event : new ArrayList<>(this.events)) {
			if (event.center == unit) {
				event.trigger.removeEvent(event);
			}
			else {
				event.inside.remove(unit);
				event.nextInside.remove(unit);
			}
		}
	}

	public void clear() {
		for (final RangeEvent event : new ArrayList<>(this.events)) {
			event.trigger.removeEvent(event);
		}
	}

	private final class RangeEvent extends RemovableTriggerEvent {
		private final GlobalScope globalScope;
		private final Trigger trigger;
		private final CUnit center;
		private final float radius;
		private final double radiusSquared;
		private final TriggerBooleanExpression filter;
		private final Rectangle bounds = new Rectangle();
		private Set<CUnit> inside = new LinkedHashSet<>();
		private Set<CUnit> nextInside = new LinkedHashSet<>();
		private boolean active = true;

		private RangeEvent(final GlobalScope globalScope, final Trigger trigger, final CUnit center, final float radius,
				final TriggerBooleanExpression filter) {
			super(trigger);
			this.globalScope = globalScope;
			this.trigger = trigger;
			this.center = center;
			this.radius = radius;
			this.radiusSquared = (double) radius * radius;
			this.filter = filter;
		}

		private boolean centerAvailable() {
			return !this.center.isRemoved() && !this.center.isHidden() && !this.center.isDead();
		}

		private boolean contains(final CUnit unit) {
			if ((unit == this.center) || unit.isRemoved() || unit.isHidden() || unit.isDead()) {
				return false;
			}
			final double dx = (double) unit.getX() - this.center.getX();
			final double dy = (double) unit.getY() - this.center.getY();
			return ((dx * dx) + (dy * dy)) <= this.radiusSquared;
		}

		private void collect(final Set<CUnit> result) {
			if (!centerAvailable()) {
				return;
			}
			// Use the enumerable tree, which includes units with pathing switched off.
			final float extent = Math.max(0.001f, this.radius);
			this.bounds.set(this.center.getX() - extent, this.center.getY() - extent, extent * 2, extent * 2);
			CUnitRangeEvents.this.simulation.getWorldCollision().enumUnitsInRect(this.bounds, unit -> {
				if (contains(unit)) {
					result.add(unit);
				}
				return false;
			});
		}

		private void update() {
			if (!this.active) {
				return;
			}
			this.nextInside.clear();
			collect(this.nextInside);
			final List<CUnit> entering = new ArrayList<>();
			for (final CUnit unit : this.nextInside) {
				if (!this.inside.contains(unit)) {
					entering.add(unit);
				}
			}
			final Set<CUnit> previous = this.inside;
			this.inside = this.nextInside;
			this.nextInside = previous;
			this.nextInside.clear();
			// Finish the quadtree traversal and record membership before running JASS.
			// A rejected filter/disabled trigger must not retry every tick while inside.
			for (final CUnit unit : entering) {
				if (canFire(unit)) {
					final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope.unitTriggerScope(
							JassGameEventsWar3.EVENT_UNIT_TARGET_IN_RANGE, this.trigger, unit);
					if ((this.filter == null) || this.filter.evaluate(this.globalScope,
							CommonTriggerExecutionScope.filterScope(scope, unit))) {
						if (canFire(unit) && this.trigger.evaluate(this.globalScope, scope) && canFire(unit)) {
							this.trigger.execute(this.globalScope, scope);
						}
					}
				}
			}
		}

		private boolean canFire(final CUnit unit) {
			return this.active && this.trigger.isEnabled() && centerAvailable() && contains(unit);
		}

		@Override
		public void remove() {
			if (!this.active) {
				return;
			}
			this.active = false;
			this.inside.clear();
			this.nextInside.clear();
			CUnitRangeEvents.this.events.remove(this);
			if (CUnitRangeEvents.this.events.isEmpty() && (CUnitRangeEvents.this.timer != null)) {
				CUnitRangeEvents.this.simulation.unregisterTimer(CUnitRangeEvents.this.timer);
				CUnitRangeEvents.this.timer = null;
			}
		}
	}
}
