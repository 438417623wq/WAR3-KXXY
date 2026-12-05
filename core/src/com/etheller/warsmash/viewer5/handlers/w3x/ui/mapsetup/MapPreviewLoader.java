package com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup;

import java.io.IOException;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.ImageUtils.AnyExtensionImage;

/** Selects real artwork without treating the missing-texture placeholder as a preview. */
public final class MapPreviewLoader {
	private MapPreviewLoader() {
	}

	/** A custom cover takes priority; maps without one use their terrain minimap. */
	public static AnyExtensionImage loadImage(final DataSource source) {
		for (final String base : new String[] { "war3mapPreview", "war3mapMap" }) {
			try {
				if (!source.has(base + ".blp") && !source.has(base + ".tga") && !source.has(base + ".dds")) {
					continue;
				}
				final AnyExtensionImage image = ImageUtils.getAnyExtensionImageFixRGB(source, base + ".blp",
						"map preview");
				if ((image != null) && (image.getImageData() != null)) {
					return image;
				}
			}
			catch (final IOException | RuntimeException failure) {
				System.err.println("Unable to load map preview " + base + ": " + failure.getMessage());
			}
		}
		return null;
	}
}
