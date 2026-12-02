package com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;

public class CTimerSleepAction extends CTimer {
	private final JassThread sleepingThread;

	public CTimerSleepAction(final JassThread sleepingThread) {
		this.sleepingThread = sleepingThread;
	}

	public JassThread getSleepingThreadForDiagnostics() {
		return this.sleepingThread;
	}

	@Override
	public void start(final CSimulation simulation) {
		super.start(simulation);
		if (com.etheller.interpreter.ast.debug.JassDiagnostics.ENABLED) {
			System.out.println("[War3JassSleep] WAIT tick=" + simulation.getGameTurnTick()
					+ " fireTick=" + getEngineFireTick() + " seconds=" + getTimeoutTime()
					+ " thread=" + com.etheller.interpreter.ast.debug.JassDiagnostics.threadId(this.sleepingThread)
					+ " function=" + com.etheller.interpreter.ast.debug.JassDiagnostics.function(this.sleepingThread));
		}
	}

	@Override
	public void onFire(final CSimulation simulation) {
		if (com.etheller.interpreter.ast.debug.JassDiagnostics.ENABLED) {
			System.out.println("[War3JassSleep] WAKE tick=" + simulation.getGameTurnTick()
					+ " scheduled=" + getEngineFireTick()
					+ " thread=" + com.etheller.interpreter.ast.debug.JassDiagnostics.threadId(this.sleepingThread));
		}
		this.sleepingThread.setSleeping(false);
	}

}
