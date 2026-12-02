package com.war3.mobile.controls;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

/**
 * Right-edge docked hub. Drag to move, release to snap to the nearest edge,
 * three seconds of inactivity slides it half off screen at reduced opacity.
 */
public final class FloatingHubView extends View {
	public interface Listener {
		void onHubTapped();

		void onHubDocked(String edge, float yRatio);
	}

	private final float density;
	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Path iconPath = new Path();
	private final Handler handler = new Handler(Looper.getMainLooper());
	private final int sizePx;

	private Listener listener;
	private String edge = "RIGHT";
	private float yRatio = 0.5f;
	private boolean collapsed;
	private boolean positioned;
	private boolean drawerOpen;

	private float downRawX;
	private float downRawY;
	private float downX;
	private float downY;
	private long downTime;
	private boolean dragging;
	private ValueAnimator animator;
	private int idleDelayMs = 3000;

	private final Runnable collapseTask = new Runnable() {
		@Override
		public void run() {
			if (!FloatingHubView.this.dragging && !FloatingHubView.this.drawerOpen) {
				setCollapsed(true);
			}
		}
	};

	public FloatingHubView(final Context context) {
		super(context);
		this.density = getResources().getDisplayMetrics().density;
		this.sizePx = Math.round(52 * this.density);
		setClickable(true);
		setFocusable(false);
		setElevation(12 * this.density);
		setLayoutParams(new FrameLayout.LayoutParams(this.sizePx, this.sizePx));
	}

	public void setListener(final Listener listener) {
		this.listener = listener;
	}

	public String getEdge() {
		return this.edge;
	}

	public float getYRatio() {
		return this.yRatio;
	}

	public void setDrawerOpen(final boolean open) {
		this.drawerOpen = open;
		if (!open) {
			scheduleCollapse();
		}
	}

	public void applyDock(final String dockEdge, final float dockYRatio) {
		this.edge = "LEFT".equalsIgnoreCase(dockEdge) ? "LEFT" : "RIGHT";
		this.yRatio = ControlButton.clamp(dockYRatio, 0.08f, 0.92f);
		this.positioned = true;
		requestLayout();
		post(new Runnable() {
			@Override
			public void run() {
				applyPosition();
			}
		});
	}

	private void applyPosition() {
		final View parent = (View) getParent();
		if (parent == null) {
			return;
		}
		final int parentWidth = parent.getWidth();
		final int parentHeight = parent.getHeight();
		if (parentWidth == 0 || parentHeight == 0) {
			return;
		}
		final float margin = 6 * this.density;
		final float visible = this.collapsed ? this.sizePx * 0.45f : this.sizePx;
		final float x = "RIGHT".equals(this.edge) ? parentWidth - visible : visible - this.sizePx;
		final float y = Math.max(margin, Math.min(parentHeight - this.sizePx - margin,
				this.yRatio * parentHeight - (this.sizePx * 0.5f)));
		setX(x);
		setY(y);
	}

	private void setCollapsed(final boolean collapse) {
		if (this.collapsed == collapse) {
			return;
		}
		this.collapsed = collapse;
		animateTo(collapse ? 0.35f : 1f);
		applyPosition();
	}

