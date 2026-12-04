package com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound;

import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.utils.TimeUtils;
import com.etheller.warsmash.viewer5.AudioBufferSource;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.AudioPanner;
import com.etheller.warsmash.viewer5.gl.Extensions;

public class CSoundFilename implements CSound {
	private final Sound sound;
	private final boolean looping;
	private final boolean stopWhenOutOfRange;
	private final int fadeInRate;
	private final int fadeOutRate;
	private final AudioContext audioContext;
	private float x;
	private float y;
	private float z;
	private final float volume = 1.0f;
	private final float pitch = 1.0f;
	private final float minDistance = 99999;
	private final float distanceCutoff = 99999;
	private final String eaxSetting;
	private long lastStartTimestamp;
	private final com.etheller.warsmash.util.AudioSettings.Category category;
	/**
	 * The length of the file in seconds, read from its headers when the sound was created (0 when the
	 * file is missing or unreadable). Cached here because scripts ask for it on every wait.
	 */
	private final float fileDuration;

	public CSoundFilename(final Sound sound, final AudioContext audioContext, final boolean looping,
			final boolean stopWhenOutOfRange, final int fadeInRate, final int fadeOutRate, final String eaxSetting, final String fileName) {
		this(sound, audioContext, looping, stopWhenOutOfRange, fadeInRate, fadeOutRate, eaxSetting, fileName, -1f);
	}

	public CSoundFilename(final Sound sound, final AudioContext audioContext, final boolean looping,
			final boolean stopWhenOutOfRange, final int fadeInRate, final int fadeOutRate, final String eaxSetting,
			final String fileName, final float fileDuration) {
		this.category = com.etheller.warsmash.util.AudioSettings.categoryForPath(fileName);
		this.sound = sound;
		this.audioContext = audioContext;
		this.looping = looping;
		this.stopWhenOutOfRange = stopWhenOutOfRange;
		this.fadeInRate = fadeInRate;
		this.fadeOutRate = fadeOutRate;
		this.eaxSetting = eaxSetting;
		this.fileDuration = fileDuration;
	}

	public void setPosition(final float x, final float y, final float z) {
		this.x = x;
		this.y = y;
		this.z = z;

	}

	@Override
	public void start() {
		if (this.audioContext == null) {
			return;
		}
		final AudioPanner panner = this.audioContext.createPanner(this.stopWhenOutOfRange);
		final AudioBufferSource source = this.audioContext.createBufferSource();
		source.category = this.category;

		// Panner settings
		panner.setPosition(this.x, this.y, this.z);
		panner.setDistances(this.distanceCutoff, this.minDistance);
		panner.connect(this.audioContext.destination);

		// Source.
		source.buffer = this.sound;
		source.connect(panner);

		// Make a sound.
		source.start(0, this.volume, this.pitch, this.looping);

		this.lastStartTimestamp = TimeUtils.millis();
	}

	@Override
	public float getPredictedDuration() {
		// Prefer the length parsed from the file's own headers: it is the true length of the audio, while
		// the backend only knows what it has buffered (and this build's backend reported a flat 1f).
		if (this.fileDuration > 0) {
			return this.fileDuration;
		}
		return Extensions.audio.getDuration(this.sound);
	}

	@Override
	public float getRemainingTimeToPlayOnTheDesyncLocalComputer() {
		final long currentTime = TimeUtils.millis();
		final long deltaTime = currentTime - this.lastStartTimestamp;
		final float deltaTimeSeconds = deltaTime / 1000f;
		final float predictedDuration = getPredictedDuration();
		if (deltaTimeSeconds > predictedDuration) {
			return 0;
		}
		return predictedDuration - deltaTimeSeconds;
	}

}
