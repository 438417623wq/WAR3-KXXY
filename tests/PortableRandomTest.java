import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Random;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.floatcallbacks.ABFloatCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.floatcallbacks.ABCallbackRandomBoundedFloat;

/**
 * The bounded rolls must work on a plain java.util.Random, which is what older Android
 * runtimes and the headless fixtures provide: none of them has the RandomGenerator overloads.
 */
public final class PortableRandomTest {
    private static int checks;

    private static void check(final boolean value, final String message) {
        checks++;
        if (!value) {
            throw new AssertionError(message);
        }
    }

    private static CSimulation simulation() throws Exception {
        final Field singleton = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        final CSimulation game = (CSimulation) ((sun.misc.Unsafe) singleton.get(null)).allocateInstance(CSimulation.class);
        final Field seeded = CSimulation.class.getDeclaredField("seededRandom");
        seeded.setAccessible(true);
        seeded.set(game, new Random(1));
        return game;
    }

    public static void main(final String[] args) throws Exception {
        final CSimulation game = simulation();
        for (final float bound : new float[] { 1f, 0.25f, 6.2831855f, 1000f }) {
            float largest = 0f;
            for (int i = 0; i < 100000; i++) {
                final float value = game.nextRandomFloat(bound);
                check(value >= 0f && value < bound, "roll outside [0, " + bound + "): " + value);
                largest = Math.max(largest, value);
            }
            check(largest > bound * 0.99f, "rolls never approached the bound " + bound);
        }
        final CSimulation twin = simulation(), twinAgain = simulation();
        for (int i = 0; i < 1000; i++) {
            final float value = twin.nextRandomFloat(7f);
            check(value == twinAgain.nextRandomFloat(7f), "same seed produced a different roll");
        }

        // The JSON ability callback that crashed the Android build: unit-target chance rolls.
        final ABCallbackRandomBoundedFloat random = new ABCallbackRandomBoundedFloat();
        final Field boundField = ABCallbackRandomBoundedFloat.class.getDeclaredField("bound");
        boundField.setAccessible(true);
        boundField.set(random, new ABFloatCallback() {
            @Override
            public Float callback(final CSimulation g, final CUnit caster, final java.util.Map<String, Object> store,
                    final int castId) {
                return 0.3f;
            }
        });
        for (int i = 0; i < 10000; i++) {
            final Float value = random.callback(game, null, new HashMap<String, Object>(), 0);
            check(value != null && value >= 0f && value < 0.3f, "JSON random bound outside [0, 0.3): " + value);
        }
        System.out.println("PortableRandomTest PASS (" + checks + " checks): bounded rolls on java.util.Random stay in "
                + "range, are deterministic per seed, and the JSON random-bound callback works without RandomGenerator");
    }
}
