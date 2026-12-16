package com.tingting.sayblock;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** The menu on K: on/off, microphone, sensitivity, radius, speech model + download, live mic meter. */
public class SettingsScreen extends Screen {
	private final @Nullable Screen parent;
	private Button download;
	private static final int W = 300, ROW = 22, PANEL = 58;
	private int top, panelY;

	public SettingsScreen(@Nullable Screen parent) {
		super(Component.literal("SayBlock"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		Config c = SayBlockClient.config;
		int total = 16 + 6 * ROW + 4 + PANEL + 6 + 20;
		top = Math.max(4, (height - total) / 2);
		int left = width / 2 - W / 2, half = (W - 6) / 2, y = top + 16;

		addRenderableWidget(CycleButton.onOffBuilder(c.enabled)
			.create(left, y, half, 20, Component.literal("Listening"), (b, v) -> { c.enabled = v; c.save(); }));
		addRenderableWidget(CycleButton.onOffBuilder(c.hud)
			.create(left + half + 6, y, half, 20, Component.literal("On-screen text"), (b, v) -> { c.hud = v; c.save(); }));
		y += ROW;

		List<String> mics = new ArrayList<>();
		mics.add("");
		mics.addAll(Speech.microphones());
		if (!mics.contains(c.mic)) mics.add(c.mic);
		addRenderableWidget(CycleButton.<String>builder(m -> Component.literal(m.isEmpty() ? "Windows default" : m), c.mic)
			.withValues(mics)
			.create(left, y, W, 20, Component.literal("Microphone"), (b, v) -> { c.mic = v; c.save(); SayBlockClient.speech.micChanged(); }));
		y += ROW;

		addRenderableWidget(slider(left, y, W, "Mic sensitivity", 0, 100, c.sensitivity, v -> v + "%", v -> { c.sensitivity = v; c.save(); }));
		y += ROW;
		addRenderableWidget(slider(left, y, half, "Radius", 2, 40, c.radius, v -> (2 * v + 1) + "x" + (2 * v + 1), v -> { c.radius = v; c.save(); }));
		addRenderableWidget(slider(left + half + 6, y, half, "Cooldown", 0, 10, c.cooldown, v -> v + "s", v -> { c.cooldown = v; c.save(); }));
		y += ROW;

		List<String> ids = new ArrayList<>();
		for (Models.Model m : Models.ALL) ids.add(m.id());
		addRenderableWidget(CycleButton.<String>builder(id -> {
				Models.Model m = Models.byId(id);
				return Component.literal(m.label() + " (" + m.megabytes() + " MB)");
			}, c.model)
			.withValues(ids)
			.create(left, y, half, 20, Component.literal("Speech"), (b, v) -> { c.model = v; c.save(); }));
		download = addRenderableWidget(Button.builder(Component.literal("Download"), b -> {
				if (!Models.have(c.model)) Models.download(c.model, () -> {});
			}).bounds(left + half + 6, y, half, 20).build());
		y += ROW;

		addRenderableWidget(CycleButton.onOffBuilder(c.chatLog)
			.create(left, y, W, 20, Component.literal("Show what it heard in chat"), (b, v) -> { c.chatLog = v; c.save(); }));

		y += ROW + 4;
		panelY = y;
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
			.bounds(width / 2 - 100, panelY + PANEL + 6, 200, 20).build());
	}

	@Override
	public void tick() {
		Config c = SayBlockClient.config;
		if (download == null) return;
		if (Models.downloading != null) {
			download.active = false;
			download.setMessage(Component.literal("Downloading " + Math.round(Models.progress * 100) + "%"));
		} else if (Models.have(c.model)) {
			download.active = false;
			download.setMessage(Component.literal("§aDownloaded ✔"));
		} else {
			download.active = true;
			download.setMessage(Component.literal(Models.error != null ? "§cFailed - retry" : "§eDownload"));
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		super.extractRenderState(g);
		Font f = font;
		g.centeredText(f, "§lSayBlock §r§7- say a block, it disappears", width / 2, top + 2, 0xFFFFFFFF);

		int left = width / 2 - W / 2, y = panelY;
		Speech sp = SayBlockClient.speech;
		g.fill(left, y, left + W, y + PANEL, 0xA0000000);
		int ty = y + 5;
		String mic = sp.isRunning() ? sp.status : "Join a world to start listening";
		g.text(f, "Mic: " + mic, left + 6, ty, 0xFFDDDDDD, false);
		int mx = left + W - 106;
		g.fill(mx, ty + 1, mx + 100, ty + 8, 0xFF333333);
		g.fill(mx, ty + 1, mx + Math.round(Math.min(1f, sp.level * 1.5f) * 100), ty + 8, sp.talking ? 0xFF5BE37D : 0xFF9A9A9A);
		ty += 12;
		if (Speech.engineError() != null) {
			// e.g. Windows without the Visual C++ runtime: explain instead of showing empty results
			for (var line : f.split(Component.literal("§cSpeech engine didn't load. " + Speech.engineError()), W - 12).stream().limit(2).toList()) {
				g.text(f, line, left + 6, ty, 0xFFFFFFFF, false);
				ty += 12;
			}
		} else {
			String said = SayBlockClient.lastHeard.isEmpty() ? "§8(say something)" : "\"" + Hud.trim(f, SayBlockClient.lastHeard, W - 70) + "\"";
			g.text(f, "Heard: " + said, left + 6, ty, 0xFFFFFFFF, false);
			ty += 12;
			String gone = SayBlockClient.lastBlocks.isEmpty() ? "§8-" : SayBlockClient.lastBlocks;
			g.text(f, "Cleared: §c" + Hud.trim(f, gone, W - 70), left + 6, ty, 0xFFFFFFFF, false);
		}
		ty += 12;
		var p = minecraft.player;
		String op = p == null ? "§8Not in a world" : SayBlockClient.clearer.canUse(p) ? "§aYou are OP: blocks will be cleared" : "§cNot OP here: blocks won't be cleared (/op yourname)";
		String speed = sp.lastLatencyMs > 0 ? "  §7speech " + sp.lastLatencyMs + " ms" : "";
		g.text(f, op + speed, left + 6, ty, 0xFFFFFFFF, false);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() { return false; }

	private static AbstractSliderButton slider(int x, int y, int w, String name, int min, int max, int value, IntFunction<String> fmt, IntConsumer set) {
		return new AbstractSliderButton(x, y, w, 20, Component.empty(), (value - min) / (double) (max - min)) {
			{ updateMessage(); }
			int current() { return (int) Math.round(min + this.value * (max - min)); }
			@Override protected void updateMessage() { setMessage(Component.literal(name + ": " + fmt.apply(current()))); }
			@Override protected void applyValue() { set.accept(current()); }
		};
	}
}
