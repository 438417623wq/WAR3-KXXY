package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.input.touch.RtsOverlayState;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CCameraField;

public final class GameCameraManager extends CameraManager {
	private static final float TWO_PI = (float) Math.PI * 2;
	private static final CameraRates INFINITE_CAMERA_RATES = new CameraRates(Float.POSITIVE_INFINITY,
			Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
			Float.POSITIVE_INFINITY);

	/**
	 * Camera currently receiving touch input from the in-app control overlay. The
	 * overlay lives on the Android UI thread while the camera is stepped on the GL
	 * thread, so callers only ever enqueue deltas here; they are drained once per
	 * {@link #updateCamera()} on the GL thread.
	 */
	private static volatile GameCameraManager activeCamera;

	private float queuedPanX;
	private float queuedPanY;
	private int queuedZoomSteps;
	/** Absolute view zoom multiplier: 1 = the preset distance, 2 = twice as close. */
	private float zoomScale = 1f;
	/** Pending zoom multiplier from the overlay; negative means "nothing queued". */
	private float queuedZoomScale = -1f;
	/**
	 * How far the eye sits from the map's own distance, from the RTS overlay's pinch and its panel slider. 1 is the
	 * map's view, below it the eye is pulled back to show more, above it the eye moves in. Smoothed so a pinch does
	 * not jump the picture.
	 */
	private float liveViewZoom = 1f;
	private final CameraPreset[] presets;
	private final CameraSetup[] presetCameras;
	private final CameraSetup[] presetCamerasInsert;
	private final CameraSetup[] presetCamerasDelete;
	private final CameraRates cameraRates;
	public final CameraPanControls cameraPanControls;
	private Rectangle cameraBounds;
	private int currentPreset = 0;
	private float fov;
	private float targetZOffset = 0.0f;
	private RenderUnit targetControllerUnit;
	private float targetControllerXOffset;
	private float targetControllerYOffset;
	private boolean targetControllerInheritOrientation;
	private CustomCameraSetup customSetup;
	private CameraRates customCameraRates;
	private Vector2 panDestination;
	private Vector2 panRate;
	private Float zOffsetDestination;
	private float zOffsetRate;

	public GameCameraManager(final CameraPreset[] presets, final CameraRates cameraRates) {
		this.presets = presets;
		this.cameraRates = new CameraRates(cameraRates.aoa, cameraRates.fov, cameraRates.rotation * 3,
				cameraRates.distance, cameraRates.forward, cameraRates.strafe);
		this.cameraPanControls = new CameraPanControls();

		this.presetCameras = new CameraSetup[presets.length];
		this.presetCamerasInsert = new CameraSetup[presets.length];
		this.presetCamerasDelete = new CameraSetup[presets.length];
		for (int i = 0; i < presets.length; i++) {
			this.presetCameras[i] = getSetup(presets[i], false, false);
			this.presetCamerasInsert[i] = getSetup(presets[i], true, false);
			this.presetCamerasDelete[i] = getSetup(presets[i], false, true);
		}
	}

	private CameraSetup getSetup(final CameraPreset preset, final boolean insert, final boolean delete) {
		return new CameraSetup(preset.getAoa(), preset.getFov(), preset.getRotation(insert, delete), 0,
				Math.max(1200, preset.getDistance()), preset.getFarZ(), preset.getNearZ(), preset.getHeight());
	}

	public void setCameraBounds(final Rectangle cameraBounds) {
		this.cameraBounds = cameraBounds;
	}

	/** Registers the live game camera used by the mobile control overlay. */
	public static void setActiveCamera(final GameCameraManager camera) {
		activeCamera = camera;
	}

	/** Unregisters only if the caller still owns the slot, so a later camera is not clobbered. */
	public static void clearActiveCamera(final GameCameraManager camera) {
		if (activeCamera == camera) {
			activeCamera = null;
		}
	}

	public static GameCameraManager getActiveCamera() {
		return activeCamera;
	}

