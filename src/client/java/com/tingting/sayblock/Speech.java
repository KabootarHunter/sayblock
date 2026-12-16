package com.tingting.sayblock;

import io.github.givimad.whisperjni.WhisperContext;
import io.github.givimad.whisperjni.WhisperFullParams;
import io.github.givimad.whisperjni.WhisperJNI;
import io.github.givimad.whisperjni.WhisperSamplingStrategy;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Line;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Always-on listening: the mic thread cuts speech into utterances (simple voice activity detection),
 * the speech thread turns each one into text with Whisper (offline, on this PC), and hands the text on.
 */
public class Speech {
	public static final int RATE = 16000;

	private final Config cfg;
	private final Consumer<String> onText;

	// Shown in the menu and HUD
	public volatile float level = 0;       // mic loudness 0..1 (for the meter)
	public volatile boolean talking = false;
	public volatile String status = "Starting";
	public volatile boolean busy = false;  // transcribing right now
	public volatile long lastLatencyMs = 0;

	private volatile boolean running = false;
	private volatile boolean reopenMic = false;
	private volatile String loadedModel = null;
	private Thread micThread, asrThread;
	private final BlockingQueue<float[]> utterances = new ArrayBlockingQueue<>(3);

	private static boolean libLoaded = false;
	private static String libError = null;

	public Speech(Config cfg, Consumer<String> onText) {
		this.cfg = cfg;
		this.onText = onText;
	}

	public synchronized void start() {
		if (running) return;
		running = true;
		asrThread = new Thread(this::asrLoop, "SayBlock speech");
		asrThread.setDaemon(true);
		asrThread.start();
		if (Boolean.getBoolean("sayblock.noMic")) { status = "Listening"; return; } // automated tests feed audio instead
		micThread = new Thread(this::micLoop, "SayBlock mic");
		micThread.setDaemon(true);
		micThread.start();
	}

	public synchronized void stop() {
		running = false;
		if (micThread != null) micThread.interrupt();
		if (asrThread != null) asrThread.interrupt();
		micThread = asrThread = null;
		utterances.clear();
		level = 0;
		talking = false;
	}

	public boolean isRunning() { return running; }

	/** Hand a recorded utterance (16 kHz mono) straight to the speech thread, as if it came from the mic. */
	public void feed(float[] samples) { utterances.offer(samples); }

	/** Call after the mic setting changes. */
	public void micChanged() { reopenMic = true; }

	/** Names of the microphones Java can record from. */
	public static List<String> microphones() {
		List<String> out = new ArrayList<>();
		for (Mixer.Info info : AudioSystem.getMixerInfo()) {
			try {
				Mixer m = AudioSystem.getMixer(info);
				for (Line.Info li : m.getTargetLineInfo()) {
					if (li instanceof DataLine.Info && TargetDataLine.class.isAssignableFrom(li.getLineClass())) {
						if (!out.contains(info.getName())) out.add(info.getName());
						break;
					}
				}
			} catch (Exception ignored) {}
		}
		return out;
	}

	// ---------------------------------------------------------------- microphone

	private TargetDataLine openMic() throws Exception {
		Mixer mixer = null;
		if (cfg.mic != null && !cfg.mic.isEmpty()) {
			for (Mixer.Info info : AudioSystem.getMixerInfo()) if (info.getName().equals(cfg.mic)) mixer = AudioSystem.getMixer(info);
		}
		// Windows drivers don't always offer 16 kHz, so try common rates and convert ourselves.
		float[] rates = {16000f, 48000f, 44100f, 32000f, 22050f};
		int[] channels = {1, 2};
		for (float rate : rates) {
			for (int ch : channels) {
				AudioFormat f = new AudioFormat(rate, 16, ch, true, false);
				DataLine.Info info = new DataLine.Info(TargetDataLine.class, f);
				try {
					TargetDataLine line = mixer != null ? (TargetDataLine) mixer.getLine(info) : (TargetDataLine) AudioSystem.getLine(info);
					line.open(f, (int) (rate * ch * 2 / 10)); // ~100 ms buffer
					line.start();
					return line;
				} catch (Exception ignored) {}
			}
		}
		throw new Exception("no usable microphone");
	}

