package com.tingting.sayblock;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class SayBlockClient implements ClientModInitializer {
	public static final String MOD_ID = "sayblock";
	public static final Logger LOG = LoggerFactory.getLogger("SayBlock");

	public static Config config;
	public static Speech speech;
	public static Clearer clearer;
	public static BlockMatcher matcher;

	// What the HUD and menu show
	public static volatile String lastHeard = "";
	public static volatile String lastBlocks = "";
	public static volatile long lastHeardAt = 0;

	private static KeyMapping menuKey;
	private static final Map<String, Long> cooldowns = new HashMap<>();

	@Override
	public void onInitializeClient() {
		config = Config.load();
		clearer = new Clearer();
		speech = new Speech(config, text -> Minecraft.getInstance().execute(() -> heard(text)));

		KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
		menuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sayblock.menu", InputConstants.KEY_K, cat));

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (menuKey.consumeClick()) mc.gui.setScreen(new SettingsScreen(mc.gui.screen()));
			clearer.tick(mc);
		});
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
			matcher = BlockMatcher.build(handler.registryAccess());
			LOG.info("SayBlock: {} spoken block names ready", matcher.size());
			speech.start();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
			speech.stop();
			clearer.cancel();
			matcher = null;
		});
		ClientReceiveMessageEvents.ALLOW_GAME.register((msg, overlay) -> overlay || clearer.allowMessage(msg));
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "hud"), Hud::extract);
	}

	/** Called on the game thread with each sentence Whisper heard. */
	static void heard(String text) {
		Minecraft mc = Minecraft.getInstance();
		lastHeard = text;
		lastHeardAt = System.currentTimeMillis();
		if (matcher == null || mc.player == null || !config.enabled) { lastBlocks = ""; return; }
		List<BlockMatcher.Target> found = matcher.find(text);
		long now = System.currentTimeMillis();
		found.removeIf(t -> now - cooldowns.getOrDefault(t.name(), 0L) < config.cooldown * 1000L);
		lastBlocks = found.stream().map(BlockMatcher.Target::name).collect(Collectors.joining(", "));
		if (config.chatLog) {
			mc.player.sendSystemMessage(Component.literal("§7[SayBlock] \"" + text + "\"" + (found.isEmpty() ? "" : " §c→ " + lastBlocks)));
		}
		if (found.isEmpty()) return;
		if (clearer.clear(mc.player, found, config.radius)) {
			for (BlockMatcher.Target t : found) cooldowns.put(t.name(), now);
		}
	}
}
