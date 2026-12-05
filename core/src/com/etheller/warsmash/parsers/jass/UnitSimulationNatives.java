package com.etheller.warsmash.parsers.jass;

import java.util.List;

import com.etheller.interpreter.ast.function.JassNativeManager;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;

public final class UnitSimulationNatives {
	private UnitSimulationNatives() {
	}

	public static void register(final JassNativeManager natives, final CSimulation simulation,
			final HandleJassType eventType) {
		natives.createNative("TriggerRegisterUnitInRange", (arguments, globalScope, triggerScope) -> {
			final Trigger trigger = object(arguments, 0);
			final CUnit center = object(arguments, 1);
			final float range = arguments.get(2).visit(RealJassValueVisitor.getInstance()).floatValue();
			final TriggerBooleanExpression filter = object(arguments, 3);
			return new HandleJassValue(eventType,
					simulation.registerUnitInRangeEvent(globalScope, trigger, center, range, filter));
		});
		natives.createNative("SetUnitPathing", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = object(arguments, 0);
			if (unit != null) {
				unit.setPathing(simulation, arguments.get(1).visit(BooleanJassValueVisitor.getInstance()));
			}
			return null;
		});
		natives.createNative("GetUnitDefaultMoveSpeed", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = object(arguments, 0);
			return new RealJassValue(unit == null ? 0 : unit.getUnitType().getSpeed());
		});
		natives.createNative("SuspendHeroXP", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = object(arguments, 0);
			final CAbilityHero hero = unit == null ? null : unit.getHeroData();
			if (hero != null) {
				hero.setXpSuspended(arguments.get(1).visit(BooleanJassValueVisitor.getInstance()));
			}
			return null;
		});
		natives.createNative("IsSuspendedXP", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = object(arguments, 0);
			final CAbilityHero hero = unit == null ? null : unit.getHeroData();
			return BooleanJassValue.of((hero != null) && hero.isXpSuspended());
		});
	}

	private static <T> T object(final List<JassValue> arguments, final int index) {
		final JassValue value = arguments.get(index);
		return value == null ? null : value.visit(ObjectJassValueVisitor.<T>getInstance());
	}
}