	private void animateTo(final float alpha) {
		if (this.animator != null) {
			this.animator.cancel();
		}
		this.animator = ValueAnimator.ofFloat(getAlpha(), alpha);
		this.animator.setDuration(220);
		this.animator.setInterpolator(new DecelerateInterpolator());
		this.animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
			@Override
			public void onAnimationUpdate(final ValueAnimator animation) {
				setAlpha((Float) animation.getAnimatedValue());
			}
		});
		this.animator.start();
	}

	private void scheduleCollapse() {
		this.handler.removeCallbacks(this.collapseTask);
		if (!this.drawerOpen) {
			this.handler.postDelayed(this.collapseTask, this.idleDelayMs);
		}
	}

	public void resetIdleTimer() {
		scheduleCollapse();
	}

	@Override
	protected void onAttachedToWindow() {
		super.onAttachedToWindow();
		scheduleCollapse();
	}

	@Override
	protected void onDetachedFromWindow() {
		this.handler.removeCallbacks(this.collapseTask);
		if (this.animator != null) {
			this.animator.cancel();
		}
		super.onDetachedFromWindow();
	}

	@Override
	protected void onSizeChanged(final int w, final int h, final int oldw, final int oldh) {
		super.onSizeChanged(w, h, oldw, oldh);
		if (!this.positioned) {
			this.positioned = true;
		}
		applyPosition();
	}

	@Override
	protected void onDraw(final Canvas canvas) {
		super.onDraw(canvas);
		final float cx = getWidth() * 0.5f;
		final float cy = getHeight() * 0.5f;
		final float radius = Math.min(cx, cy) - (4 * this.density);

		this.paint.setStyle(Paint.Style.FILL);
		this.paint.setColor(Color.argb(210, 18, 21, 26));
		canvas.drawCircle(cx, cy, radius, this.paint);

		this.paint.setStyle(Paint.Style.STROKE);
		this.paint.setStrokeWidth(2f * this.density);
		this.paint.setColor(Color.argb(200, 90, 170, 255));
		canvas.drawCircle(cx, cy, radius - (1.5f * this.density), this.paint);

		this.paint.setStyle(Paint.Style.FILL);
		this.paint.setColor(Color.argb(235, 236, 242, 255));
		final float barWidth = radius * 0.18f;
		final float gap = radius * 0.30f;
		final float half = radius * 0.42f;
		canvas.drawRoundRect(cx - half, cy - gap - barWidth * 0.5f, cx + half, cy - gap + barWidth * 0.5f,
				barWidth, barWidth, this.paint);
		canvas.drawRoundRect(cx - half, cy - barWidth * 0.5f, cx + half, cy + barWidth * 0.5f, barWidth, barWidth,
				this.paint);
		canvas.drawRoundRect(cx - half, cy + gap - barWidth * 0.5f, cx + half, cy + gap + barWidth * 0.5f, barWidth,
				barWidth, this.paint);
	}

	@Override
	public boolean onTouchEvent(final MotionEvent event) {
		switch (event.getActionMasked()) {
		case MotionEvent.ACTION_DOWN:
			this.handler.removeCallbacks(this.collapseTask);
			this.downRawX = event.getRawX();
			this.downRawY = event.getRawY();
			this.downX = getX();
			this.downY = getY();
			this.downTime = System.currentTimeMillis();
			this.dragging = false;
			if (this.collapsed) {
				// Pulling the handle out is an immediate expand gesture.
				setCollapsed(false);
			}
			return true;
		case MotionEvent.ACTION_MOVE: {
			final float dx = event.getRawX() - this.downRawX;
			final float dy = event.getRawY() - this.downRawY;
			if (!this.dragging && (Math.hypot(dx, dy) > 10 * this.density)) {
				this.dragging = true;
			}
			if (this.dragging) {
				final View parent = (View) getParent();
				final float maxX = parent == null ? getX() + dx : parent.getWidth() - this.sizePx * 0.35f;
				final float maxY = parent == null ? getY() + dy : parent.getHeight() - this.sizePx;
				setX(Math.max(-this.sizePx * 0.4f, Math.min(maxX, this.downX + dx)));
				setY(Math.max(0, Math.min(maxY, this.downY + dy)));
			}
			return true;
		}
		case MotionEvent.ACTION_UP: {
			final long elapsed = System.currentTimeMillis() - this.downTime;
			if (!this.dragging && (elapsed < 700)) {
				if (this.listener != null) {
					this.listener.onHubTapped();
				}
				scheduleCollapse();
				return true;
			}
			snapToNearestEdge();
			return true;
		}
		case MotionEvent.ACTION_CANCEL:
			snapToNearestEdge();
			return true;
		default:
			return super.onTouchEvent(event);
		}
	}

	private void snapToNearestEdge() {
		final View parent = (View) getParent();
		if (parent == null) {
			return;
		}
		final float centerX = getX() + (this.sizePx * 0.5f);
		this.edge = centerX < (parent.getWidth() * 0.5f) ? "LEFT" : "RIGHT";
		final float centerY = getY() + (this.sizePx * 0.5f);
		this.yRatio = ControlButton.clamp(centerY / Math.max(1, parent.getHeight()), 0.08f, 0.92f);
		this.collapsed = false;
		setAlpha(1f);
		applyPosition();
		if (this.listener != null) {
			this.listener.onHubDocked(this.edge, this.yRatio);
		}
		this.dragging = false;
		scheduleCollapse();
	}
}
