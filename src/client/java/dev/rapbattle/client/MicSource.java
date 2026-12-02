package dev.rapbattle.client;

/**
 * One live microphone session: picks a backend, applies the gain, keeps the level for the meters — and, if the backend
 * hands back nothing but digital silence for five seconds (a muted device or a loopback line), quietly switches to
 * OpenAL once. A real room is never perfectly silent, so this cannot misfire on a quiet user.
 */
final class MicSource {
	private final String preferred;
	private final float gain;
	private MicCapture capture;
	private boolean triedOpenAl;
	private boolean pendingOpenAl;
	private long silentBytes;
	private volatile boolean running;
	/** Peak of the last block after the gain, 0..1. */
	public volatile float level;
	/** Set when the java-sound line turned out to be dead and OpenAL took over. */
	public volatile boolean switchedToOpenAl;

	MicSource(String preferred, int gainDb) {
		this.preferred = preferred;
		this.gain = AudioDevices.gain(gainDb);
	}

	/** @return null on success or an error message (I18n'ed) when there is no microphone at all. */
	String start() {
		if (running) return null;
		MicCapture java = JavaSoundCapture.open(preferred);
		if (java != null) {
			capture = java;
		} else {
			// OpenAL wants to be opened on the thread that reads it, so the first read() on the capture thread does it.
			pendingOpenAl = true;
		}
		running = true;
		return null;
	}

	/** The backend, device and rate actually in use. */
	String source() {
		MicCapture c = capture;
		return c == null ? "" : c.source;
	}

	int read(byte[] buffer, int length) {
		if (pendingOpenAl) {
			pendingOpenAl = false;
			triedOpenAl = true;
			capture = OpenAlCapture.open();
			if (capture == null) return -1; // nothing on this machine can record
		}
		MicCapture c = capture;
		if (c == null) return -1;
		int n;
		try {
			n = c.read(buffer, length);
		} catch (RuntimeException e) {
			// The line was closed under us (screen closed, device unplugged): tell the caller to stop.
			return -1;
		}
		if (n > 0) {
			AudioDevices.applyGain(buffer, n, gain);
			level = AudioDevices.peak(buffer, n);
			if (MicCapture.digitalSilence(buffer, n)) {
				silentBytes += n;
				if (!triedOpenAl && silentBytes > 16000L * 2 * 5) switchToOpenAl();
			} else {
				silentBytes = 0;
			}
		}
		return n;
	}

	/** Called on the capture thread, which is where OpenAL wants its device opened. */
	private void switchToOpenAl() {
		triedOpenAl = true;
		OpenAlCapture al = OpenAlCapture.open();
		if (al == null) return;
		MicCapture old = capture;
		capture = al;
		switchedToOpenAl = true;
		silentBytes = 0;
		if (old != null) old.close();
	}

	boolean isRunning() { return running; }

	void stop() {
		running = false;
		MicCapture c = capture;
		capture = null;
		if (c != null) c.close();
		level = 0;
	}
}
