package com.etheller.interpreter.ast.debug;

import java.util.List;
import com.etheller.interpreter.ast.execution.JassStackFrame;
import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.execution.instruction.JassInstruction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;

/** Read-only, opt-in tracing. Does not schedule, skip or catch script execution. */
public final class JassDiagnostics {
    private static final String FILTER = System.getProperty("warsmash.diag.jassTrace", "");
    public static final boolean ENABLED = !FILTER.isEmpty();
    public static final boolean STATEMENTS = Boolean.getBoolean("warsmash.diag.jassTraceStmt");
    private JassDiagnostics() { }

    public static String threadId(JassThread thread) {
        return thread == null ? "none" : Integer.toHexString(System.identityHashCode(thread));
    }
    public static String function(JassThread thread) {
        if (thread != null) {
            for (JassStackFrame frame = thread.stackFrame; frame != null; frame = frame.stackBase) {
                if (frame.functionNameMetaData != null) return frame.functionNameMetaData.getName();
            }
        }
        return "<unknown>";
    }
    public static boolean matches(JassThread thread) {
        if (!ENABLED) return false;
        if ("all".equals(FILTER) || "*".equals(FILTER)) return true;
        for (JassThread parent = thread; parent != null; parent = parent.parent) {
            if (FILTER.equals(threadId(parent))) return true;
            for (JassStackFrame frame = parent.stackFrame; frame != null; frame = frame.stackBase) {
                if (frame.functionNameMetaData != null && frame.functionNameMetaData.getName().contains(FILTER)) return true;
            }
        }
        return false;
    }
    public static String context(GlobalScope scope, TriggerExecutionScope triggerScope) {
        JassThread thread = scope.getCurrentThread();
        Object trigger = triggerScope == null ? null : triggerScope.getTriggeringTrigger();
        return "thread=" + threadId(thread) + " function=" + function(thread)
                + " trigger=" + scope.describeHandleForDiagnostics(trigger);
    }
    public static void nativeCall(String name, List<JassValue> arguments, GlobalScope scope,
            TriggerExecutionScope triggerScope) {
        if (!matches(scope.getCurrentThread())) return;
        StringBuilder out = new StringBuilder("[War3Jass] ").append(context(scope, triggerScope))
                .append(" native=").append(name).append(" args=[");
        for (int i = 0; i < arguments.size(); i++) {
            if (i != 0) out.append(", ");
            JassValue argument = arguments.get(i);
            String value;
            if (argument instanceof HandleJassValue) {
                HandleJassValue handle = (HandleJassValue) argument;
                Object object = handle.getJavaValue();
                value = handle.getType().getName() + ":" + (object == null ? "null"
                        : object instanceof CHandle ? ((CHandle) object).getHandleId() : object.getClass().getSimpleName());
            }
            else if (argument instanceof com.etheller.interpreter.ast.value.StringJassValue)
                value = String.valueOf(((com.etheller.interpreter.ast.value.StringJassValue) argument).getValue());
            else value = String.valueOf(argument);
            value = value.replace('\n', ' ').replace('\r', ' ');
            out.append(value.length() > 180 ? value.substring(0, 180) + "..." : value);
        }
        System.out.println(out.append(']'));
    }
    public static void instruction(JassThread thread, int instructionPtr, JassInstruction instruction) {
        if (STATEMENTS && (!ENABLED || matches(thread))) {
            System.out.println("[War3JassStmt] thread=" + threadId(thread) + " function=" + function(thread)
                    + " instruction=" + instructionPtr + " sourceLine="
                    + (thread.stackFrame == null ? -1 : thread.stackFrame.debugLineNo)
                    + " opcode=" + instruction.getClass().getSimpleName());
        }
    }
}