	/**
	 * Queues a camera pan expressed in screen pixels (x right, y down) for the
	 * active camera. Safe to call from any thread; the delta is consumed by the
	 * next camera update on the GL thread and clamped to the map bounds.
	 */
	public static void queueScreenPan(final float dx, final float dy) {
		final GameCameraManager camera = activeCamera;
		if (camera == null || !Float.isFinite(dx) || !Float.isFinite(dy)) {
			return;
		}
		synchronized (camera) {
			camera.queuedPanX += dx;
			camera.queuedPanY += dy;
		}
	}

	/** Queues a discrete zoom step (positive = closer) for the active camera. */
	public static void queueZoom(final int steps) {
		final GameCameraManager camera = activeCamera;
		if (camera == null || steps == 0) {
			return;
		}
		synchronized (camera) {
			camera.queuedZoomSteps += steps;
		}
	}

	/**
	 * Queues an absolute zoom multiplier for the active camera. 1 keeps the preset
	 * distance, 2 halves it (twice as close), 0.5 doubles it. The distance is
	 * re-derived every frame and eased by {@link CameraRates#distance}, so dragging
	 * a slider produces a smooth dolly instead of a jump.
	 */
	public static void queueZoomScale(final float scale) {
		final GameCameraManager camera = activeCamera;
		if ((camera == null) || !Float.isFinite(scale) || (scale <= 0f)) {
			return;
		}
		synchronized (camera) {
			camera.queuedZoomScale = Math.max(0.35f, Math.min(3f, scale));
		}
	}

	/** Current effective zoom multiplier, for UI read-back. */
	public static float getZoomScale() {
		final GameCameraManager camera = activeCamera;
		return camera == null ? 1f : camera.zoomScale;
	}

	/**
	 * Converts a screen-pixel drag into a world-space camera target movement.
	 * Screen up always moves the camera up the map, screen right always moves it
	 * right, independent of the current camera rotation.
	 */
	private void applyQueuedCameraInput() {
		final float dx;
		final float dy;
		final int zoom;
		final float zoomScale;
		synchronized (this) {
			dx = this.queuedPanX;
			dy = this.queuedPanY;
			zoom = this.queuedZoomSteps;
			zoomScale = this.queuedZoomScale;
			this.queuedPanX = 0;
			this.queuedPanY = 0;
			this.queuedZoomSteps = 0;
			this.queuedZoomScale = -1f;
		}
		if (zoomScale > 0f) {
			this.zoomScale = zoomScale;
		}
		if (zoom != 0) {
			scrolled(zoom);
		}
		if ((dx == 0) && (dy == 0)) {
			return;
		}
		// A camera locked to a unit is re-derived from that unit every frame, so a
		// pan would be discarded; ignore it instead of fighting the lock.
		if (this.targetControllerUnit != null) {
			return;
		}
		final float scale = getWorldUnitsPerPixel();
		final float cos = (float) Math.cos(this.horizontalAngle);
		final float sin = (float) Math.sin(this.horizontalAngle);
		this.target.x += ((dx * cos) + (dy * sin)) * scale;
		this.target.y += ((dx * sin) - (dy * cos)) * scale;
		clampTargetToBounds();
		clearPan();
	}

	/** Vertical world span of the viewport divided by its pixel height. */
	private float getWorldUnitsPerPixel() {
		final int height = Math.max(1, Gdx.graphics.getHeight());
		final float halfFov = Math.max(0.08f, Math.min(1.2f, this.fov * 0.5f));
		final float worldHeight = 2f * Math.max(1f, this.distance) * (float) Math.tan(halfFov);
		final float scale = worldHeight / height;
		if (!Float.isFinite(scale)) {
			return 1f;
		}
		return Math.max(0.2f, Math.min(4f, scale));
	}

	private void clampTargetToBounds() {
		if (this.cameraBounds == null) {
			return;
		}
		if (this.target.x < this.cameraBounds.x) {
			this.target.x = this.cameraBounds.x;
		}
		if (this.target.y < this.cameraBounds.y) {
			this.target.y = this.cameraBounds.y;
		}
		if (this.target.x > (this.cameraBounds.x + this.cameraBounds.width)) {
			this.target.x = this.cameraBounds.x + this.cameraBounds.width;
		}
		if (this.target.y > (this.cameraBounds.y + this.cameraBounds.height)) {
			this.target.y = this.cameraBounds.y + this.cameraBounds.height;
		}
	}

