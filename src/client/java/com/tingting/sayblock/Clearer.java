package com.tingting.sayblock;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.permissions.Permissions;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Clears blocks with the vanilla /fill command, so the server needs no mod: you just need to be OP
 * (or have cheats on in singleplayer).
 *
 * /fill can change at most 32,768 blocks per command (the max_block_modifications game rule),
 * so the 51x51 column is split into horizontal slabs, starting at your feet and working outwards.
 */
public class Clearer {
	private static final int LIMIT = 32768;
	private static final int PER_TICK = 8;

	private final ArrayDeque<String> queue = new ArrayDeque<>();
	private long lastSent = 0;
	private long lastNoOpWarning = 0;

	public boolean canUse(LocalPlayer p) {
		return p != null && p.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	/** Queue /fill commands that turn every matching block around the player into air. */
	public boolean clear(LocalPlayer p, List<BlockMatcher.Target> targets, int radius) {
		if (p == null || targets.isEmpty()) return false;
		if (!canUse(p)) {
			long now = System.currentTimeMillis();
			if (now - lastNoOpWarning > 15000) {
				lastNoOpWarning = now;
				p.sendSystemMessage(Component.literal("§c[SayBlock] You need OP on this server to clear blocks (ask the owner to /op you)."));
			}
			return false;
		}
		int x = p.getBlockX(), y = p.getBlockY(), z = p.getBlockZ();
		int minY = p.level().getMinY(), maxY = p.level().getMaxY();
		int side = 2 * radius + 1;
		int slab = Math.max(1, LIMIT / (side * side));
		// slabs ordered by distance from the player's feet
		List<int[]> slabs = new ArrayList<>();
		for (int y0 = minY; y0 <= maxY; y0 += slab) slabs.add(new int[]{y0, Math.min(maxY, y0 + slab - 1)});
		slabs.sort((a, b) -> Integer.compare(dist(a, y), dist(b, y)));
		for (BlockMatcher.Target t : targets) {
			for (String pred : t.predicates()) {
				for (int[] s : slabs) {
					queue.add("fill " + (x - radius) + " " + s[0] + " " + (z - radius) + " "
						+ (x + radius) + " " + s[1] + " " + (z + radius) + " air replace " + pred);
				}
			}
		}
		return true;
	}

	private static int dist(int[] s, int y) {
		if (y < s[0]) return s[0] - y;
		if (y > s[1]) return y - s[1];
		return 0;
	}

	public void tick(Minecraft mc) {
		if (queue.isEmpty() || mc.getConnection() == null) return;
		for (int i = 0; i < PER_TICK && !queue.isEmpty(); i++) mc.getConnection().sendCommand(queue.poll());
		lastSent = System.currentTimeMillis();
	}

	public void cancel() { queue.clear(); }

	public int pending() { return queue.size(); }

	/** Hide the "Successfully filled N blocks" / "No blocks were filled" spam our own commands cause. */
	public boolean allowMessage(Component msg) {
		if (!mentionsFill(msg, 0)) return true;
		// other players' clears reach ops as "[Name: Successfully filled ...]": always hide those
		if (msg.getContents() instanceof TranslatableContents tc && tc.getKey().equals("chat.type.admin")) return false;
		return System.currentTimeMillis() - lastSent > 8000;
	}

	private static boolean mentionsFill(Object o, int depth) {
		if (depth > 4 || !(o instanceof Component c)) return false;
		if (c.getContents() instanceof TranslatableContents tc) {
			String k = tc.getKey();
			if (k.startsWith("commands.fill.") || k.equals("argument.pos.unloaded") || k.equals("argument.pos.outofworld")) return true;
			for (Object arg : tc.getArgs()) if (mentionsFill(arg, depth + 1)) return true; // "[Ash: Filled ...]" sent to other ops
		}
		for (Component sib : c.getSiblings()) if (mentionsFill(sib, depth + 1)) return true;
		return false;
	}
}
