package com.etheller.warsmash.viewer5;

import com.badlogic.gdx.audio.Sound;
import com.etheller.warsmash.viewer5.gl.Extensions;

public class AudioBufferSource {
	public Sound buffer;
	public com.etheller.warsmash.util.AudioSettings.Category category = com.etheller.warsmash.util.AudioSettings.Category.EFFECT;
	private AudioPanner panner;

	public void connect(final AudioPanner panner) {
		this.panner = panner;
	}

	public long start(final int value, final float volume, final float pitch, final boolean looping) {
		if (this.buffer != null) {
			if (!this.panner.listener.is3DSupported() || this.panner.isWithinListenerDistance()) {
				final long id = Extensions.audio.play(this.buffer, com.etheller.warsmash.util.AudioSettings.volume(volume, this.category), pitch, this.panner.x, this.panner.y, this.panner.z,
						this.panner.listener.is3DSupported(), this.panner.maxDistance, this.panner.refDistance,
						looping);
				com.etheller.warsmash.util.AudioSettings.track(this.buffer, id, volume, this.category, looping);
				return id;
			}
		}
		return -1;
	}
}
