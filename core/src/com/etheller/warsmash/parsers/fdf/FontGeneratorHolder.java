package com.etheller.warsmash.parsers.fdf;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.badlogic.gdx.utils.IntMap;

public class FontGeneratorHolder {
	private final FreeTypeFontGenerator generator;
	private final IntMap<BitmapFont> sizeToFont;
	private boolean disposed;

	public FontGeneratorHolder(final FreeTypeFontGenerator generator) {
		this.generator = generator;
		this.sizeToFont = new IntMap<>();
	}

	public BitmapFont generateFont(final FreeTypeFontParameter parameter) {
		if (this.disposed) throw new IllegalStateException("Font generator disposed");
		BitmapFont font = this.sizeToFont.get(parameter.size);
		if (font == null) {
			parameter.incremental = true; //enable incremental to support non-ascii characters like chinese when free-type fonts contains the char.
			font = this.generator.generateFont(parameter);
			this.sizeToFont.put(parameter.size, font);
		}
		return font;
	}

	public void dispose() {
		if (this.disposed) return;
		this.disposed = true;
		// Incremental BitmapFontData owns its glyph packer/atlas. Release fonts
		// while the generator face is still alive, then free the face itself.
		try {
			java.util.Set<BitmapFont> fonts = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
			for (BitmapFont font : this.sizeToFont.values()) fonts.add(font);
			for (BitmapFont font : fonts) font.dispose();
		} finally {
			this.sizeToFont.clear();
			this.generator.dispose();
		}
	}
}
