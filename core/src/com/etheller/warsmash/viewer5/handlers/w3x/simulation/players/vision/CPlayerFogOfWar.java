package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision;

import java.nio.ByteBuffer;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CFogMaskSettings;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

public class CPlayerFogOfWar {
	public static final int PATHING_RATIO = 4;
	public static final int GRID_STEP = PATHING_RATIO * 32;
	private final int width;
	private final int height;
	private final ByteBuffer fogOfWarBuffer;
	private final ByteBuffer detectionBuffer;

	public CPlayerFogOfWar(final PathingGrid pathingGrid) {
		this.width = (pathingGrid.getWidth() / PATHING_RATIO) + 1;
		this.height = (pathingGrid.getHeight() / PATHING_RATIO) + 1;
		final int fogOfWarBufferLen = this.width * this.height;
		this.fogOfWarBuffer = ByteBuffer.allocateDirect(fogOfWarBufferLen);
		this.detectionBuffer = ByteBuffer.allocateDirect(fogOfWarBufferLen);
		this.fogOfWarBuffer.clear();
		while (this.fogOfWarBuffer.hasRemaining()) {
			this.fogOfWarBuffer.put((byte) -1);
		}
		this.fogOfWarBuffer.clear();
		this.detectionBuffer.clear();
		while (this.detectionBuffer.hasRemaining()) {
			this.detectionBuffer.put((byte) 0);
		}
		this.detectionBuffer.clear();
	}

	public int getWidth() {
		return this.width;
	}

	public int getHeight() {
		return this.height;
	}

	public ByteBuffer getFogOfWarBuffer() {
		return this.fogOfWarBuffer;
	}

	private byte getState(CFogMaskSettings fogMaskSettings, final PathingGrid pathingGrid, final float x,
			final float y) {
		final int indexX = pathingGrid.getFogOfWarIndexX(x);
		final int indexY = pathingGrid.getFogOfWarIndexY(y);
		return getState(fogMaskSettings, indexX, indexY);
	}

	private byte getState(CFogMaskSettings fogMaskSettings, final int indexX, final int indexY) {
		final int index = (indexY * getWidth()) + indexX;
		if ((index >= 0) && (index < this.fogOfWarBuffer.capacity())) {
			return fogMaskSettings.getFogStateFromSettings(this.fogOfWarBuffer.get(index));
		}
		return 0;
	}

	private byte getDetectionState(final int indexX, final int indexY) {
		final int index = (indexY * getWidth()) + indexX;
		if ((index >= 0) && (index < this.detectionBuffer.capacity())) {
			return this.detectionBuffer.get(index);
		}
		return 0;
	}

	public CFogState getFogState(CFogMaskSettings fogMaskSettings, final PathingGrid pathingGrid, final float x,
			final float y) {
		return CFogState.getByMask(getState(fogMaskSettings, pathingGrid, x, y));
	}

	public CFogState getFogState(CFogMaskSettings fogMaskSettings, final int indexX, final int indexY) {
		return CFogState.getByMask(getState(fogMaskSettings, indexX, indexY));
	}

	public boolean isVisible(CFogMaskSettings fogMaskSettings, final PathingGrid pathingGrid, final float x,
			final float y) {
		return getState(fogMaskSettings, pathingGrid, x, y) == 0;
	}

	public boolean isVisible(CFogMaskSettings fogMaskSettings, final int indexX, final int indexY) {
		return getState(fogMaskSettings, indexX, indexY) == 0;
	}

	public boolean isDetecting(CFogMaskSettings fogMaskSettings, PathingGrid pathingGrid, float x, float y,
			byte invisLevels) {
		final int indexX = pathingGrid.getFogOfWarIndexX(x);
		final int indexY = pathingGrid.getFogOfWarIndexY(y);
		return isVisible(fogMaskSettings, indexX, indexY)
				&& ((getDetectionState(indexX, indexY) & invisLevels) == invisLevels);
	}

	public boolean isDetecting(CFogMaskSettings fogMaskSettings, final int indexX, final int indexY, byte invisLevels) {
		return isVisible(fogMaskSettings, indexX, indexY)
				&& ((getDetectionState(indexX, indexY) & invisLevels) == invisLevels);
	}

	private void setState(final PathingGrid pathingGrid, final float x, final float y, final byte fogOfWarState) {
		final int indexX = pathingGrid.getFogOfWarIndexX(x);
		final int indexY = pathingGrid.getFogOfWarIndexY(y);
		setState(indexX, indexY, fogOfWarState);
	}

