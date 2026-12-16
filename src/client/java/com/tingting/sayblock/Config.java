package com.tingting.sayblock;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** Settings, saved to config/sayblock.json. */
public class Config {
	public boolean enabled = true;
	/** Microphone name as Java Sound reports it; empty = system default. */
	public String mic = "";
	/** 0..100: higher picks up quieter speech (and more background noise). */
	public int sensitivity = 55;
	/** Blocks are cleared in a (2r+1) x (2r+1) column around you. 25 = 51x51. */
	public int radius = 25;
	/** Whisper model: tiny.en (Fast), base.en (Balanced), small.en (Accurate). */
	public String model = "base.en";
	/** Seconds before the same block can be triggered again. */
	public int cooldown = 2;
	public boolean hud = true;
	/** Also print what it heard in your own chat. */
	public boolean chatLog = false;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("sayblock.json"); }

	public static Config load() {
		try {
			if (Files.exists(file())) {
				Config c = GSON.fromJson(Files.readString(file()), Config.class);
				if (c != null) return c;
			}
		} catch (Exception e) {
			SayBlockClient.LOG.warn("SayBlock: could not read config, using defaults", e);
		}
		Config c = new Config();
		c.save();
		return c;
	}

	public void save() {
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), GSON.toJson(this));
		} catch (Exception e) {
			SayBlockClient.LOG.warn("SayBlock: could not save config", e);
		}
	}
}