	private void micLoop() {
		while (running) {
			TargetDataLine line = null;
			try {
				line = openMic();
				reopenMic = false;
				AudioFormat f = line.getFormat();
				int ch = f.getChannels();
				double step = f.getSampleRate() / RATE; // input samples per output sample
				SayBlockClient.LOG.info("SayBlock: listening on {} ({} Hz, {} ch)", cfg.mic.isEmpty() ? "default mic" : cfg.mic, f.getSampleRate(), ch);
				status = "Listening";
				byte[] buf = new byte[(int) (f.getSampleRate() * ch * 2 * 0.02)]; // 20 ms
				Vad vad = new Vad();
				double pos = 0; // resampler position
				float[] mono = new float[buf.length / 2 / ch];
				while (running && !reopenMic) {
					int n = line.read(buf, 0, buf.length);
					int frames = n / 2 / ch;
					for (int i = 0; i < frames; i++) {
						float s = 0;
						for (int c = 0; c < ch; c++) {
							int o = (i * ch + c) * 2;
							s += (short) ((buf[o] & 0xff) | (buf[o + 1] << 8)) / 32768f;
						}
						mono[i] = s / ch;
					}
					// resample to 16 kHz (box filter + pick)
					List<Float> out16 = new ArrayList<>(frames);
					while (pos < frames) {
						int a = (int) pos, b = Math.min(frames, (int) (pos + step));
						float sum = 0; int cnt = 0;
						for (int k = a; k < Math.max(a + 1, b); k++) { sum += mono[Math.min(k, frames - 1)]; cnt++; }
						out16.add(sum / cnt);
						pos += step;
					}
					pos -= frames;
					float[] chunk = new float[out16.size()];
					for (int i = 0; i < chunk.length; i++) chunk[i] = out16.get(i);
					vad.push(chunk);
				}
			} catch (Exception e) {
				status = "No microphone found";
				SayBlockClient.LOG.warn("SayBlock: microphone problem: {}", e.toString());
				sleep(3000);
			} finally {
				if (line != null) { line.stop(); line.close(); }
				level = 0;
				talking = false;
			}
		}
	}

	/** Voice activity detection: collects 20 ms frames into utterances, split at pauses. */
	private class Vad {
		static final int FRAME = 320;           // 20 ms at 16 kHz
		static final int PREROLL = 15;          // keep 300 ms before speech starts
		static final int HANG = 30;             // 600 ms of quiet ends an utterance
		static final int MAX_FRAMES = 50 * 12;  // cut at 12 s
		static final int MIN_VOICED = 12;       // need 240 ms of voice to count

		float[] pending = new float[0];
		final java.util.ArrayDeque<float[]> preroll = new java.util.ArrayDeque<>();
		final List<float[]> cur = new ArrayList<>();
		float noise = 0.004f;
		int above = 0, quiet = 0, voiced = 0;
		boolean inSpeech = false;

		void push(float[] chunk) {
			float[] all = new float[pending.length + chunk.length];
			System.arraycopy(pending, 0, all, 0, pending.length);
			System.arraycopy(chunk, 0, all, pending.length, chunk.length);
			int off = 0;
			while (all.length - off >= FRAME) {
				float[] fr = new float[FRAME];
				System.arraycopy(all, off, fr, 0, FRAME);
				frame(fr);
				off += FRAME;
			}
			pending = java.util.Arrays.copyOfRange(all, off, all.length);
		}

		void frame(float[] fr) {
			double e = 0;
			for (float v : fr) e += v * v;
			float rms = (float) Math.sqrt(e / fr.length);
			level = Math.min(1f, rms * 8f);
			if (!cfg.enabled) { reset(); return; }

			// sensitivity 0..100 -> how far above the background noise speech must be
			float sens = Math.max(0, Math.min(100, cfg.sensitivity)) / 100f;
			float factor = 4.5f - 3f * sens;              // 4.5x (low) .. 1.5x (high)
			float floor = 0.02f - 0.016f * sens;          // absolute minimum
			float thr = Math.max(floor, noise * factor);
			boolean loud = rms > thr;
			if (!inSpeech) noise = loud ? noise : noise * 0.97f + rms * 0.03f; // follow background noise
			noise = Math.max(0.0005f, Math.min(noise, 0.05f));

			if (!inSpeech) {
				preroll.addLast(fr);
				if (preroll.size() > PREROLL) preroll.removeFirst();
				above = loud ? above + 1 : 0;
				if (above >= 3) {
					inSpeech = true;
					talking = true;
					cur.clear();
					cur.addAll(preroll);
					preroll.clear();
					quiet = 0;
					voiced = above;
				}
				return;
			}
			cur.add(fr);
			if (loud) { quiet = 0; voiced++; } else quiet++;
			if (quiet >= HANG || cur.size() >= MAX_FRAMES) {
				if (voiced >= MIN_VOICED) {
					float[] u = new float[cur.size() * FRAME];
					for (int i = 0; i < cur.size(); i++) System.arraycopy(cur.get(i), 0, u, i * FRAME, FRAME);
					if (!utterances.offer(u)) { utterances.poll(); utterances.offer(u); } // drop the oldest if we're behind
				}
				reset();
			}
		}

