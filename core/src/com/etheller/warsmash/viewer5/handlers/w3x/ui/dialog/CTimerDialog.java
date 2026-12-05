package com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog;

import com.badlogic.gdx.graphics.Color;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

public class CTimerDialog {
	private final CTimer timer;
	private final UIFrame timerDialogFrame;
	private final StringFrame valueFrame;
	private final StringFrame titleFrame;
	private boolean destroyed;
	private float speed = 1f;
	private Float realTimeRemaining;
	private int realTimeStartTick;

	public CTimerDialog(final CTimer timer, final UIFrame timerDialogFrame, final StringFrame valueFrame,
			final StringFrame titleFrame) {
		this.timer = timer;
		this.timerDialogFrame = timerDialogFrame;
		this.valueFrame = valueFrame;
		this.titleFrame = titleFrame;
	}

	public void setTitle(final GameUI rootFrame, final String title) {
		if (!this.destroyed) {
			rootFrame.setText(this.titleFrame, title);
		}
	}

	public void setValue(final GameUI rootFrame, final String value) {
		if (!this.destroyed) {
			rootFrame.setText(this.valueFrame, value);
		}
	}

	public UIFrame getFrame() {
		return this.timerDialogFrame;
	}

	public String getTitle() {
		return this.titleFrame.getText();
	}

	public String getValue() {
		return this.valueFrame.getText();
	}

	public void destroy() {
		this.timerDialogFrame.setVisible(false);
		this.destroyed = true;
	}

	public boolean isDestroyed() {
		return this.destroyed;
	}

	public void setVisible(final boolean visible) {
		if (!this.destroyed) {
			this.timerDialogFrame.setVisible(visible);
		}
	}

	public boolean isVisible() {
		return !this.destroyed && this.timerDialogFrame.isVisible();
	}

	public void setTitleColor(final Color color) {
		if (!this.destroyed) {
			this.titleFrame.setColor(color);
		}
	}

	public void setTimeColor(final Color color) {
		if (!this.destroyed) {
			this.valueFrame.setColor(color);
		}
	}

	public void setSpeed(final float speed) {
		this.speed = Math.max(0f, speed);
	}

	public void setRealTimeRemaining(final CSimulation simulation, final float remaining) {
		this.realTimeRemaining = Math.max(0f, remaining);
		this.realTimeStartTick = simulation.getGameTurnTick();
	}

	public void update(final GameUI rootFrame, final CSimulation simulation) {
		if (!isVisible()) {
			return;
		}
		final float remaining;
		if (this.realTimeRemaining != null) {
			remaining = this.realTimeRemaining - ((simulation.getGameTurnTick() - this.realTimeStartTick)
					* com.etheller.warsmash.util.WarsmashConstants.SIMULATION_STEP_TIME);
		}
		else {
			remaining = this.timer == null ? 0f : this.timer.getRemaining(simulation);
		}
		final int secondsRemaining = Math.max(0, (int) Math.ceil(remaining * this.speed));
		final int minutes = secondsRemaining / 60;
		final int seconds = secondsRemaining % 60;
		rootFrame.setText(this.valueFrame, minutes + ":" + (seconds < 10 ? "0" : "") + seconds);
	}

}