	@Override
	public void updateCamera() {
		applyQueuedCameraInput();
		final CameraSetup setup = getCurrentSetup();
		final CameraRates cameraRate = getCurrentRates();
		updateCamera(setup, cameraRate);
		if (this.panDestination != null) {
			this.target.x = applyAtRate(this.target.x, this.panDestination.x, this.panRate.x);
			this.target.y = applyAtRate(this.target.y, this.panDestination.y, this.panRate.y);
		}
	}

	private CameraRates getCurrentRates() {
		if (this.customCameraRates != null) {
			return this.customCameraRates;
		}
		return this.cameraRates;
	}

	private CameraSetup getCurrentSetup() {
		CameraSetup setup;
		if (this.customSetup != null) {
			setup = this.customSetup;
		}
		else if (this.cameraPanControls.insertDown && !this.cameraPanControls.deleteDown) {
			setup = this.presetCamerasInsert[this.currentPreset];
		}
		else if (!this.cameraPanControls.insertDown && this.cameraPanControls.deleteDown) {
			setup = this.presetCamerasDelete[this.currentPreset];
		}
		else {
			setup = this.presetCameras[this.currentPreset];
		}
		return setup;
	}

	private void updateCamera(final CameraSetup cameraPreset, final CameraRates cameraRate) {
		this.quatHeap2.idt();
		this.quatHeap.idt();
		final float newHorizontalAngle;
		if (this.targetControllerInheritOrientation && (this.targetControllerUnit != null)) {
			newHorizontalAngle = this.targetControllerUnit.getFacing();
		}
		else {
			newHorizontalAngle = (float) Math.toRadians(cameraPreset.getRotation() - 90);
		}
		this.horizontalAngle = applyAtRateAngle(this.horizontalAngle, newHorizontalAngle,
				(float) Math.toRadians(cameraRate.rotation));
		this.quatHeap.setFromAxisRad(0, 0, 1, this.horizontalAngle);
		this.distance = applyAtRate(this.distance, cameraPreset.getDistance() / Math.max(0.2f, this.zoomScale),
				cameraRate.distance);
		this.verticalAngle = applyAtRateAngle(this.verticalAngle, (float) Math.toRadians(cameraPreset.getAoa() - 270),
				(float) Math.toRadians(cameraRate.aoa));
		this.quatHeap2.setFromAxisRad(1, 0, 0, this.verticalAngle);
		this.quatHeap.mul(this.quatHeap2);

		// The overlay's zoom pulls the eye back along its own line of sight, so the target stays put and the player
		// sees more of the map instead of stepping through the presets the map happens to define. The distance field
		// itself is left alone, because scripts read it as the camera's field.
		final float viewZoom = updateViewZoom();
		final float eyeDistance = this.distance * viewZoom;
		this.position.set(0, 0, 1);
		this.quatHeap.transform(this.position);
		this.position.nor();
		this.position.scl(eyeDistance);
		this.position = this.position.add(this.target);
		this.fov = applyAtRate(this.fov, (float) Math.toRadians(cameraPreset.getFov() / 2),
				(float) Math.toRadians(cameraRate.fov));
		// Pulling the eye back would put the far edge of the map past the preset's far plane, so the plane follows.
		this.camera.perspective(this.fov, this.camera.getAspect(), cameraPreset.getNearZ(),
				cameraPreset.getFarZ() * Math.max(1f, viewZoom));

		this.camera.moveToAndFace(this.position, this.target, this.worldUp);
	}

	/**
	 * Moves the eye's distance towards the one the overlay asks for. A fixed share per second rather than a rate in
	 * units: a big pull and a small one settle in the same time, which is what makes a pinch feel attached to the
	 * fingers.
	 */
	private float updateViewZoom() {
		final float target = RtsOverlayState.get().viewZoom();
		final float deltaTime = Gdx.graphics == null ? 0.016f : Math.min(0.1f, Gdx.graphics.getDeltaTime());
		if (Math.abs(target - this.liveViewZoom) > 0.0005f) {
			this.liveViewZoom += (target - this.liveViewZoom) * Math.min(1f, deltaTime * 14f);
		}
		else {
			this.liveViewZoom = target;
		}
		return this.liveViewZoom;
	}

