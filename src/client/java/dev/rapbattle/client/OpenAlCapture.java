package dev.rapbattle.client;

import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC;
import org.lwjgl.openal.ALC11;
import org.lwjgl.openal.ALCCapabilities;

/**
 * OpenAL capture — the same backend Simple Voice Chat records with, so a machine where voice chat works has a working
 * microphone here too, even when Java Sound is a dead end.
 * <p>
 * The device is opened and its function pointers are prepared on the capture thread (LWJGL keeps capabilities per
 * thread), so nothing here touches the game's own audio device.
 */
final class OpenAlCapture extends MicCapture {
	private long device;
	/** Keeps the capabilities instance alive; LWJGL keeps function pointers on it. */
	private ALCCapabilities caps;
	public volatile String problem = "";
	private short[] samples = new short[4096];

	private OpenAlCapture() {
		this.source = "OpenAL · default microphone · 16 kHz";
	}

	/** Must be called on the thread that will read from it. @return null when OpenAL cannot capture here. */
	static OpenAlCapture open() {
		OpenAlCapture capture = new OpenAlCapture();
		try {
			capture.device = ALC11.alcCaptureOpenDevice((CharSequence) null, 16000, AL10.AL_FORMAT_MONO16, 16000 * 2);
			if (capture.device == 0L) {
				capture.device = 0L;
				capture.problem = "no capture device";
				return null;
			}
			// Sets the capabilities for THIS thread, which is the capture thread: the game's own audio is untouched.
			capture.caps = ALC.createCapabilities(capture.device);
			ALC11.alcCaptureStart(capture.device);
			return capture;
		} catch (Throwable t) {
			capture.problem = String.valueOf(t.getMessage());
			capture.close();
			return null;
		}
	}

	@Override
	int read(byte[] buffer, int length) {
		if (device == 0L) return -1;
		try {
			int available = ALC11.alcGetInteger(device, ALC11.ALC_CAPTURE_SAMPLES);
			int frames = Math.min(available, (length - (length % 2)) / 2);
			if (frames <= 0) return 0;
			if (samples.length < frames) samples = new short[frames];
			ALC11.alcCaptureSamples(device, samples, frames);
			for (int i = 0; i < frames; i++) {
				buffer[i * 2] = (byte) samples[i];
				buffer[i * 2 + 1] = (byte) (samples[i] >> 8);
			}
			return frames * 2;
		} catch (Throwable t) {
			problem = String.valueOf(t.getMessage());
			close();
			return -1;
		}
	}

	@Override
	void close() {
		long d = device;
		device = 0L;
		if (d == 0L) return;
		try {
			ALC11.alcCaptureStop(d);
		} catch (Throwable ignored) {
		}
		try {
			ALC11.alcCaptureCloseDevice(d);
		} catch (Throwable ignored) {
		}
		caps = null;
	}
}
