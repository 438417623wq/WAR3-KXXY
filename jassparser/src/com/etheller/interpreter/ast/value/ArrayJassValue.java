package com.etheller.interpreter.ast.value;

import java.util.Arrays;

import com.etheller.interpreter.ast.debug.JassException;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.util.JassSettings;
import com.etheller.interpreter.ast.value.visitor.JassTypeGettingValueVisitor;

public class ArrayJassValue implements JassValue {
	private static final JassValue[] EMPTY = new JassValue[0];
	private JassValue[] data = EMPTY;
	private final JassValue defaultValue;
	private final ArrayJassType type;

	public ArrayJassValue(final ArrayJassType type) {
		this.type = type;
		final JassType primitiveType = this.type.getPrimitiveType();

		// Keep the 1.27 branch's typed null defaults without allocating every slot.
		if (primitiveType == JassType.INTEGER) {
			this.defaultValue = IntegerJassValue.ZERO;
		}
		else if (primitiveType == JassType.REAL) {
			this.defaultValue = RealJassValue.ZERO;
		}
		else if (primitiveType == JassType.BOOLEAN) {
			this.defaultValue = BooleanJassValue.FALSE;
		}
		else {
			this.defaultValue = primitiveType.getNullValue();
		}
	}

	@Override
	public <TYPE> TYPE visit(final JassValueVisitor<TYPE> visitor) {
		return visitor.accept(this);
	}

	public void set(final GlobalScope globalScope, final int index, JassValue value) {
		final JassType primitiveType = this.type.getPrimitiveType();
		if (value == null) {
			if (primitiveType.isNullable()) {
				value = primitiveType.getNullValue();
			}
			else {
				throw new IllegalStateException(
						"Attempted to set " + this.type.getName() + " to null in array at index " + index + "!");
			}
		}
		final JassType valueType = value.visit(JassTypeGettingValueVisitor.getInstance());
		if (!primitiveType.isAssignableFrom(valueType)) {
			throw new IllegalStateException("Illegal type for assignment to " + primitiveType.getName() + " array: "
					+ (valueType == null ? "null" : valueType.getName()));
		}
		if ((index < 0) || (index >= JassSettings.MAX_ARRAY_SIZE)) {
			throw new JassException(globalScope, "Max jass array size exceeded",
					new ArrayIndexOutOfBoundsException(index));
		}
		if (index >= this.data.length) {
			final int oldLength = this.data.length;
			int newLength = Math.max(16, oldLength);
			while (newLength <= index) {
				newLength *= 2;
			}
			this.data = Arrays.copyOf(this.data, Math.min(newLength, JassSettings.MAX_ARRAY_SIZE));
			Arrays.fill(this.data, oldLength, this.data.length, this.defaultValue);
		}
		this.data[index] = value;
	}

	public JassValue get(final int index) {
		if ((index < 0) || (index >= JassSettings.MAX_ARRAY_SIZE)) {
			throw new ArrayIndexOutOfBoundsException(index);
		}
		return index < this.data.length ? this.data[index] : this.defaultValue;
	}

	/** Slots that may contain values; higher legal indices still read as defaults. */
	public int storedLength() {
		return this.data.length;
	}

	/** Release stored values when restoring a snapshot, including handle references. */
	public void clear() {
		this.data = EMPTY;
	}

	public ArrayJassType getType() {
		return this.type;
	}

}