	public static float applyAtRate(final float oldValue, final float newValue, float rate) {		rate *= Gdx.graphics.getDeltaTime();
		final float deltaDistance = newValue - oldValue;
		if (Math.abs(deltaDistance) < rate) {
			return newValue;
		}
		else {
			return oldValue + (Math.signum(deltaDistance) * rate);
		}
	}

	public static float applyAtRateAngle(final float oldValue, final float newValue, float rate) {
		rate *= Gdx.graphics.getDeltaTime();
		final float deltaDistance = shortestAngleDelta(oldValue, newValue);
		if (Math.abs(deltaDistance) <= rate) {
			return oldValue + deltaDistance;
		}
		return oldValue + Math.signum(deltaDistance) * rate;
	}

	private static float shortestAngleDelta(final float from, final float to) {
		float delta = (to - from) % TWO_PI;
		if (delta > Math.PI) delta -= TWO_PI;
		if (delta < -Math.PI) delta += TWO_PI;
		return delta;
	}

	public void restoreSnapshot(final float[] state) {
		if(state==null||state.length!=6)throw new IllegalArgumentException("Invalid camera snapshot");
		clearPan();this.targetControllerUnit=null;this.targetControllerInheritOrientation=false;
		final CameraSetup previous=getCurrentSetup();
		this.customSetup=new CustomCameraSetup((float)Math.toDegrees(state[4])+270, previous.getFov(),
				(float)Math.toDegrees(state[3])+90, 0, state[5], previous.getFarZ(), previous.getNearZ(), previous.getHeight());
		this.customCameraRates=CameraRates.INFINITY;
		this.target.set(state[0],state[1],state[2]);this.horizontalAngle=state[3];this.verticalAngle=state[4];this.distance=state[5];
		// The snapshot already carries an absolute distance; do not scale it again.
		this.zoomScale = 1f;
		updateCamera();
	}

	public void resize(final Rectangle viewport) {
		this.camera.viewport(viewport);
	}

	public void applyVelocity(final float deltaTime, boolean up, boolean down, boolean left, boolean right) {
		if (this.targetControllerUnit != null) {
			this.target.x = this.targetControllerUnit.getX() + this.targetControllerXOffset;
			this.target.y = this.targetControllerUnit.getY() + this.targetControllerYOffset;
		}
		else {
			final float velocityX;
			final float velocityY;
			up |= this.cameraPanControls.up;
			down |= this.cameraPanControls.down;
			left |= this.cameraPanControls.left;
			right |= this.cameraPanControls.right;
			if (up) {
				if (down) {
					velocityY = 0;
				}
				else {
					velocityY = this.cameraRates.forward;
					clearPan();
				}
			}
			else if (down) {
				velocityY = -this.cameraRates.forward;
				clearPan();
			}
			else {
				velocityY = 0;
			}
			if (right) {
				if (left) {
					velocityX = 0;
				}
				else {
					velocityX = this.cameraRates.strafe;
					clearPan();
				}
			}
			else if (left) {
				velocityX = -this.cameraRates.strafe;
				clearPan();
			}
			else {
				velocityX = 0;
			}
			final float configuredSpeed = com.etheller.warsmash.util.GameSettings.get().cameraScrollSpeed;
			final float speed = Float.isFinite(configuredSpeed) ? Math.max(0.25f, Math.min(2.5f, configuredSpeed)) : 1f;
			this.target.add(velocityX * deltaTime * speed, velocityY * deltaTime * speed, 0);
		}
		clampTargetToBounds();
	}

	private void clearPan() {
		this.panDestination = null;
		this.panRate = null;
		this.zOffsetDestination = null;
	}

	public void updateTargetZ(final float groundHeight) {
		this.target.z = groundHeight + this.presets[this.currentPreset].getHeight() + this.targetZOffset;
	}

	public void scrolled(final int amount) {
		this.currentPreset -= amount;
		if (this.currentPreset < 0) {
			this.currentPreset = 0;
		}
		if (this.currentPreset >= this.presets.length) {
			this.currentPreset = this.presets.length - 1;
		}
		clearCustomSetup();
	}

