package com.etheller.warsmash.util;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;


import com.badlogic.gdx.Game;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Screen;
import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.viewer5.handlers.mdx.LightInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.W3xSceneLightManager;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;

/**
 * Read-only runtime inspection used to characterise "everything renders black"
 * style defects without guessing. It never mutates engine state.
 */
public final class RuntimeStateProbe {
	private RuntimeStateProbe() {
	}

	public static War3MapViewer currentViewer() {
		if (Gdx.app == null) {
			return null;
		}
		final com.badlogic.gdx.ApplicationListener listener = Gdx.app.getApplicationListener();
		if (!(listener instanceof Game)) {
			return null;
		}
		final Screen screen = ((Game) listener).getScreen();
		if (!(screen instanceof WarsmashGdxMapScreen)) {
			return null;
		}
		return ((WarsmashGdxMapScreen) screen).getViewer();
	}

	/** One-line summary of the state that decides whether the world is lit. */
	public static String describe() {
		final War3MapViewer viewer = currentViewer();
		if (viewer == null) {
			return "viewer=null";
		}
		final StringBuilder out = new StringBuilder(512);
		final CSimulation simulation = viewer.simulation;
		out.append("tick=").append(simulation == null ? -1 : simulation.getGameTurnTick());
		if (simulation != null) {
			out.append(" timeOfDay=").append(simulation.getGameTimeOfDay());
			out.append(" fogEnabled=").append(simulation.isFogEnabled());
			out.append(" fogMaskEnabled=").append(simulation.isFogMaskEnabled());
		}

		if (viewer.worldScene != null) {
			out.append(" fogSettings=").append(viewer.worldScene.fogSettings);
			if (viewer.worldScene.camera != null) {
				out.append(" camera=").append(viewer.worldScene.camera.location);
			}
		}

		// Light state: a zero terrain light count (or an all-black light record)
		// multiplies every lit surface by zero.
		try {
			final W3xSceneLightManager lightManager = (W3xSceneLightManager) viewer.worldScene.getLightManager();
			out.append(" terrainLightCount=").append(lightManager.getTerrainLightCount());
			out.append(" unitLightCount=").append(lightManager.getUnitLightCount());
			out.append(" terrainLightTextureH=").append(lightManager.getTerrainLightsTexture().getHeight());
		}
		catch (final RuntimeException e) {
			out.append(" terrainLightCount=<").append(e).append('>');
		}
		out.append(" dncTerrain=").append(viewer.dncTerrain == null ? "null" : describeFirstLight(viewer.dncTerrain.lights));

		// Fog of war state at the camera focus and at the player's first unit.
		if ((simulation != null) && (viewer.terrain != null)) {
			final PathingGrid grid = simulation.getPathingGrid();
			final CPlayerFogOfWar fog = viewer.terrain.getFogOfWarData();
			if ((grid != null) && (fog != null)) {
				out.append(" fogSize=").append(fog.getWidth()).append('x').append(fog.getHeight());
				out.append(" fogCounts=").append(describeFogCounts(fog));
				final float camX = viewer.worldScene.camera == null ? 0 : viewer.worldScene.camera.location.x;
				final float camY = viewer.worldScene.camera == null ? 0 : viewer.worldScene.camera.location.y;
				out.append(" fogAtCamera=").append(fogSample(grid, fog, camX, camY));
				final CUnit localUnit = firstLocalUnit(simulation, viewer.getLocalPlayerIndex());
				if (localUnit != null) {
					out.append(" localUnit=").append(localUnit.getHandleId()).append('@').append((int) localUnit.getX())
							.append(',').append((int) localUnit.getY());
					out.append(" fogAtLocalUnit=").append(fogSample(grid, fog, localUnit.getX(), localUnit.getY()));
				}
				else {
					out.append(" localUnit=none");
				}
				out.append(" minimapFogPlayer=").append(viewer.getLocalPlayerIndex());
				final com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer fogPlayer = simulation
						.getPlayer(viewer.getLocalPlayerIndex());
				if (fogPlayer != null) {
					out.append(" fogModifiers=").append(fogPlayer.describeFogModifiers());
				}
			}
		}
		return out.toString();
	}

	/** Raw fog buffer histogram: 0 = currently visible, 127 = explored but fogged, 255 = never seen. */
	private static String describeFogCounts(final CPlayerFogOfWar fog) {
		final ByteBuffer buffer = fog.getFogOfWarBuffer();
		int visible = 0;
		int fogged = 0;
		int masked = 0;
		for (int i = 0; i < buffer.capacity(); i++) {
			final int value = buffer.get(i) & 0xFF;
			if (value == 0) {
				visible++;
			}
			else if (value == 127) {
				fogged++;
			}
			else {
				masked++;
			}
		}
		return "visible=" + visible + ",fogged=" + fogged + ",masked=" + masked;
	}

	private static CUnit firstLocalUnit(final CSimulation simulation, final int localPlayerIndex) {
		for (final CUnit unit : simulation.getUnits()) {
			if ((unit.getPlayerIndex() == localPlayerIndex) && !unit.isBuilding()) {
				return unit;
			}
		}
		return null;
	}

	/** "raw/visual" fog bytes: 0 = visible, 127 = fogged, 255 = masked. */
	private static String fogSample(final PathingGrid grid, final CPlayerFogOfWar fog, final float x, final float y) {
		final int indexX = grid.getFogOfWarIndexX(x);
		final int indexY = grid.getFogOfWarIndexY(y);
		if ((indexX < 0) || (indexY < 0) || (indexX >= fog.getWidth()) || (indexY >= fog.getHeight())) {
			return "out-of-bounds(" + indexX + "," + indexY + ")";
		}
		final int index = (indexY * fog.getWidth()) + indexX;
		final ByteBuffer buffer = fog.getFogOfWarBuffer();
		if (index >= buffer.capacity()) {
			return "out-of-buffer(" + index + "/" + buffer.capacity() + ")";
		}
		final int raw = buffer.get(index) & 0xFF;
		final int visual = currentViewer().terrain.getVisualFogByte(index) & 0xFF;
		return raw + "/" + visual;
	}

	private static String describeFirstLight(final java.util.List<LightInstance> lights) {
		if ((lights == null) || lights.isEmpty()) {
			return "noLights";
		}
		final FloatBuffer buffer = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
		try {
			lights.get(0).bind(0, buffer);
			return String.format(java.util.Locale.ROOT,
					"type=%.0f color=(%.3f,%.3f,%.3f) intensity=%.3f ambient=(%.3f,%.3f,%.3f) ambientIntensity=%.3f",
					buffer.get(4), buffer.get(8), buffer.get(9), buffer.get(10), buffer.get(11), buffer.get(12),
					buffer.get(13), buffer.get(14), buffer.get(15));
		}
		catch (final RuntimeException e) {
			return "bindFailed(" + e + ")";
		}
	}
}
