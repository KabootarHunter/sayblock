package com.tingting.sayblock;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Small overlay in the top-left: mic status and level, then what was just heard and which blocks went. */
public final class Hud {
	private static final long SHOW_MS = 5000;

	public static void extract(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		Config cfg = SayBlockClient.config;
		Speech sp = SayBlockClient.speech;
		if (cfg == null || !cfg.hud || mc.player == null) return;
		Font font = mc.font;
		int x = 6, y = 6;

		String state;
		int color;
		if (!cfg.enabled) { state = "SayBlock: off"; color = 0xFF9A9A9A; }
		else if (!Models.have(cfg.model)) { state = "SayBlock: press K to download the speech model"; color = 0xFFFFC857; }
		else if (sp.busy) { state = "SayBlock: thinking…"; color = 0xFFFFE08A; }
		else if (sp.talking) { state = "SayBlock: hearing you"; color = 0xFF8CFF9E; }
		else if ("Listening".equals(sp.status)) { state = "SayBlock: listening"; color = 0xFFB8F5C4; }
		else { state = "SayBlock: " + sp.status; color = 0xFFFF8A8A; }

		g.fill(x - 3, y - 3, x + font.width(state) + 3 + 34, y + 11, 0x90000000);
		g.text(font, state, x, y, color, false);
		// level meter
		int mx = x + font.width(state) + 6;
		g.fill(mx, y + 2, mx + 26, y + 7, 0xFF333333);
		int lv = Math.round(Math.min(1f, sp.level * 1.5f) * 26);
		g.fill(mx, y + 2, mx + lv, y + 7, sp.talking ? 0xFF5BE37D : 0xFF8A8A8A);

		long age = System.currentTimeMillis() - SayBlockClient.lastHeardAt;
		if (SayBlockClient.lastHeardAt > 0 && age < SHOW_MS && !SayBlockClient.lastHeard.isEmpty()) {
			int alpha = age > SHOW_MS - 1000 ? (int) (255 * (SHOW_MS - age) / 1000.0) : 255;
			alpha = Math.max(8, alpha);
			String said = "\"" + trim(font, SayBlockClient.lastHeard, 260) + "\"";
			y += 15;
			g.fill(x - 3, y - 3, x + font.width(said) + 3, y + 11, (alpha * 0x90 / 255) << 24);
			g.text(font, said, x, y, (alpha << 24) | 0xFFFFFF, false);
			if (!SayBlockClient.lastBlocks.isEmpty()) {
				String gone = "Cleared: " + trim(font, SayBlockClient.lastBlocks, 250);
				y += 13;
				g.fill(x - 3, y - 3, x + font.width(gone) + 3, y + 11, (alpha * 0x90 / 255) << 24);
				g.text(font, gone, x, y, (alpha << 24) | 0xFF6B57, false);
			}
		}
	}

	static String trim(Font font, String s, int width) {
		if (font.width(s) <= width) return s;
		while (s.length() > 1 && font.width(s + "…") > width) s = s.substring(0, s.length() - 1);
		return s + "…";
	}

	private Hud() {}
}