	public boolean keyDown(final int keycode) {
		if (keycode == Input.Keys.LEFT) {
			this.cameraPanControls.left = true;
			return true;
		}
		else if (keycode == Input.Keys.RIGHT) {
			this.cameraPanControls.right = true;
			return true;
		}
		else if (keycode == Input.Keys.DOWN) {
			this.cameraPanControls.down = true;
			return true;
		}
		else if (keycode == Input.Keys.UP) {
			this.cameraPanControls.up = true;
			return true;
		}
		else if (keycode == Input.Keys.INSERT) {
			this.cameraPanControls.insertDown = true;
			clearCustomSetup();
			return true;
		}
		else if (keycode == Input.Keys.FORWARD_DEL) {
			this.cameraPanControls.deleteDown = true;
			clearCustomSetup();
			return true;
		}
		return false;
	}

	public boolean keyUp(final int keycode) {
		if (keycode == Input.Keys.LEFT) {
			this.cameraPanControls.left = false;
			return true;
		}
		else if (keycode == Input.Keys.RIGHT) {
			this.cameraPanControls.right = false;
			return true;
		}
		else if (keycode == Input.Keys.DOWN) {
			this.cameraPanControls.down = false;
			return true;
		}
		else if (keycode == Input.Keys.UP) {
			this.cameraPanControls.up = false;
			return true;
		}
		else if (keycode == Input.Keys.INSERT) {
			this.cameraPanControls.insertDown = false;
			clearCustomSetup();
			return true;
		}
		else if (keycode == Input.Keys.FORWARD_DEL) {
			this.cameraPanControls.deleteDown = false;
			clearCustomSetup();
			return true;
		}
		return false;
	}

	private void clearCustomSetup() {
		this.customSetup = null;
		this.customCameraRates = null;
		clearPan();
	}

	public Rectangle getCameraBounds() {
		return this.cameraBounds;
	}

	public void setTargetController(final RenderUnit targetControllerUnit, final float xoffset, final float yoffset,
			final boolean inheritOrientation) {
		this.targetControllerUnit = targetControllerUnit;
		this.targetControllerXOffset = xoffset;
		this.targetControllerYOffset = yoffset;
		this.targetControllerInheritOrientation = inheritOrientation;

	}

	public RenderUnit getTargetControllerUnit() {
		return this.targetControllerUnit;
	}

	public void setTargetZOffset(final float targetZOffset) {
		this.zOffsetDestination = null;
		this.targetZOffset = targetZOffset;
	}

	public void setTargetZOffset(float targetZOffset, float duration) {
		final float rate = Math.abs((targetZOffset - this.targetZOffset) / duration);
		this.zOffsetDestination = targetZOffset;
		this.zOffsetRate = rate;
	}

	public void setField(final CCameraField field, final float value, final float duration) {
		if (field == null || !Float.isFinite(value) || !Float.isFinite(duration)) {
			return;
		}
		final CameraSetup current = getCurrentSetup();
		final CustomCameraSetup setup = new CustomCameraSetup(current.getAoa(), current.getFov(),
				current.getRotation(), current.getRoll(), current.getDistance(), current.getFarZ(),
				current.getNearZ(), current.getHeight());
		setup.setDestPositionX(this.target.x);
		setup.setDestPositionY(this.target.y);
		setup.setField(field, value);
		this.customSetup = setup;
		if (field == CCameraField.ZOFFSET) {
			if (duration > 0) {
				setTargetZOffset(value, duration);
			}
			else {
				setTargetZOffset(value);
			}
		}
		// Several SetCameraField calls in the same trigger must keep earlier fields
		// moving. Derive rates from the rendered state, not the previous destination.
		if (duration > 0) {
			this.customCameraRates = new CameraRates(
					Math.abs((float) Math.toDegrees(shortestAngleDelta(this.verticalAngle,
							(float) Math.toRadians(setup.getAoa() - 270)))) / duration,
					Math.abs(setup.getFov() / 2 - (float) Math.toDegrees(this.fov)) / duration,
					Math.abs((float) Math.toDegrees(shortestAngleDelta(this.horizontalAngle,
							(float) Math.toRadians(setup.getRotation() - 90)))) / duration,
					Math.abs(setup.getDistance() / Math.max(0.2f, this.zoomScale) - this.distance) / duration,
					this.cameraRates.forward, this.cameraRates.strafe);
		}
		else {
			this.customCameraRates = CameraRates.INFINITY;
		}
	}

