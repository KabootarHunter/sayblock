package com.tingting.sayblock.test;

import com.tingting.sayblock.Models;
import com.tingting.sayblock.SayBlockClient;
import com.tingting.sayblock.SettingsScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;

import javax.sound.sampled.AudioSystem;
import java.io.BufferedInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

/**
 * End-to-end test on a plain dedicated server (no server-side mod, like Aternos):
 * recorded sentences go through Whisper and the matcher, and the /fill commands must clear the blocks.
 */
public class SayBlockGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext ctx) {
		System.setProperty("sayblock.noMic", "true");
		installModel();
		ctx.getInput().resizeWindow(1600, 900);

		Properties props = new Properties();
		props.setProperty("level-seed", "8675309");
		props.setProperty("spawn-protection", "0");
		props.setProperty("online-mode", "false");
		props.setProperty("level-type", "minecraft:normal");
		try (TestDedicatedServerContext server = ctx.worldBuilder().setUseConsistentSettings(false).createServer(props);
			 var conn = server.connect()) {
			conn.waitForChunksRender();
			String name = ctx.computeOnClient(mc -> mc.player.getGameProfile().name());
			server.runCommand("time set 6000");
			server.runCommand("weather clear");
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamemode spectator " + name);
			ctx.waitFor(mc -> SayBlockClient.speech.isRunning() && "Listening".equals(SayBlockClient.speech.status), 600);

			// test at the player's spawn, which the game puts on land
			int cx = ctx.computeOnClient(mc -> mc.player.getBlockX()), cz = ctx.computeOnClient(mc -> mc.player.getBlockZ());
			server.runCommand("gamerule send_command_feedback false");
			int top = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz));
			server.runCommand("forceload add " + (cx - 30) + " " + (cz - 30) + " " + (cx + 30) + " " + (cz + 30));
			// camera height: above the highest ground between the camera spot and the hole
			camY = server.computeOnServer(sv -> {
				int m = top;
				for (int x = cx - 40; x <= cx + 25; x += 2) for (int z = cz - 12; z <= cz + 12; z += 2)
					m = Math.max(m, sv.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, x, z));
				return m;
			});
			server.runCommand("setblock " + (cx + 3) + " " + top + " " + (cz + 3) + " minecraft:furnace");

			for (String t : new String[]{
					"Let's go mining for diamonds bro", "I need some iron for armor", "Who placed all this nether rack and glow stone",
					"Red stone is so annoying", "Wait wait wait, I see a cave", "Honestly I'm chilling, give me a sec",
					"Put the torches on the wall", "Go to the end portal", "There's lava down there, careful",
					"Chop the birch trees and grab some planks", "Can you pass me the bread", "I'm stuck in the sand",
					"Grab the copper ore and coal", "Okay what is going on", "Oh my god the water", "Break that door"}) {
				System.out.println("[SayBlockTest] match \"" + t + "\" -> " + SayBlockClient.matcher.find(t).stream().map(x -> x.name() + " " + x.predicates()).toList());
			}

			// 1) not OP yet: nothing may happen
			sayFile(ctx, server, name, cx, top, cz, "s1.wav", false);
			int notOp = SayBlockClient.clearer.pending();
			if (notOp != 0) throw new AssertionError("commands were queued without OP");
			System.out.println("[SayBlockTest] not OP: refused as expected. Heard: " + SayBlockClient.lastHeard);

			// 2) OP: sentence with three blocks in it
			server.runCommand("op " + name);
			ctx.waitFor(mc -> SayBlockClient.clearer.canUse(mc.player), 200);
			camera(server, name, cx, top, cz);
			conn.waitForChunksRender();
			SayBlockClient.lastHeardAt = 0;
			shot(ctx, "sayblock-01-before");
			Map<String, Integer> before = count(server, cx, cz, "stone", "deepslate", "furnace", "dirt", "grass_block", "oak_log");
			System.out.println("[SayBlockTest] before: " + before);

			// sentence 1: dirt, grass, oak logs
			sayFile(ctx, server, name, cx, top, cz, "s2.wav", true);
			report("s2", server, cx, cz);
			Map<String, Integer> a = count(server, cx, cz, "stone", "deepslate", "furnace", "dirt", "grass_block", "oak_log");
			for (String b : new String[]{"dirt", "grass_block", "oak_log"}) if (a.get(b) > 3) throw new AssertionError(b + " still there: " + a.get(b));
			if (a.get("stone") == 0) throw new AssertionError("stone was cleared but never said");
			// sentence 2: leaves (a whole group)
			sayFile(ctx, server, name, cx, top, cz, "s3.wav", true);
			report("s3", server, cx, cz);
			if (countTag(server, cx, cz) != 0) throw new AssertionError("leaves still there");
			camera(server, name, cx, top, cz);
			conn.waitForChunksRender();
			shot(ctx, "sayblock-02-after-dirt-grass-logs-leaves");
			// sentence 3: three blocks in one normal sentence
			sayFile(ctx, server, name, cx, top, cz, "s1.wav", true);
			report("s1", server, cx, cz);
			Map<String, Integer> b3 = count(server, cx, cz, "stone", "deepslate", "furnace", "dirt", "grass_block", "oak_log");
			for (String b : new String[]{"stone", "deepslate", "furnace"}) if (b3.get(b) > 3) throw new AssertionError(b + " still there: " + b3.get(b));
			camera(server, name, cx, top, cz);
			conn.waitForChunksRender();
			shot(ctx, "sayblock-03-after-stone-deepslate-furnace");

			// the menu
			ctx.setScreen(() -> new SettingsScreen(null));
			ctx.waitTicks(10);
			shot(ctx, "sayblock-04-menu");
			ctx.setScreen(() -> null);
			System.out.println("[SayBlockTest] ALL PASSED");
		}
	}

	/** Stand at the centre, play a recorded sentence into the speech pipeline, wait until all /fill commands ran. */
	private static void sayFile(ClientGameTestContext ctx, TestDedicatedServerContext server, String name, int cx, int top, int cz, String file, boolean expectClear) {
		server.runCommand("tp " + name + " " + cx + " " + (top + 2) + " " + cz + " 0 90");
		ctx.waitTicks(10);
		long heardAt = SayBlockClient.lastHeardAt;
		SayBlockClient.speech.feed(load(file));
		ctx.waitFor(mc -> SayBlockClient.lastHeardAt != heardAt, 600);
		ctx.waitTicks(2);
		if (expectClear) {
			ctx.waitFor(mc -> SayBlockClient.clearer.pending() == 0, 600);
			ctx.waitTicks(20);
		}
	}

	private static void report(String file, TestDedicatedServerContext server, int cx, int cz) {
		System.out.println("[SayBlockTest] " + file + " heard: \"" + SayBlockClient.lastHeard + "\" -> " + SayBlockClient.lastBlocks
			+ " (" + SayBlockClient.speech.lastLatencyMs + " ms) now: " + count(server, cx, cz, "stone", "deepslate", "furnace", "dirt", "grass_block", "oak_log"));
	}

	private static int countTag(TestDedicatedServerContext server, int cx, int cz) {
		return server.computeOnServer((MinecraftServer s) -> {
			ServerLevel lvl = s.overworld();
			int n = 0;
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			for (int x = cx - 25; x <= cx + 25; x++)
				for (int z = cz - 25; z <= cz + 25; z++)
					for (int y = lvl.getMinY(); y <= lvl.getMaxY(); y++)
						if (lvl.getBlockState(p.set(x, y, z)).is(net.minecraft.tags.BlockTags.LEAVES)) n++;
			return n;
		});
	}

	private static void shot(ClientGameTestContext ctx, String name) {
		ctx.runOnClient(mc -> { mc.gui.toastManager().clear(); mc.gui.hud.getChat().clearMessages(false); });
		ctx.waitTicks(3);
		ctx.takeScreenshot(name);
	}

	private static int camY;

	private static void camera(TestDedicatedServerContext server, String name, int cx, int top, int cz) {
		int y = Math.max(top + 14, camY + 6);
		double pitch = Math.toDegrees(Math.atan2(y - (top - 20), 33));
		server.runCommand("tp " + name + " " + (cx - 33) + " " + y + " " + cz + " -90 " + (int) Math.min(70, pitch));
		if (true) return;
		server.runCommand("tp " + name + " " + (cx - 33) + " " + (top + 14) + " " + cz + " -90 42");
	}

	private static Map<String, Integer> count(TestDedicatedServerContext server, int cx, int cz, String... ids) {
		return server.computeOnServer((MinecraftServer s) -> {
			ServerLevel lvl = s.overworld();
			Map<Block, String> want = new java.util.HashMap<>();
			Map<String, Integer> out = new TreeMap<>();
			for (String id : ids) { want.put(BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(id)), id); out.put(id, 0); }
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			for (int x = cx - 25; x <= cx + 25; x++)
				for (int z = cz - 25; z <= cz + 25; z++)
					for (int y = lvl.getMinY(); y <= lvl.getMaxY(); y++) {
						String n = want.get(lvl.getBlockState(p.set(x, y, z)).getBlock());
						if (n != null) out.merge(n, 1, Integer::sum);
					}
			return out;
		});
	}

	private static float[] load(String file) {
		try (var in = AudioSystem.getAudioInputStream(new BufferedInputStream(SayBlockGameTest.class.getResourceAsStream("/sayblock-test/" + file)))) {
			byte[] b = in.readAllBytes();
			float[] s = new float[b.length / 2];
			for (int i = 0; i < s.length; i++) s[i] = (short) ((b[2 * i] & 0xff) | (b[2 * i + 1] << 8)) / 32768f;
			// pad with half a second of silence like a real pause
			return java.util.Arrays.copyOf(s, s.length + 8000);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	private static void installModel() {
		try {
			String src = System.getenv("SAYBLOCK_TEST_MODEL");
			if (src == null) throw new IllegalStateException("set SAYBLOCK_TEST_MODEL to a ggml-base.en.bin");
			Files.createDirectories(Models.dir());
			Path dst = Models.file("base.en");
			if (!Models.have("base.en")) Files.copy(Path.of(src), dst);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}
}
