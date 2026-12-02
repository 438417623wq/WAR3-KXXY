package com.war3.mobile.controls;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;
import java.util.Locale;

/** Slide-in control center: a narrow tab rail plus a scrollable module area. */
public final class HubDrawerPanel extends FrameLayout {
	private final ControlOverlayManager manager;
	private final float density;
	private final LinearLayout panel;
	private final LinearLayout content;
	private final TextView tabControls;
	private final TextView tabTools;
	private int tab;

	public HubDrawerPanel(final Context context, final ControlOverlayManager manager) {
		super(context);
		this.manager = manager;
		this.density = getResources().getDisplayMetrics().density;
		setVisibility(GONE);

		final View scrim = new View(context);
		scrim.setBackgroundColor(Color.argb(120, 0, 0, 0));
		scrim.setOnClickListener(new OnClickListener() {
			@Override
			public void onClick(final View v) {
				manager.closeDrawer();
			}
		});
		addView(scrim, new FrameLayout.LayoutParams(-1, -1));

		this.panel = new LinearLayout(context);
		this.panel.setOrientation(LinearLayout.VERTICAL);
		this.panel.setPadding(dp(12), dp(12), dp(12), dp(10));
		final GradientDrawable background = new GradientDrawable();
		background.setColor(Color.argb(246, 18, 22, 29));
		background.setCornerRadii(new float[] { dp(18), dp(18), 0, 0, 0, 0, dp(18), dp(18) });
		background.setStroke(dp(1), Color.argb(120, 90, 150, 220));
		this.panel.setBackground(background);
		final FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(dp(320), -1);
		panelParams.gravity = Gravity.END;
		addView(this.panel, panelParams);

		final LinearLayout header = new LinearLayout(context);
		header.setOrientation(LinearLayout.HORIZONTAL);
		header.setGravity(Gravity.CENTER_VERTICAL);
		final TextView title = label("操控中心", 18, Color.rgb(238, 244, 255));
		title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
		header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
		final TextView close = label("✕", 20, Color.rgb(180, 195, 215));
		close.setPadding(dp(12), dp(2), dp(4), dp(8));
		close.setOnClickListener(new OnClickListener() {
			@Override
			public void onClick(final View v) {
				manager.closeDrawer();
			}
		});
		header.addView(close);
		this.panel.addView(header, new LinearLayout.LayoutParams(-1, -2));

		final LinearLayout tabs = new LinearLayout(context);
		tabs.setOrientation(LinearLayout.HORIZONTAL);
		tabs.setPadding(0, dp(8), 0, dp(8));
		this.tabControls = tab("操控");
		this.tabTools = tab("工具");
		this.tabControls.setOnClickListener(new OnClickListener() {
			@Override
			public void onClick(final View v) {
				tab = 0;
				rebuild();
			}
		});
		this.tabTools.setOnClickListener(new OnClickListener() {
			@Override
			public void onClick(final View v) {
				tab = 1;
				rebuild();
			}
		});
		tabs.addView(this.tabControls, new LinearLayout.LayoutParams(0, -2, 1));
		tabs.addView(this.tabTools, new LinearLayout.LayoutParams(0, -2, 1));
		this.panel.addView(tabs, new LinearLayout.LayoutParams(-1, -2));

		final ScrollView scroll = new ScrollView(context);
		scroll.setVerticalScrollBarEnabled(true);
		this.content = new LinearLayout(context);
		this.content.setOrientation(LinearLayout.VERTICAL);
		scroll.addView(this.content, new ScrollView.LayoutParams(-1, -2));
		this.panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

		final TextView hint = label("长按悬浮球可拖动 · 3 秒无操作自动半隐藏", 11, Color.rgb(140, 155, 175));
		hint.setPadding(0, dp(6), 0, 0);
		this.panel.addView(hint);
	}

