package dev.rapbattle.client;

import dev.rapbattle.RapBattle;

/**
 * One live microphone session: picks a backend, applies the gain, keeps the level for the meters — and switches over
 * when the backend turns out to be a dead end.
 * <p>
 * Two failure modes are caught, because both look like "the microphone works but the level is zero":
 * a line that never delivers a single byte (dead or blocking line — common on Android JVMs and virtual devices), and a
 * line that delivers nothing but digital silence (all samples exactly zero — a muted device or a loopback line).
 * Either way the session moves to OpenAL once, which is the backend Simple Voice Chat records with.
 */
final class MicSource {
	public static final int BACKEND_AUTO = 0;
	public static final int BACKEND_JAVA = 1;
	public static final int BACKEND_OPENAL = 2;

	/** How long a backend may deliver nothing at all before OpenAL is tried. */
	private static final long STARVED_NS = 3_000_000_000L;
	/** How long digital silence is tolerated before OpenAL is tried. A live room always has some noise. */
	private static final long SILENT_NS = 2_500_000_000L;

	private final String preferred;
	private final int backend;
	private final float gain;
	private MicCapture capture;
	private boolean triedOpenAl;
	private boolean pendingOpenAl;
	private long lastDataAt = System.nanoTime();
	private long silentSince = System.nanoTime();
	private volatile boolean running;
	/** Peak of the last block after the gain, 0..1. */
	public volatile float level;
	/** Set when the first backend turned out to be a dead end and OpenAL took over. */
	public volatile boolean switchedToOpenAl;
	/** One short line of technical detail for the microphone check screen and the log. */
	public volatile String diag = "";

	MicSource(String preferred, int gainDb, int backend) {
		this.preferred = preferred;
		this.gain = AudioDevices.gain(gainDb);
		this.backend = backend;
	}

	/** @return null on success or a lang key when nothing can record at all. */
	String start() {
		if (running) return null;
		if (backend == BACKEND_OPENAL) {
			// Forced: OpenAL has to be opened on the capture thread, so the first read does it.
			pendingOpenAl = true;
			diag = "OpenAL forced";
		} else {
			MicCapture java = JavaSoundCapture.open(preferred);
			if (java != null) {
				capture = java;
				diag = "Java Sound: " + java.source;
				RapBattle.LOG.info("[mic] Java Sound line open: {}", java.source);
			} else {
				diag = "Java Sound: no line, trying OpenAL";
				RapBattle.LOG.info("[mic] Java Sound has no usable capture line, falling back to OpenAL");
				pendingOpenAl = true;
			}
		}
		if (capture == null && backend == BACKEND_JAVA) {
			// Explicitly asked for Java Sound: report instead of silently moving on.
			diag = "Java Sound: no line";
			return "rapbattle.mic.not_found";
		}
		lastDataAt = System.nanoTime();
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
			if (capture == null) {
				String why = OpenAlCapture.lastProblem;
				diag = "OpenAL: " + (why == null ? "unavailable" : why);
				RapBattle.LOG.warn("[mic] OpenAL capture unavailable: {}", diag);
				return -1; // nothing on this machine can record
			}
			diag = "OpenAL: " + capture.source;
			RapBattle.LOG.info("[mic] OpenAL capture open: {}", capture.source);
			lastDataAt = System.nanoTime();
		}
		MicCapture c = capture;
		if (c == null) return -1;
		int n;
		try {
			n = c.read(buffer, length);
		} catch (RuntimeException e) {
			RapBattle.LOG.warn("[mic] read failed", e);
			return -1;
		}
		if (n > 0) {
			AudioDevices.applyGain(buffer, n, gain);
			level = AudioDevices.peak(buffer, n);
			long now = System.nanoTime();
			lastDataAt = now;
			if (MicCapture.digitalSilence(buffer, n)) {
				// Digital silence: a muted device or a loopback line keeps its line open happily.
				if (!triedOpenAl && now - silentSince > SILENT_NS) tryOpenAl("digital silence");
			} else {
				silentSince = now;
			}
		} else {
			// No bytes at all: a blocking or dead line. Give it a few seconds, then move on.
			if (!triedOpenAl && System.nanoTime() - lastDataAt > STARVED_NS) tryOpenAl("no data");
		}
		return n;
	}

	/** Called on the capture thread, which is where OpenAL wants its device opened. */
	private void tryOpenAl(String reason) {
		triedOpenAl = true;
		MicCapture old = capture;
		OpenAlCapture al = OpenAlCapture.open();
		if (al == null) {
			diag = "Java Sound: " + (old == null ? "-" : old.source) + " · OpenAL: unavailable";
			RapBattle.LOG.warn("[mic] {} -> OpenAL unavailable, keeping the current line", reason);
			return;
		}
		capture = al;
		switchedToOpenAl = true;
		silentSince = System.nanoTime();
		lastDataAt = System.nanoTime();
		diag = "OpenAL: " + al.source + " (" + reason + ")";
		RapBattle.LOG.info("[mic] switched to OpenAL after {}: {}", reason, al.source);
		if (old != null) {
			try {
				old.close();
			} catch (RuntimeException ignored) {
			}
		}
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