	private void setState(final int indexX, final int indexY, final byte fogOfWarState) {
		final int writeIndex = (indexY * getWidth()) + indexX;
		if ((writeIndex >= 0) && (writeIndex < this.fogOfWarBuffer.capacity())) {
			this.fogOfWarBuffer.put(writeIndex, fogOfWarState);
			if (DIAG) {
				if (fogOfWarState == 0) {
					diagSetVisible++;
				}
				else if (fogOfWarState == 127) {
					diagSetFogged++;
				}
				else {
					diagSetMasked++;
				}
			}
		}
	}

	public void setVisible(final PathingGrid pathingGrid, final float x, final float y, final CFogState fogOfWarState) {
		setState(pathingGrid, x, y, fogOfWarState.getMask());
	}

	public void setVisible(final int indexX, final int indexY, final CFogState fogOfWarState) {
		setState(indexX, indexY, fogOfWarState.getMask());
	}

	public void setFogStateRect(PathingGrid pathingGrid, Rectangle rectangle, CFogState fogOfWarState) {
		final int xMin = pathingGrid.getFogOfWarIndexX((float) Math.floor(rectangle.x));
		final int yMin = pathingGrid.getFogOfWarIndexY((float) Math.floor(rectangle.y));
		final int xMax = pathingGrid.getFogOfWarIndexX((float) Math.ceil(rectangle.x + rectangle.width));
		final int yMax = pathingGrid.getFogOfWarIndexY((float) Math.ceil(rectangle.y + rectangle.height));
		for (int i = xMin; i <= xMax; i += 1) {
			for (int j = yMin; j <= yMax; j += 1) {
				setVisible(i, j, fogOfWarState);
			}
		}
	}

	public void setDetecting(final PathingGrid pathingGrid, final float x, final float y, final CFogState fogOfWarState,
			byte detectLevels) {
		final int indexX = pathingGrid.getFogOfWarIndexX(x);
		final int indexY = pathingGrid.getFogOfWarIndexY(y);
		setDetecting(indexX, indexY, fogOfWarState, detectLevels);
	}

	public void setDetecting(final int indexX, final int indexY, final CFogState fogOfWarState, byte detectLevels) {
		final int writeIndex = (indexY * getWidth()) + indexX;
		if ((writeIndex >= 0) && (writeIndex < this.fogOfWarBuffer.capacity())) {
			this.fogOfWarBuffer.put(writeIndex, fogOfWarState.getMask());
			this.detectionBuffer.put(writeIndex, (byte) (this.detectionBuffer.get(writeIndex) | detectLevels));
			if (DIAG) {
				if (fogOfWarState.getMask() == 0) {
					diagSetVisible++;
				}
				else if (fogOfWarState.getMask() == 127) {
					diagSetFogged++;
				}
				else {
					diagSetMasked++;
				}
			}
		}
	}

	public void checkCardinalVision(final CSimulation game, final PathingGrid pathingGrid, final boolean flying,
			final int dx, final int dy, final int dxp, final int dyp, final float dxf, final float dyf,
			final float dxfp, final float dyfp, final int myZ) {
		if ((flying || game.isTerrainWater(dxf, dyf) || (myZ > game.getTerrainHeight(dxf, dyf))
				|| (!game.isTerrainRomp(dxf, dyf) && (myZ == game.getTerrainHeight(dxf, dyf))))
				&& (flying || !pathingGrid.isBlockVision(dxfp, dyfp)) && this.isVisible(game, dxp, dyp)) {
			this.setVisible(dx, dy, CFogState.VISIBLE);
		}
	}

	public void checkCardinalVision(final CSimulation game, final PathingGrid pathingGrid, final byte detections,
			final boolean flying, final int dx, final int dy, final int dxp, final int dyp, final float dxf,
			final float dyf, final float dxfp, final float dyfp, final int myZ) {
		if ((flying || game.isTerrainWater(dxf, dyf) || (myZ > game.getTerrainHeight(dxf, dyf))
				|| (!game.isTerrainRomp(dxf, dyf) && (myZ == game.getTerrainHeight(dxf, dyf))))
				&& (flying || !pathingGrid.isBlockVision(dxfp, dyfp)) && this.isVisible(game, dxp, dyp)) {
			this.setDetecting(dx, dy, CFogState.VISIBLE, detections);
		}
	}