	public void show(final String hubEdge) {
		final FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) this.panel.getLayoutParams();
		params.gravity = "LEFT".equalsIgnoreCase(hubEdge) ? Gravity.START : Gravity.END;
		this.panel.setLayoutParams(params);
		setVisibility(VISIBLE);
		this.panel.setTranslationX("LEFT".equalsIgnoreCase(hubEdge) ? -dp(360) : dp(360));
		this.panel.animate().translationX(0f).setDuration(180).start();
		rebuild();
	}

	public boolean isOpen() {
		return getVisibility() == VISIBLE;
	}

	public void hide() {
		if (getVisibility() != VISIBLE) {
			return;
		}
		final boolean left = ((FrameLayout.LayoutParams) this.panel.getLayoutParams()).gravity == Gravity.START;
		this.panel.animate().translationX(left ? -dp(360) : dp(360)).setDuration(140)
				.withEndAction(new Runnable() {
					@Override
					public void run() {
						setVisibility(GONE);
					}
				}).start();
	}

	@Override
	protected void onSizeChanged(final int w, final int h, final int oldw, final int oldh) {
		super.onSizeChanged(w, h, oldw, oldh);
		final FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) this.panel.getLayoutParams();
		params.width = Math.min((int) (w * 0.55f), dp(420));
		params.height = Math.min(h - dp(24), dp(720));
		params.topMargin = dp(12);
		params.bottomMargin = dp(12);
		params.setMarginStart(dp(8));
		params.setMarginEnd(dp(8));
		this.panel.setLayoutParams(params);
	}

	// ------------------------------------------------------------------
	// Content
	// ------------------------------------------------------------------

	public void rebuild() {
		if (this.content == null) {
			return;
		}
		this.tabControls.setTextColor(this.tab == 0 ? Color.rgb(120, 190, 255) : Color.rgb(150, 165, 185));
		this.tabTools.setTextColor(this.tab == 1 ? Color.rgb(120, 190, 255) : Color.rgb(150, 165, 185));
		this.content.removeAllViews();
		if (this.tab == 0) {
			buildControlsTab();
		} else {
			buildToolsTab();
		}
	}

	private void buildControlsTab() {
		final ControlProfile profile = this.manager.getProfile();
		final ControlProfileStore store = this.manager.getStore();

		section("操控模式");
		final LinearLayout modeRow = row();
		for (final ControlMode mode : ControlMode.values()) {
			final Button button = smallButton(mode.getLabel());
			final boolean active = profile.mode() == mode;
			button.setTextColor(active ? Color.rgb(255, 214, 130) : Color.rgb(205, 215, 230));
			button.setOnClickListener(new OnClickListener() {
				@Override
				public void onClick(final View v) {
					profile.setMode(mode);
					manager.saveProfileNow();
					manager.refreshProfile();
					rebuild();
				}
			});
			modeRow.addView(button, weight());
		}
		this.content.addView(modeRow);

		buildFeelSection(profile);

		section("操控方案 · 点击即切换");
		final List<ControlProfile> profiles = store.profiles();
		for (final ControlProfile candidate : profiles) {
			final LinearLayout item = row();
			item.setPadding(dp(6), dp(7), dp(6), dp(7));
			final boolean active = candidate.id.equals(profile.id);
			final TextView name = label((active ? "● " : "○ ") + candidate.name, 13,
					active ? Color.rgb(255, 214, 130) : Color.rgb(210, 220, 235));
			name.setTypeface(active ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
			item.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
			final TextView tag = label(candidate.builtin ? "预设" : "自定义", 10, Color.rgb(130, 150, 175));
			item.addView(tag);
			item.setOnClickListener(new OnClickListener() {
				@Override
				public void onClick(final View v) {
					manager.useProfile(candidate);
					rebuild();
				}
			});
			this.content.addView(item);
		}

		final LinearLayout manage = row();
		manage.addView(action("新建", new Runnable() {
			@Override
			public void run() {
				promptText("新建方案", "基于当前方案创建", "新方案", new TextCallback() {
					@Override
					public void onText(final String value) {
						manager.useProfile(store.createFrom(manager.getProfile(), value));
						rebuild();
					}
				});
			}
		}), weight());
		manage.addView(action("另存为", new Runnable() {
			@Override
			public void run() {
				promptText("另存为", "输入新方案名称", manager.getProfile().name, new TextCallback() {
					@Override
					public void onText(final String value) {
						manager.useProfile(store.createFrom(manager.getProfile(), value));
						manager.toast("已另存为新方案");
						rebuild();
					}
				});
			}
		}), weight());
		manage.addView(action("重命名", new Runnable() {
			@Override
			public void run() {
				promptText("重命名", "内置预设会生成自定义副本", manager.getProfile().name, new TextCallback() {
					@Override
					public void onText(final String value) {
						manager.renameActive(value);
						rebuild();
					}
				});
			}
		}), weight());
		this.content.addView(manage);

		final LinearLayout manage2 = row();
		manage2.addView(action("复制", new Runnable() {
			@Override
			public void run() {
				manager.useProfile(store.duplicate(manager.getProfile()));
				manager.toast("已复制方案");
				rebuild();
			}
		}), weight());
		manage2.addView(action("删除", new Runnable() {
			@Override
			public void run() {
				if (!manager.deleteActive()) {
					manager.toast("内置预设不可删除");
				}
				rebuild();
			}
		}), weight());
		manage2.addView(action("还原预设", new Runnable() {
			@Override
			public void run() {
				if (manager.restoreBuiltin()) {
					manager.toast("已还原预设");
				} else {
					manager.toast("只有内置预设支持还原");
				}
				rebuild();
			}
		}), weight());
		this.content.addView(manage2);

		section("JSON 方案");
		final LinearLayout jsonRow = row();
		jsonRow.addView(action("导出文件", new Runnable() {
			@Override
			public void run() {
				manager.exportToFile();
			}
		}), weight());
		jsonRow.addView(action("复制JSON", new Runnable() {
			@Override
			public void run() {
				manager.copyJsonToClipboard();
			}
		}), weight());
		this.content.addView(jsonRow);
		final LinearLayout jsonRow2 = row();
		jsonRow2.addView(action("剪贴板导入", new Runnable() {
			@Override
			public void run() {
				manager.importFromClipboard();
				rebuild();
			}
		}), weight());
		jsonRow2.addView(action("文件导入", new Runnable() {
			@Override
			public void run() {
				manager.importFromFile();
			}
		}), weight());
		this.content.addView(jsonRow2);

		section("按键布局");
		final LinearLayout layoutRow = row();
		layoutRow.addView(action("自定义布局", new Runnable() {
			@Override
			public void run() {
				manager.enterEditor();
			}
		}), weight());
		layoutRow.addView(action(manager.areButtonsVisible() ? "隐藏按键" : "显示按键", new Runnable() {
			@Override
			public void run() {
				manager.setButtonsVisible(!manager.areButtonsVisible());
				rebuild();
			}
		}), weight());
		this.content.addView(layoutRow);

		final LinearLayout opacityRow = row();
		opacityRow.setGravity(Gravity.CENTER_VERTICAL);
		opacityRow.addView(label("全局透明度 " + Math.round(profile.globalOpacity * 100) + "%", 12,
				Color.rgb(190, 205, 225)), new LinearLayout.LayoutParams(0, -2, 1));
		opacityRow.addView(action("−", new Runnable() {
			@Override
			public void run() {
				profile.globalOpacity = ControlButton.clamp(profile.globalOpacity - 0.1f, 0.2f, 1f);
				manager.saveProfileNow();
				manager.refreshProfile();
				rebuild();
			}
		}), new LinearLayout.LayoutParams(dp(52), dp(38)));
		opacityRow.addView(action("+", new Runnable() {
			@Override
			public void run() {
				profile.globalOpacity = ControlButton.clamp(profile.globalOpacity + 0.1f, 0.2f, 1f);
				manager.saveProfileNow();
				manager.refreshProfile();
				rebuild();
			}
		}), new LinearLayout.LayoutParams(dp(52), dp(38)));
		this.content.addView(opacityRow);

		section("手势");
		toggleRow("双指捏合缩放", profile.gestures.pinchZoom, new BoolCallback() {
			@Override
			public void onBool(final boolean value) {
				profile.gestures.pinchZoom = value;
				manager.saveProfileNow();
				rebuild();
			}
		});
		toggleRow("双指轻点右键", profile.gestures.twoFingerRightClick, new BoolCallback() {
			@Override
			public void onBool(final boolean value) {
				profile.gestures.twoFingerRightClick = value;
				manager.saveProfileNow();
				rebuild();
			}
		});
		toggleRow("三指轻点 Esc", profile.gestures.threeFingerEsc, new BoolCallback() {
			@Override
			public void onBool(final boolean value) {
				profile.gestures.threeFingerEsc = value;
				manager.saveProfileNow();
				rebuild();
			}
		});
	}

	/**
	 * Sliders for the three numbers players tune by feel: pan speed, selection box
	 * hold time and view zoom. All three are read live by the gesture layer, so a
	 * drag takes effect on the very next touch.
	 */
	private void buildFeelSection(final ControlProfile profile) {
		section("手感调节 · 拖动即时生效");

		sliderRow("滑屏速度", "手指划过一屏时镜头跟随的距离。1.00× 为基准，越大越跟手，越小越稳",
				profile.pan.sensitivity, 0.40f, 2.00f, 0.05f, new ValueFormat() {
					@Override
					public String format(final float value) {
						return String.format(Locale.US, "%.2f×", value);
					}
				}, new FloatCallback() {
					@Override
					public void onValue(final float value, final boolean commit) {
						final ControlProfile live = manager.getProfile();
						if (live == null) {
							return;
						}
						live.pan.sensitivity = value;
						if (commit) {
							manager.saveProfileQuiet();
						}
					}
				});

		sliderRow("框选长按", "手指按住地图不动多久进入框选。调短更灵敏，调长更防误触；横向拖动移镜头不受影响",
				profile.gestures.boxHoldMs, 120f, 800f, 10f, new ValueFormat() {
					@Override
					public String format(final float value) {
						return Math.round(value) + " ms";
					}
				}, new FloatCallback() {
					@Override
					public void onValue(final float value, final boolean commit) {
						final ControlProfile live = manager.getProfile();
						if (live == null) {
							return;
						}
						live.gestures.boxHoldMs = Math.round(value);
						if (commit) {
							manager.saveProfileQuiet();
						}
					}
				});

		sliderRow("视野缩放", "向右 = 拉近（单位更大、细节更清），向左 = 拉远。双指捏合仍可在此基准上叠加",
				profile.camera.zoom, 0.60f, 1.80f, 0.02f, new ValueFormat() {
					@Override
					public String format(final float value) {
						return String.format(Locale.US, "%.2f×", value);
					}
				}, new FloatCallback() {
					@Override
					public void onValue(final float value, final boolean commit) {
						final ControlProfile live = manager.getProfile();
						if (live == null) {
							return;
						}
						live.camera.zoom = value;
						manager.applyZoomLive(value);
						if (commit) {
							manager.saveProfileQuiet();
						}
					}
				});

		final LinearLayout feelReset = row();
		feelReset.setGravity(Gravity.CENTER_VERTICAL);
		feelReset.addView(label("默认：1.00× / 260 ms / 1.00×", 10, Color.rgb(135, 152, 175)),
				new LinearLayout.LayoutParams(0, -2, 1));
		feelReset.addView(action("恢复默认", new Runnable() {
			@Override
			public void run() {
				final ControlProfile live = manager.getProfile();
				if (live == null) {
					return;
				}
				live.pan.sensitivity = 1f;
				live.gestures.boxHoldMs = 260;
				live.camera.zoom = 1f;
				manager.applyZoomLive(1f);
				manager.saveProfileQuiet();
				rebuild();
			}
		}), new LinearLayout.LayoutParams(dp(72), dp(34)));
		this.content.addView(feelReset);
	}

	private void buildToolsTab() {
		section("快捷工具");
		final LinearLayout row1 = row();
		row1.addView(action("选图", new Runnable() {
			@Override
			public void run() {
				manager.openMapPicker();
			}
		}), weight());
		row1.addView(action("任务 F9", new Runnable() {
			@Override
			public void run() {
				manager.getRouter().keyTap(com.badlogic.gdx.Input.Keys.F9);
			}
		}), weight());
		row1.addView(action("菜单 F10", new Runnable() {
			@Override
			public void run() {
				manager.getRouter().keyTap(com.badlogic.gdx.Input.Keys.F10);
			}
		}), weight());
		this.content.addView(row1);
		final LinearLayout row2 = row();
		row2.addView(action("Esc", new Runnable() {
			@Override
			public void run() {
				manager.getRouter().keyTap(com.badlogic.gdx.Input.Keys.ESCAPE);
			}
		}), weight());
		row2.addView(action("空格", new Runnable() {
			@Override
			public void run() {
				manager.getRouter().keyTap(com.badlogic.gdx.Input.Keys.SPACE);
			}
		}), weight());
		row2.addView(action("返回启动器", new Runnable() {
			@Override
			public void run() {
				manager.openLauncher();
			}
		}), weight());
		this.content.addView(row2);

		section("外设");
		toggleRow("接键鼠时自动隐藏按键", manager.autoHidePeripherals(), new BoolCallback() {
			@Override
			public void onBool(final boolean value) {
				manager.setAutoHidePeripherals(value);
				rebuild();
			}
		});

		section("手势说明");
		final TextView help = label(
				"滑屏直触：单指拖动移镜头，轻点执行当前左/右键；按住「框选」再拖动可多选。\n"
						+ "触控板：拖动移动屏幕光标，轻点在光标处点击。\n"
						+ "摇杆：左下角摇杆平滑移屏，地图保留原版点选。\n"
						+ "悬浮球：拖动可换边，3 秒后自动半隐藏，点击展开本面板。",
				12, Color.rgb(175, 190, 210));
		help.setLineSpacing(dp(4), 1f);
		help.setPadding(dp(4), dp(6), dp(4), dp(6));
		this.content.addView(help);
	}

	// ------------------------------------------------------------------
	// Widget helpers
	// ------------------------------------------------------------------

	private interface TextCallback {
		void onText(String value);
	}

	private interface BoolCallback {
		void onBool(boolean value);
	}

	private interface ValueFormat {
		String format(float value);
	}

	/** {@code commit} is false while the thumb moves, true when it is released. */
	private interface FloatCallback {
		void onValue(float value, boolean commit);
	}

	/**
	 * Title + value on one line, a SeekBar under it and an optional one-line hint.
	 * Values are quantised to {@code step} so the stored float stays tidy.
	 */
	private void sliderRow(final String title, final String hint, final float value, final float min, final float max,
			final float step, final ValueFormat format, final FloatCallback callback) {
		final LinearLayout box = new LinearLayout(getContext());
		box.setOrientation(LinearLayout.VERTICAL);
		box.setPadding(0, dp(8), 0, 0);

		final TextView caption = label(title + "  " + format.format(value), 12, Color.rgb(212, 224, 242));
		caption.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
		box.addView(caption, new LinearLayout.LayoutParams(-1, -2));

		final int span = Math.max(1, Math.round((max - min) / step));
		final SeekBar bar = new SeekBar(getContext());
		bar.setMax(span);
		bar.setProgress(clampInt(Math.round((value - min) / step), 0, span));
		bar.setPadding(dp(2), dp(2), dp(2), dp(2));
		bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
			@Override
			public void onProgressChanged(final SeekBar seekBar, final int progress, final boolean fromUser) {
				final float current = min + (progress * step);
				caption.setText(title + "  " + format.format(current));
				if (fromUser) {
					callback.onValue(current, false);
				}
			}

			@Override
			public void onStartTrackingTouch(final SeekBar seekBar) {
			}

			@Override
			public void onStopTrackingTouch(final SeekBar seekBar) {
				callback.onValue(min + (seekBar.getProgress() * step), true);
			}
		});
		box.addView(bar, new LinearLayout.LayoutParams(-1, -2));

		if (hint != null) {
			final TextView note = label(hint, 10, Color.rgb(132, 149, 172));
			note.setLineSpacing(dp(2), 1f);
			note.setPadding(dp(2), 0, dp(2), dp(2));
			box.addView(note, new LinearLayout.LayoutParams(-1, -2));
		}
		this.content.addView(box);
	}

	private static int clampInt(final int value, final int min, final int max) {
		return value < min ? min : (value > max ? max : value);
	}

	private void promptText(final String title, final String message, final String initial,
			final TextCallback callback) {
		final EditText input = new EditText(getContext());
		input.setSingleLine(true);
		input.setInputType(InputType.TYPE_CLASS_TEXT);
		input.setText(initial);
		input.setSelection(input.getText().length());
		new AlertDialog.Builder(getContext()).setTitle(title).setMessage(message).setView(input)
				.setPositiveButton("确定", (dialog, which) -> {
					final String value = input.getText().toString().trim();
					if (!value.isEmpty()) {
						callback.onText(value);
					}
				}).setNegativeButton("取消", null).show();
	}

	private void toggleRow(final String title, final boolean value, final BoolCallback callback) {
		final LinearLayout row = row();
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.addView(label(title, 12, Color.rgb(195, 208, 225)), new LinearLayout.LayoutParams(0, -2, 1));
		final Button toggle = smallButton(value ? "开" : "关");
		toggle.setTextColor(value ? Color.rgb(130, 220, 160) : Color.rgb(170, 180, 195));
		toggle.setOnClickListener(new OnClickListener() {
			@Override
			public void onClick(final View v) {
				callback.onBool(!value);
			}
		});
		row.addView(toggle, new LinearLayout.LayoutParams(dp(56), dp(36)));
		this.content.addView(row);
	}

	private void section(final String title) {
		final TextView view = label(title, 11, Color.rgb(120, 175, 235));
		view.setPadding(dp(2), dp(14), 0, dp(4));
		this.content.addView(view);
	}

	private LinearLayout row() {
		final LinearLayout row = new LinearLayout(getContext());
		row.setOrientation(LinearLayout.HORIZONTAL);
		row.setPadding(0, dp(2), 0, dp(2));
		return row;
	}

	private LinearLayout.LayoutParams weight() {
		final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(38), 1);
		params.setMargins(dp(3), 0, dp(3), 0);
		return params;
	}

	private Button smallButton(final String text) {
		final Button button = new Button(getContext());
		button.setText(text);
		button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
		button.setAllCaps(false);
		button.setMinWidth(0);
		button.setMinimumWidth(0);
		button.setPadding(dp(4), 0, dp(4), 0);
		button.setBackground(rounded(Color.argb(230, 34, 41, 52), Color.argb(90, 120, 160, 210), 8));
		button.setTextColor(Color.rgb(210, 220, 235));
		return button;
	}

	private Button action(final String text, final Runnable runnable) {
		final Button button = smallButton(text);
		button.setOnClickListener(new OnClickListener() {
			@Override
			public void onClick(final View v) {
				runnable.run();
			}
		});
		return button;
	}

	private TextView tab(final String text) {
		final TextView view = label(text, 14, Color.rgb(150, 165, 185));
		view.setGravity(Gravity.CENTER);
		view.setPadding(0, dp(6), 0, dp(6));
		return view;
	}

	private TextView label(final String text, final float sizeSp, final int color) {
		final TextView view = new TextView(getContext());
		view.setText(text);
		view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
		view.setTextColor(color);
		return view;
	}

	private GradientDrawable rounded(final int fillColor, final int strokeColor, final int radiusDp) {
		final GradientDrawable drawable = new GradientDrawable();
		drawable.setColor(fillColor);
		drawable.setCornerRadius(dp(radiusDp));
		drawable.setStroke(dp(1), strokeColor);
		return drawable;
	}

	private int dp(final float value) {
		return Math.round(value * this.density);
	}

	static void toastOn(final Context context, final String message) {
		Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
	}

	@Override
	public void addView(final View child, final ViewGroup.LayoutParams params) {
		super.addView(child, params);
	}
}
