import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SoundFileDuration;

/**
 * Header parsing must report the real length of the audio, because scripts wait on it.
 * Builds synthetic WAV / FLAC / MP3 streams whose length is known by construction.
 */
public final class SoundFileDurationTest {
	private static byte[] wav(final int sampleRate, final int channels, final int bitsPerSample, final int frames) {
		final int blockAlign = channels * (bitsPerSample / 8);
		final int dataSize = frames * blockAlign;
		final ByteBuffer buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN);
		buffer.put("RIFF".getBytes()).putInt(36 + dataSize).put("WAVE".getBytes());
		buffer.put("fmt ".getBytes()).putInt(16);
		buffer.putShort((short) 1).putShort((short) channels);
		buffer.putInt(sampleRate).putInt(sampleRate * blockAlign);
		buffer.putShort((short) blockAlign).putShort((short) bitsPerSample);
		buffer.put("data".getBytes()).putInt(dataSize);
		return buffer.array();
	}

	/** A FLAC STREAMINFO block: fixed sample rate and total sample count, no frames needed. */
	private static byte[] flac(final int sampleRate, final long totalSamples) {
		// "fLaC" + 4-byte block header + 34 bytes of STREAMINFO.
		final ByteBuffer buffer = ByteBuffer.allocate(4 + 4 + 34).order(ByteOrder.BIG_ENDIAN);
		buffer.put("fLaC".getBytes());
		buffer.put((byte) 0x00).put((byte) 0x00).put((byte) 0x00).put((byte) 0x22);
		buffer.put(new byte[10]); // min/max block size, min/max frame size
		final int packed = ((sampleRate & 0xFFFFF) << 12) | (((20 - 1) & 0x1F) << 7)
				| (((2 - 1) & 0x7) << 4) | (int) ((totalSamples >>> 32) & 0x0F);
		buffer.putInt(packed);
		buffer.putInt((int) (totalSamples & 0xFFFFFFFFL));
		buffer.putInt(0);
		buffer.putInt(0); // remaining of the 16-byte MD5
		buffer.putInt(0);
		buffer.putShort((short) 0);
		return buffer.array();
	}

	/** One MPEG-1 Layer III frame, 128 kbps @ 44100 Hz, so 1152 samples per frame. */
	private static byte[] mp3Frame(final boolean firstFrameIsInfo) {
		final int sampleRate = 44100;
		final int bitrateKbps = 128;
		final int frameLength = ((144 * bitrateKbps * 1000) / sampleRate);
		final byte[] frame = new byte[frameLength];
		frame[0] = (byte) 0xFF;
		frame[1] = (byte) 0xFB; // MPEG1, Layer III, no CRC
		frame[2] = (byte) 0x90; // 128 kbps, 44100 Hz, no padding
		frame[3] = (byte) 0x64; // joint stereo
		if (firstFrameIsInfo) {
			System.arraycopy("Info".getBytes(), 0, frame, 36, 4);
		}
		return frame;
	}

	public static void main(final String[] args) throws Exception {
		// 2 s of 44.1 kHz 16-bit stereo PCM.
		expect("wav stereo", SoundFileDuration.read(new ByteArrayInputStream(wav(44100, 2, 16, 88200))), 2.0f);
		// 1 s of 22.05 kHz mono.
		expect("wav mono", SoundFileDuration.read(new ByteArrayInputStream(wav(22050, 1, 16, 22050))), 1.0f);
		// FLAC: 3 s at 48 kHz.
		expect("flac", SoundFileDuration.read(new ByteArrayInputStream(flac(48000, 144000))), 3.0f);

		// Three audio frames plus a leading Info frame: only the audio frames count.
		final ByteArrayOutputStream mp3 = new ByteArrayOutputStream();
		mp3.write(mp3Frame(true));
		for (int i = 0; i < 3; i++) {
			mp3.write(mp3Frame(false));
		}
		expect("mp3 3 frames", SoundFileDuration.read(new ByteArrayInputStream(mp3.toByteArray())),
				3 * 1152 / 44100f);

		// Garbage and empty input must be 0, never an exception.
		expect("garbage", SoundFileDuration.read(new ByteArrayInputStream(new byte[] { 1, 2, 3, 4, 5, 6, 7, 8 })),
				0f);
		expect("empty", SoundFileDuration.read(new ByteArrayInputStream(new byte[0])), 0f);
		if (SoundFileDuration.read((com.etheller.warsmash.datasources.DataSource) null, "x.wav") != 0) {
			throw new AssertionError("null data source must read as 0");
		}
		System.out.println("PASS: wav/flac/mp3 lengths parsed from headers; garbage and missing input degrade to 0");
	}

	private static void expect(final String label, final float actual, final float expected) {
		if (Math.abs(actual - expected) > 0.01f) {
			throw new AssertionError(label + ": expected " + expected + "s but got " + actual + "s");
		}
		System.out.println("  " + label + " -> " + actual + "s");
	}
}