	public void checkDiagonalVision(final CSimulation game, final PathingGrid pathingGrid, final boolean flying,
			final int x, final int y, final int dx, final int dy, final int dxp, final int dyp, final float dxf,
			final float dyf, final float dxfp, final float dyfp, final int myZ) {
		if ((flying || game.isTerrainWater(dxf, dyf) || (myZ > game.getTerrainHeight(dxf, dyf))
				|| (!game.isTerrainRomp(dxf, dyf) && (myZ == game.getTerrainHeight(dxf, dyf))))
				&& (flying || !pathingGrid.isBlockVision(dxfp, dyfp)) && this.isVisible(game, dxp, dyp)
				&& ((x == y)
						|| ((x > y) && this.isVisible(game, dxp, dy)
								&& (flying || !pathingGrid.isBlockVision(dxfp, dyf)))
						|| ((x < y) && this.isVisible(game, dx, dyp)
								&& (flying || !pathingGrid.isBlockVision(dxf, dyfp))))) {
			this.setVisible(dx, dy, CFogState.VISIBLE);
		}
	}

	public void checkDiagonalVision(final CSimulation game, final PathingGrid pathingGrid, final byte detections,
			final boolean flying, final int x, final int y, final int dx, final int dy, final int dxp, final int dyp,
			final float dxf, final float dyf, final float dxfp, final float dyfp, final int myZ) {
		if ((flying || game.isTerrainWater(dxf, dyf) || (myZ > game.getTerrainHeight(dxf, dyf))
				|| (!game.isTerrainRomp(dxf, dyf) && (myZ == game.getTerrainHeight(dxf, dyf))))
				&& (flying || !pathingGrid.isBlockVision(dxfp, dyfp)) && this.isVisible(game, dxp, dyp)
				&& ((x == y)
						|| ((x > y) && this.isVisible(game, dxp, dy)
								&& (flying || !pathingGrid.isBlockVision(dxfp, dyf)))
						|| ((x < y) && this.isVisible(game, dx, dyp)
								&& (flying || !pathingGrid.isBlockVision(dxf, dyfp))))) {
			this.setDetecting(dx, dy, CFogState.VISIBLE, detections);
		}
	}

	// ---------------------------------------------------------------------
	// Read-only diagnostics (-Dwarsmash.diag.fog=true). These counters record how
	// many cells each stage of the per-tick update wrote, so "the minimap is black"
	// can be attributed to a specific stage instead of guessed at.
	// ---------------------------------------------------------------------
	public static final boolean DIAG = Boolean.getBoolean("warsmash.diag.fog");
	public static long diagConverted;
	public static long diagSetVisible;
	public static long diagSetFogged;
	public static long diagSetMasked;
	public static long diagRadiusCalls;
	public static long diagRadiusWrites;

	public static void resetDiag() {
		diagConverted = 0;
		diagSetVisible = 0;
		diagSetFogged = 0;
		diagSetMasked = 0;
		diagRadiusCalls = 0;
		diagRadiusWrites = 0;
	}

	public static String diagLine() {
		return "converted=" + diagConverted + " setVisible=" + diagSetVisible + " setFogged=" + diagSetFogged
				+ " setMasked=" + diagSetMasked + " radiusCalls=" + diagRadiusCalls
				+ " radiusWrites=" + diagRadiusWrites;
	}

	public void convertVisibleToFogged() {
		for (int i = 0; i < this.fogOfWarBuffer.capacity(); i++) {
			if (this.fogOfWarBuffer.get(i) == 0) {
				this.fogOfWarBuffer.put(i, (byte) 127);
				if (DIAG) {
					diagConverted++;
				}
			}
			this.detectionBuffer.put(i, (byte) 0);
		}
	}

	public void setFogStateRadius(PathingGrid pathingGrid, float myX, float myY, float radius, CFogState state) {
		final float radSq = radius * radius;
		if (DIAG) {
			diagRadiusCalls++;
		}
		setVisible(pathingGrid.getFogOfWarIndexX(myX), pathingGrid.getFogOfWarIndexY(myY), state);

		for (int y = 0; y <= (int) Math.floor(radius); y += 128) {
			for (int x = 0; x <= (int) Math.floor(radius); x += 128) {
				final float distance = (x * x) + (y * y);
				if (distance <= radSq) {
					setVisible(pathingGrid.getFogOfWarIndexX(myX - x), pathingGrid.getFogOfWarIndexY(myY - y), state);
					setVisible(pathingGrid.getFogOfWarIndexX(myX - x), pathingGrid.getFogOfWarIndexY(myY + y), state);
					setVisible(pathingGrid.getFogOfWarIndexX(myX + x), pathingGrid.getFogOfWarIndexY(myY - y), state);
					setVisible(pathingGrid.getFogOfWarIndexX(myX + x), pathingGrid.getFogOfWarIndexY(myY + y), state);
					if (DIAG) {
						diagRadiusWrites += 4;
					}
				}
			}
		}
	}
}
