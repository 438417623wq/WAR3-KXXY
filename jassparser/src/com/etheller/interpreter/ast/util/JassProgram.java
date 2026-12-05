package com.etheller.interpreter.ast.util;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

import com.etheller.interpreter.ast.definition.JassDefinitionBlock;
import com.etheller.interpreter.ast.definition.JassLibraryDefinitionBlock;
import com.etheller.interpreter.ast.definition.JassScopeDefinitionBlock;
import com.etheller.interpreter.ast.function.JassNativeManager;
import com.etheller.interpreter.ast.scope.DefaultScope;
import com.etheller.interpreter.ast.scope.GlobalScope;

public class JassProgram {
	public final GlobalScope globalScope = new GlobalScope();
	public final JassNativeManager jassNativeManager = new JassNativeManager();
	private IntFunction<String> mapStringResolver;

	/** Sets this program's map strings before parsing; null leaves literals unchanged. */
	public void setMapStringResolver(final IntFunction<String> mapStringResolver) {
		this.mapStringResolver = mapStringResolver;
	}

	/** Resolves a complete WTS reference once, before a string literal enters the AST. */
	public String resolveStringLiteral(final String literal) {
		if ((this.mapStringResolver == null) || (literal == null) || !literal.startsWith("TRIGSTR_")
				|| (literal.length() == 8)) {
			return literal;
		}
		int key = 0;
		for (int i = 8; i < literal.length(); i++) {
			final char digit = literal.charAt(i);
			if ((digit < '0') || (digit > '9')) {
				return literal;
			}
			final int value = digit - '0';
			if (key > ((Integer.MAX_VALUE - value) / 10)) {
				return literal;
			}
			key = (key * 10) + value;
		}
		final String resolved = this.mapStringResolver.apply(key);
		return resolved == null ? literal : resolved;
	}

	public final List<JassLibraryDefinitionBlock> libraries = new ArrayList<>();
    public final List<JassScopeDefinitionBlock> scopes = new ArrayList<>();
	public final List<JassDefinitionBlock> everythingElse = new ArrayList<>();

	public void initialize() {
		initialize(true);
	}

	/**
	 * @param runGlobalsInitializer false when appending a script to an already running program (for example
	 *                              {@code Preloader()} loading a {@code .pld}); replaying the generated globals
	 *                              initializer would reset every live global back to its declaration default.
	 */
	public void initialize(final boolean runGlobalsInitializer) {
		try {
			final DefaultScope defaultScope = new DefaultScope(this.globalScope);
		    JassLibraryDefinitionBlock.topologicalSort(libraries);
			for (final JassDefinitionBlock definitionBlock : this.everythingElse) {
				definitionBlock.define(defaultScope, this);
			}
			for (final JassDefinitionBlock definitionBlock : this.libraries) {
				definitionBlock.define(defaultScope, this);
			}
			for (final JassDefinitionBlock definitionBlock : this.scopes) {
				definitionBlock.define(defaultScope, this);
			}
			final Integer globalsInitializerFunctionPtr = this.globalScope
					.getUserFunctionInstructionPtr(GlobalScope.INIT_GLOBALS_AUTOGEN_FXN_NAME);
			if (runGlobalsInitializer && (globalsInitializerFunctionPtr != null)) {
				this.globalScope.runThreadUntilCompletion(this.globalScope.createThread(globalsInitializerFunctionPtr));
			}
			this.globalScope.resetGlobalInitialization();
		}
		finally {
			this.libraries.clear();
			this.everythingElse.clear();
			this.scopes.clear();
		}
	}

	public void addAll(final List<JassDefinitionBlock> blocks) {
		final List<JassDefinitionBlock> sortedBlocks = new ArrayList<>();

		for (final JassDefinitionBlock definitionBlock : blocks) {
			// TODO: change to visitor
			if (definitionBlock instanceof JassLibraryDefinitionBlock) {
				libraries.add((JassLibraryDefinitionBlock) definitionBlock);
			}
			else if (definitionBlock instanceof JassScopeDefinitionBlock) {
				scopes.add((JassScopeDefinitionBlock) definitionBlock);
			}
			else {
				everythingElse.add(definitionBlock);
			}
		}

	}

	public GlobalScope getGlobalScope() {
		return this.globalScope;
	}

	public GlobalScope getGlobals() {
		return this.globalScope;
	}

	public JassNativeManager getJassNativeManager() {
		return this.jassNativeManager;
	}
}
