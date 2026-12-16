package com.tingting.sayblock;

import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;

/** The Whisper speech models. Downloaded once, only when the player presses Download in the menu. */
public final class Models {
	public record Model(String id, String label, int megabytes) {}

	public static final Model[] ALL = {
		new Model("tiny.en", "Fast", 75),
		new Model("base.en", "Balanced", 142),
		new Model("small.en", "Accurate", 466),
	};

	public static Model byId(String id) {
		for (Model m : ALL) if (m.id().equals(id)) return m;
		return ALL[1];
	}

	public static Path dir() { return FabricLoader.getInstance().getGameDir().resolve("sayblock").resolve("models"); }
	public static Path file(String id) { return dir().resolve("ggml-" + id + ".bin"); }
	public static boolean have(String id) {
		try { return Files.size(file(id)) > 10_000_000L; } catch (Exception e) { return false; }
	}

	// Download state, read by the menu
	public static volatile String downloading = null;
	public static volatile double progress = 0;
	public static volatile String error = null;

	public static synchronized void download(String id, Runnable done) {
		if (downloading != null) return;
		downloading = id; progress = 0; error = null;
		Thread t = new Thread(() -> {
			Path out = file(id), part = out.resolveSibling(out.getFileName() + ".part");
			try {
				Files.createDirectories(dir());
				HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.ALWAYS).connectTimeout(Duration.ofSeconds(20)).build();
				HttpRequest req = HttpRequest.newBuilder(URI.create("https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-" + id + ".bin"))
					.header("User-Agent", "SayBlock-Minecraft-mod").build();
				HttpResponse<InputStream> r = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
				if (r.statusCode() != 200) throw new RuntimeException("HTTP " + r.statusCode());
				long total = r.headers().firstValueAsLong("content-length").orElse(byId(id).megabytes() * 1_000_000L);
				try (InputStream in = r.body(); OutputStream os = Files.newOutputStream(part)) {
					byte[] buf = new byte[1 << 16]; long got = 0; int n;
					while ((n = in.read(buf)) > 0) { os.write(buf, 0, n); got += n; progress = Math.min(1, got / (double) total); }
				}
				Files.move(part, out, StandardCopyOption.REPLACE_EXISTING);
				downloading = null;
				done.run();
			} catch (Exception e) {
				SayBlockClient.LOG.warn("SayBlock: model download failed", e);
				error = String.valueOf(e.getMessage());
				try { Files.deleteIfExists(part); } catch (Exception ignored) {}
				downloading = null;
			}
		}, "SayBlock model download");
		t.setDaemon(true);
		t.start();
	}

	private Models() {}
}
