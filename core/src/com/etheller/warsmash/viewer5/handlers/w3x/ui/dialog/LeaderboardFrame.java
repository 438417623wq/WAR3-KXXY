package com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;

/** One reusable local-player view. State stays in CLeaderboard when the UI is hidden. */
public final class LeaderboardFrame {
	public static final float TOP_MARGIN = 0.055f;
	public static final float RIGHT_MARGIN = 0.012f;
	private final GameUI root;
	private final Viewport viewport;
	private final SimpleFrame frame;
	private final StringFrame title;
	private final BitmapFont font;
	private final IntUnaryOperator playerColor;
	private final List<Row> rows = new ArrayList<>();
	private CLeaderboard displayedBoard;
	private long displayedRevision = -1;
	private float viewportWidth;
	private float viewportHeight;

	public LeaderboardFrame(final GameUI root, final Viewport viewport, final IntUnaryOperator playerColor) {
		this.root = root;
		this.viewport = viewport;
		this.playerColor = playerColor;
		this.frame = new SimpleFrame("SmashLeaderboard", root);
		this.frame.setVisible(false);
		final UIFrame backdrop = root.createFrameScoped("EscMenuBackdrop", this.frame);
		// Menu templates have fixed dimensions. SetAllPoints only stretches frames
		// whose assigned size is zero; otherwise the backdrop extends above the board.
		backdrop.setWidth(0);
		backdrop.setHeight(0);
		backdrop.setSetAllPoints(true, 0);
		this.frame.add(backdrop);
		// Fonts and textures are owned by GameUI, just like other FDF frames.
		this.font = root.generateFont(0.011f);
		this.title = text("SmashLeaderboardTitle", TextJustify.CENTER, root.generateFont(0.012f));
		this.frame.add(this.title);
		root.add(this.frame);
	}

	public UIFrame getFrame() { return this.frame; }

	public void update(final CLeaderboard board, final boolean interfaceVisible) {
		if (board == null || board.isDestroyed()) {
			this.frame.setVisible(false);
			this.displayedBoard = null;
			this.displayedRevision = -1;
			trimRows(0);
			return;
		}
		this.frame.setVisible(interfaceVisible && board.isVisible());
		if (!this.frame.isVisible()) return;
		if (board != this.displayedBoard || board.getRevision() != this.displayedRevision
				|| this.viewportWidth != this.viewport.getWorldWidth()
				|| this.viewportHeight != this.viewport.getWorldHeight()) {
			refresh(board);
			this.displayedBoard = board;
			this.displayedRevision = board.getRevision();
			this.viewportWidth = this.viewport.getWorldWidth();
			this.viewportHeight = this.viewport.getWorldHeight();
		}
		// Player colours can change independently of leaderboard data.
		for (int i = 0; i < this.rows.size(); i++) {
			final CLeaderboard.Item item = board.getItems().get(i);
			if (item.getPlayerIndex() >= 0) this.rows.get(i).setPlayerColor(this.playerColor.applyAsInt(item.getPlayerIndex()));
		}
	}