	public float getField(final CCameraField field) {
		return field == null ? 0f : getCurrentSetup().getField(field);
	}

	public void applyCameraSetupForceDuration(final CustomCameraSetup cameraSetup, final boolean doPan,
			final float forceDuration) {
		final CameraSetup previousSetup = getCurrentSetup();
		this.customSetup = cameraSetup;
		if (forceDuration > 0) {
			final float aoaRate = (cameraSetup.getAoa() - previousSetup.getAoa()) / forceDuration;
			final float fovRate = (cameraSetup.getFov() - previousSetup.getFov()) / forceDuration;
			final float rotationRate = (cameraSetup.getRotation() - previousSetup.getRotation()) / forceDuration;
			final float distanceRate = (cameraSetup.getDistance() - previousSetup.getDistance()) / forceDuration;
			this.customCameraRates = new CameraRates(Math.abs(aoaRate), Math.abs(fovRate), Math.abs(rotationRate),
					Math.abs(distanceRate), this.cameraRates.forward, this.cameraRates.strafe);
			if (doPan) {
				panToTimed(cameraSetup.getDestPositionX(), cameraSetup.getDestPositionY(), forceDuration);
			}
		}
		else {
			updateCamera(this.customSetup, CameraRates.INFINITY);
			if (doPan) {
				setTarget(cameraSetup.getDestPositionX(), cameraSetup.getDestPositionY());
			}
		}
	}

	public void applyCameraSetup(CustomCameraSetup cameraSetup, boolean doPan, boolean panTimed) {
		this.customSetup = cameraSetup;
		if (doPan) {
			if (panTimed) {
				panTo(cameraSetup.getDestPositionX(), cameraSetup.getDestPositionY());
			}
			else {
				setTarget(cameraSetup.getDestPositionX(), cameraSetup.getDestPositionY());
			}
		}
	}

	public void resetToGameCamera(float duration) {
		final CameraSetup previousSetup = getCurrentSetup();
		clearCustomSetup();
		if (duration == 0) {
			this.customCameraRates = new CameraRates(9999, 9999, 9999, 9999, this.cameraRates.forward,
					this.cameraRates.strafe);
		}
		else {
			final CameraSetup cameraSetup = getCurrentSetup();
			final float aoaRate = (cameraSetup.getAoa() - previousSetup.getAoa()) / duration;
			final float fovRate = (cameraSetup.getFov() - previousSetup.getFov()) / duration;
			float rotationDistance = Math.abs(cameraSetup.getRotation() - previousSetup.getRotation());
			rotationDistance = Math.min(rotationDistance, TWO_PI - rotationDistance);
			final float rotationRate = rotationDistance / duration;
			final float distanceRate = (cameraSetup.getDistance() - previousSetup.getDistance()) / duration;
			this.customCameraRates = new CameraRates(Math.abs(aoaRate), Math.abs(fovRate), Math.abs(rotationRate),
					Math.abs(distanceRate), this.cameraRates.forward, this.cameraRates.strafe);
		}
	}

	public void panToTimed(float x, float y, float duration) {
		if (duration == 0) {
			setTarget(x, y);
		}
		else {
			this.panDestination = new Vector2(x, y);
			final float yRate = (y - this.target.y) / duration;
			final float xRate = (x - this.target.x) / duration;
			this.panRate = new Vector2(Math.abs(xRate), Math.abs(yRate));
		}
	}

	private void setTarget(float x, float y) {
		this.target.x = x;
		this.target.y = y;
	}

	public void panTo(float x, float y) {
		clearPan();
		this.panDestination = new Vector2(x, y);
		this.panRate = new Vector2(this.cameraRates.strafe, this.cameraRates.forward);
	}
}