package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.channel;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;

/** Simulation-time pulse schedule owned by one cast, never an independently running timer. */
final class ChannelSpellClock {
    private int startTick;
    private int endTick;
    private int nextTick;
    private int intervalTicks;
    private boolean active;

    void start(final CSimulation game, final float duration, final float interval) {
        this.startTick = game.getGameTurnTick();
        this.endTick = this.startTick + Math.max(0,
                (int) StrictMath.ceil(duration / WarsmashConstants.SIMULATION_STEP_TIME));
        this.intervalTicks = Math.max(1,
                (int) StrictMath.ceil(interval / WarsmashConstants.SIMULATION_STEP_TIME));
        this.nextTick = this.startTick + this.intervalTicks;
        this.active = duration > 0;
    }

    boolean pulse(final CSimulation game) {
        final int tick = game.getGameTurnTick();
        if (!this.active || tick > this.endTick || tick < this.nextTick) {
            return false;
        }
        this.nextTick = tick + this.intervalTicks;
        return true;
    }

    boolean continues(final CSimulation game) {
        return this.active && game.getGameTurnTick() < this.endTick;
    }

    float progress(final CSimulation game) {
        return this.endTick == this.startTick ? 1 : Math.min(1,
                (float) (game.getGameTurnTick() - this.startTick) / (this.endTick - this.startTick));
    }

    void stop() {
        this.active = false;
    }
}