	private void refresh(final CLeaderboard board) {
		trimRows(board.getItemCount());
		while (this.rows.size() < board.getItemCount()) this.rows.add(new Row(this.rows.size()));
		// EscMenuBackdrop's stone/gold border extends well inside its outer bounds.
		// Keep content inside that border, including the font shadow and player icon.
		final float paddingX = x(0.022f);
		final float paddingY = y(0.022f);
		final float width = x(0.29f);
		final float rowHeight = y(0.022f);
		final float iconSize = y(0.010f);
		final float valueWidth = x(0.061f);
		final float gap = x(0.006f);
		float offset = paddingY;
		this.frame.setWidth(width);
		this.frame.addSetPoint(new SetPoint(FramePoint.TOPRIGHT, this.root, FramePoint.TOPRIGHT,
				-x(RIGHT_MARGIN), -y(TOP_MARGIN)));
		final boolean showTitle = board.isShowLabel() && !board.getLabel().isEmpty();
		this.title.setVisible(showTitle);
		this.title.setWidth(width - 2 * paddingX);
		this.title.setHeight(rowHeight);
		this.title.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.frame, FramePoint.TOPLEFT, paddingX, -offset));
		setText(this.title, board.getLabel(), board.getLabelColor());
		this.title.setHeight(Math.max(rowHeight, this.title.getPredictedViewportHeight()));
		if (showTitle) offset += this.title.getAssignedHeight() + y(0.004f);
		for (int i = 0; i < this.rows.size(); i++) {
			final Row row = this.rows.get(i);
			final CLeaderboard.Item item = board.getItems().get(i);
			final boolean showIcon = board.isShowIcons() && item.isShowIcon() && item.getPlayerIndex() >= 0;
			final boolean showName = board.isShowNames() && item.isShowLabel();
			final boolean showValue = board.isShowValues() && item.isShowValue();
			row.icon.setVisible(showIcon);
			row.icon.setWidth(iconSize);
			row.icon.setHeight(iconSize);
			final float nameX = paddingX + (showIcon ? iconSize + gap : 0);
			row.label.setVisible(showName);
			row.label.setWidth(width - nameX - paddingX - (showValue ? valueWidth + gap : 0));
			row.label.setHeight(rowHeight);
			row.label.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.frame, FramePoint.TOPLEFT, nameX, -offset));
			setText(row.label, item.getLabel(), item.getLabelColor());
			row.value.setVisible(showValue);
			row.value.setWidth(valueWidth);
			row.value.setHeight(rowHeight);
			row.value.addSetPoint(new SetPoint(FramePoint.TOPRIGHT, this.frame, FramePoint.TOPRIGHT, -paddingX, -offset));
			setText(row.value, Integer.toString(item.getValue()), item.getValueColor());
			final float height = Math.max(rowHeight, Math.max(showName ? row.label.getPredictedViewportHeight() : 0,
					showValue ? row.value.getPredictedViewportHeight() : 0));
			row.label.setHeight(height);
			row.value.setHeight(height);
			row.icon.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.frame, FramePoint.TOPLEFT,
					paddingX, -offset - (height - iconSize) / 2));
			offset += height;
		}
		// SetSizeByItemCount reserves space; it must not truncate populated rows.
		final float reservedHeight = (Math.max(0f, (float) board.getSizeByItemCount() + 1) * rowHeight) + 2 * paddingY;
		this.frame.setHeight(Math.max(offset + paddingY, reservedHeight));
		this.frame.positionBounds(this.root, this.viewport);
	}

	private void trimRows(final int count) {
		while (this.rows.size() > count) {
			final Row row = this.rows.remove(this.rows.size() - 1);
			this.frame.remove(row.icon);
			this.frame.remove(row.label);
			this.frame.remove(row.value);
		}
	}

	private StringFrame text(final String name, final TextJustify align, final BitmapFont font) {
		final StringFrame text = new StringFrame(name, this.frame, new Color(Color.WHITE), align, TextJustify.MIDDLE,
				font, "", null, null);
		text.setFontShadowColor(new Color(0, 0, 0, 0.8f));
		text.setFontShadowOffsetX(x(0.001f));
		text.setFontShadowOffsetY(-y(0.001f));
		return text;
	}

	private void setText(final StringFrame frame, final String value, final int rgba) {
		frame.setColor(new Color(rgba | 0xFF));
		frame.setAlpha((rgba & 0xFF) / 255f);
		this.root.setText(frame, value);
	}

	private float x(final float value) { return GameUI.convertX(this.viewport, value); }
	private float y(final float value) { return GameUI.convertY(this.viewport, value); }

	public void dispose() {
		this.root.remove(this.frame);
		this.displayedBoard = null;
		trimRows(0);
	}

	private final class Row {
		private final TextureFrame icon;
		private final StringFrame label;
		private final StringFrame value;
		private int color = -1;

		private Row(final int index) {
			this.icon = new TextureFrame("SmashLeaderboardIcon" + index, LeaderboardFrame.this.frame, false, null);
			this.label = text("SmashLeaderboardName" + index, TextJustify.LEFT, LeaderboardFrame.this.font);
			this.value = text("SmashLeaderboardValue" + index, TextJustify.RIGHT, LeaderboardFrame.this.font);
			LeaderboardFrame.this.frame.add(this.icon);
			LeaderboardFrame.this.frame.add(this.label);
			LeaderboardFrame.this.frame.add(this.value);
		}

		private void setPlayerColor(final int color) {
			if (this.color != color) {
				this.color = color;
				this.icon.setTexture("ReplaceableTextures\\TeamColor\\TeamColor" + (color < 10 ? "0" : "") + color + ".blp",
						LeaderboardFrame.this.root);
			}
		}
	}
}