		void reset() {
			inSpeech = false;
			talking = false;
			cur.clear();
			above = quiet = voiced = 0;
		}
	}

	// ---------------------------------------------------------------- Whisper

	private static synchronized boolean loadLib() {
		if (libLoaded) return true;
		if (libError != null) return false;
		try {
			WhisperJNI.loadLibrary();
			WhisperJNI.setLibraryLogger(null);
			libLoaded = true;
		} catch (Throwable t) {
			libError = System.getProperty("os.name", "").toLowerCase().contains("win")
				? "Install the Microsoft Visual C++ Redistributable (x64) from aka.ms/vs/17/release/vc_redist.x64.exe, then restart Minecraft"
				: t.toString();
			SayBlockClient.LOG.error("SayBlock: could not load the speech engine", t);
		}
		return libLoaded;
	}

	/** Words Whisper should expect. Kept short: a long prompt makes it more likely to "hear" these on noise. */
	private static final String PROMPT = "Minecraft voice chat. Deepslate, netherrack, cobblestone, glowstone, redstone, obsidian, andesite, diorite, granite, tuff, calcite, terracotta, gravel, dirt, stone.";

	private void asrLoop() {
		WhisperJNI w = null;
		WhisperContext ctx = null;
		try {
			while (running) {
				if (!loadLib()) { status = "speech engine didn't load (press K)"; sleep(5000); continue; }
				if (w == null) w = new WhisperJNI();
				String want = cfg.model;
				if (!Models.have(want)) {
					status = "Speech model not downloaded (press K)";
					if (ctx != null) { ctx.close(); ctx = null; loadedModel = null; }
					utterances.clear();
					sleep(1000);
					continue;
				}
				if (ctx == null || !want.equals(loadedModel)) {
					if (ctx != null) ctx.close();
					status = "Loading speech model";
					ctx = w.init(Models.file(want));
					loadedModel = want;
					status = "Listening";
				}
				float[] u = utterances.poll(500, TimeUnit.MILLISECONDS);
				if (u == null) continue;
				busy = true;
				long t0 = System.nanoTime();
				WhisperFullParams p = new WhisperFullParams(WhisperSamplingStrategy.GREEDY);
				p.language = "en";
				p.noTimestamps = true;
				p.singleSegment = true;
				p.noContext = true;
				p.suppressBlank = true;
				p.suppressNonSpeechTokens = true;
				p.printProgress = false;
				p.printRealtime = false;
				p.printSpecial = false;
				p.printTimestamps = false;
				p.initialPrompt = PROMPT;
				p.nThreads = Math.max(2, Math.min(8, Runtime.getRuntime().availableProcessors() / 2));
				int rc = w.full(ctx, p, u, u.length);
				StringBuilder sb = new StringBuilder();
				if (rc == 0) {
					int n = w.fullNSegments(ctx);
					for (int i = 0; i < n; i++) sb.append(w.fullGetSegmentText(ctx, i));
				}
				lastLatencyMs = (System.nanoTime() - t0) / 1_000_000;
				busy = false;
				String text = sb.toString().trim();
				if (!text.isEmpty() && !looksLikePrompt(text)) onText.accept(text);
			}
		} catch (InterruptedException ignored) {
		} catch (Throwable t) {
			status = "Speech error: " + t.getMessage();
			SayBlockClient.LOG.error("SayBlock: speech thread crashed", t);
		} finally {
			busy = false;
			if (ctx != null) ctx.close();
			loadedModel = null;
		}
	}

	/** Whisper sometimes repeats its prompt back on noise; ignore that. */
	private static boolean looksLikePrompt(String text) {
		String t = text.toLowerCase().replaceAll("[^a-z]", "");
		return t.length() > 12 && PROMPT.toLowerCase().replaceAll("[^a-z]", "").contains(t);
	}

	public static String engineError() { return libError; }

	private static void sleep(long ms) {
		try { Thread.sleep(ms); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
	}
}
