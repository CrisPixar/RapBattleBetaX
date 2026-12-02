package dev.rapbattle.client;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;

/**
 * The microphone check: records from the chosen microphone, plays it straight back to the chosen speakers and keeps
 * the current level for the meter. Everything runs outside Minecraft's sound engine, so the game can stay silent
 * (the check mutes it) while only your voice comes out of the speakers.
 */
final class MicMonitor {
	private TargetDataLine in;
	private SourceDataLine out;
	private Thread thread;
	private volatile boolean running;
	/** Peak of the last block after the gain, 0..1. */
	public volatile float level;
	/** True when the speakers opened: without them the meter still works, there is just nothing to hear. */
	public volatile boolean audible;

	/** @return null on success, or a lang key suffix ("not_found", "open_failed") with the reason. */
	public String start() {
		if (running) return null;
		ClientConfig cfg = ClientConfig.get();
		AudioFormat format = AudioDevices.MIC_FORMAT;
		DataLine.Info inInfo = new DataLine.Info(TargetDataLine.class, format);
		try {
			Mixer mic = AudioDevices.mixer(cfg.micDevice, true);
			in = (TargetDataLine) (mic != null && mic.isLineSupported(inInfo) ? mic.getLine(inInfo) : AudioSystem.getLine(inInfo));
			in.open(format, 16000);
			in.start();
		} catch (Exception e) {
			closeQuietly();
			return "rapbattle.mictest.mic_failed|" + e.getMessage();
		}

		openSpeakers(cfg.speakerDevice);

		running = true;
		final float gain = AudioDevices.gain(cfg.micGainDb);
		thread = new Thread(() -> {
			byte[] buf = new byte[2400]; // 75 ms: the meter reacts fast, the monitor stays smooth
			while (running) {
				int n = in.read(buf, 0, buf.length);
				if (n <= 0) continue;
				AudioDevices.applyGain(buf, n, gain);
				level = AudioDevices.peak(buf, n);
				SourceDataLine line = out;
				if (line != null) {
					byte[] converted = resample(buf, n, line.getFormat().getSampleRate());
					try {
						line.write(converted, 0, converted.length);
					} catch (RuntimeException e) {
						audible = false;
						out = null;
					}
				}
			}
		}, "rapbattle-mic-test");
		thread.setDaemon(true);
		thread.start();
		return null;
	}

	/** Best effort: without working speakers the check still shows the level. */
	private void openSpeakers(String device) {
		for (int rate : AudioDevices.OUTPUT_RATES) {
			AudioFormat format = AudioDevices.outputFormat(rate);
			DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
			try {
				Mixer speakers = AudioDevices.mixer(device, false);
				SourceDataLine line = (SourceDataLine) (speakers != null && speakers.isLineSupported(info)
					? speakers.getLine(info) : AudioSystem.getLine(info));
				line.open(format, rate / 10); // 100 ms buffer: low latency without crackling
				line.start();
				out = line;
				audible = true;
				return;
			} catch (Exception ignored) {
				// Try the next rate, and finally give up on sound and keep only the meter.
			}
		}
		out = null;
		audible = false;
	}

	/** Nearest-neighbour rate conversion: good enough to hear yourself, cheap enough to run every frame. */
	private static byte[] resample(byte[] src, int n, float outRate) {
		if (outRate == 16000f) {
			byte[] copy = new byte[n - (n % 2)];
			System.arraycopy(src, 0, copy, 0, copy.length);
			return copy;
		}
		int samples = n / 2;
		float ratio = outRate / 16000f;
		int outSamples = Math.max(1, Math.round(samples * ratio));
		byte[] dst = new byte[outSamples * 2];
		for (int i = 0; i < outSamples; i++) {
			int srcIndex = Math.min(samples - 1, (int) (i / ratio));
			dst[i * 2] = src[srcIndex * 2];
			dst[i * 2 + 1] = src[srcIndex * 2 + 1];
		}
		return dst;
	}

	public boolean isRunning() { return running; }

	public void stop() {
		running = false;
		closeQuietly();
		if (thread != null) {
			try { thread.join(400); } catch (InterruptedException ignored) {}
			thread = null;
		}
		level = 0;
		audible = false;
	}

	private void closeQuietly() {
		if (in != null) {
			try { in.stop(); } catch (RuntimeException ignored) {}
			try { in.close(); } catch (RuntimeException ignored) {}
			in = null;
		}
		if (out != null) {
			try { out.stop(); } catch (RuntimeException ignored) {}
			try { out.close(); } catch (RuntimeException ignored) {}
			out = null;
		}
	}
}
