import java.lang.reflect.Field;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraPreset;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraRates;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CCameraField;

public final class ScenarioCameraTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        CameraPreset preset = new CameraPreset(304, 70, 90, 90, 90, 1650, 5000, 100, 0, 0, 0);
        GameCameraManager camera = new GameCameraManager(new CameraPreset[] { preset },
                new CameraRates(180, 180, 180, 2000, 1000, 1000));
        camera.target = new Vector3(100, 200, 0);
        camera.distance = 1650;
        camera.verticalAngle = (float) Math.toRadians(34);
        camera.horizontalAngle = 0;
        camera.setField(CCameraField.TARGET_DISTANCE, 2200, 1);
        camera.setField(CCameraField.ANGLE_OF_ATTACK, 290, 1);
        camera.setField(CCameraField.ROLL, 0, 1);
        camera.setField(CCameraField.ROTATION, 110, 1);
        check(camera.getField(CCameraField.TARGET_DISTANCE) == 2200, "later camera fields erased distance");
        check(camera.getField(CCameraField.ANGLE_OF_ATTACK) == 290, "later camera fields erased angle");
        check(camera.getField(CCameraField.ROTATION) == 110, "rotation not stored");
        Field ratesField = GameCameraManager.class.getDeclaredField("customCameraRates");
        ratesField.setAccessible(true);
        CameraRates rates = (CameraRates) ratesField.get(camera);
        check(rates.distance > 0 && rates.aoa > 0 && rates.rotation > 0,
                "four camera calls in one trigger must continue every pending transition");
        check(camera.target.x == 100 && camera.target.y == 200, "field update panned camera");
        check(preset.getDistance() == 1650 && preset.getAoa() == 304, "map fields changed normal camera preset");
        camera.setField(CCameraField.TARGET_DISTANCE, Float.NaN, 1);
        check(camera.getField(CCameraField.TARGET_DISTANCE) == 2200, "non-finite camera value accepted");
        camera.setField(CCameraField.TARGET_DISTANCE, 1800, 0);
        rates = (CameraRates) ratesField.get(camera);
        check(Float.isInfinite(rates.distance), "instant field change must not retain old transition rate");
        camera.horizontalAngle = 0;
        camera.setField(CCameraField.ROTATION, 500, 3);
        rates = (CameraRates) ratesField.get(camera);
        check(Math.abs(rates.rotation - 50f / 3) < 0.001f, "victory rotation must use the shortest angle across a full turn");
        com.badlogic.gdx.Gdx.graphics = (com.badlogic.gdx.Graphics) java.lang.reflect.Proxy.newProxyInstance(
                ScenarioCameraTest.class.getClassLoader(), new Class<?>[] { com.badlogic.gdx.Graphics.class },
                (proxy, method, values) -> method.getName().equals("getDeltaTime") ? 1f : null);
        float firstStep = GameCameraManager.applyAtRateAngle(0, (float) Math.toRadians(410), (float) Math.toRadians(50f / 3));
        check(Math.abs(Math.toDegrees(firstStep) - 50f / 3) < 0.001f, "multi-turn target jumped instead of interpolating");
        com.badlogic.gdx.Gdx.graphics = null;
        System.out.println("ScenarioCameraTest PASS");
    }
}
