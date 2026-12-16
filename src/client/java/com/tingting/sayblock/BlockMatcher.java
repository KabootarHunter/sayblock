package com.tingting.sayblock;

import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Finds every block named in a sentence. Every block in the game counts.
 *
 * Words are compared with spaces removed, so "deep slate" = "deepslate" and "nether rack" = "netherrack".
 * At each word the longest block name wins: "stone bricks" -> stone bricks, "stone pickaxe" -> stone.
 * Group words clear the whole group: "log", "ore", "door", "wool", "leaves", "planks"...
 * Material words clear the ore and the block: "diamond" -> diamond ore, deepslate diamond ore, block of diamond.
 */
public class BlockMatcher {
	/** What a spoken name clears. predicates are /fill filters: "minecraft:stone" or "#minecraft:logs". */
	public record Target(String name, List<String> predicates) {}

	private static final Set<String> NEVER = Set.of("air", "cave_air", "void_air", "structure_void", "barrier", "light", "moving_piston", "piston_head");
	private static final int MAX_WORDS = 4;

	private final Map<String, Target> byKey = new HashMap<>();

	public static BlockMatcher build(RegistryAccess access) {
		BlockMatcher m = new BlockMatcher();
		m.index(access);
		return m;
	}

	public int size() { return byKey.size(); }

	private static String key(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", ""); }

	private void index(RegistryAccess access) {
		Map<String, Identifier> exact = new LinkedHashMap<>();          // key -> block
		Map<String, Set<Identifier>> family = new LinkedHashMap<>();    // last word -> blocks
		Map<String, Set<Identifier>> material = new LinkedHashMap<>();  // "diamond" -> ores + block
		Map<String, Set<Identifier>> extra = new LinkedHashMap<>();     // "torch" -> wall_torch

		for (Block b : BuiltInRegistries.BLOCK) {
			Identifier id = BuiltInRegistries.BLOCK.getKey(b);
			String path = id.getPath();
			if (NEVER.contains(path)) continue;
			// prefer vanilla when a mod reuses a name
			exact.merge(key(path), id, (a, c) -> a.getNamespace().equals("minecraft") ? a : c);
			// torches/signs/banners/skulls on walls are separate blocks: "torch" should clear wall torches too
			String standing = path.replace("_wall_", "_").replaceFirst("^wall_", "");
			if (!standing.equals(path)) extra.computeIfAbsent(key(standing), k -> new LinkedHashSet<>()).add(id);
			String[] w = path.split("_");
			if (w.length > 1) family.computeIfAbsent(w[w.length - 1], k -> new LinkedHashSet<>()).add(id);
			// ores: "iron ore" also clears deepslate iron ore; "iron" clears the ores and block of iron
			if (path.endsWith("_ore")) {
				String mat = path.substring(0, path.length() - 4).replaceFirst("^(deepslate|nether)_", "");
				material.computeIfAbsent(mat, k -> new LinkedHashSet<>()).add(id);
				family.computeIfAbsent(mat + "_ore", k -> new LinkedHashSet<>()).add(id);
			}
		}
		for (var e : material.entrySet()) {
			String mat = e.getKey();
			Identifier block = Identifier.withDefaultNamespace(mat + "_block");
			if (BuiltInRegistries.BLOCK.containsKey(block)) e.getValue().add(block);
		}
		Identifier wire = Identifier.withDefaultNamespace("redstone_wire");
		if (material.containsKey("redstone") && BuiltInRegistries.BLOCK.containsKey(wire)) material.get("redstone").add(wire);
		// lapis lazuli / nether quartz spoken the short way
		if (material.containsKey("lapis")) material.put("lapislazuli", material.get("lapis"));

		Map<Set<Identifier>, String> tagFor = tagIndex(access);
		Set<String> tags = new HashSet<>();
		access.lookupOrThrow(Registries.BLOCK).listTags().forEach(t -> tags.add("#" + t.key().location()));
		knownTags = tags;

		// 1) every block by its own name (plus its wall version)
		for (var e : exact.entrySet()) {
			Set<Identifier> set = new LinkedHashSet<>();
			set.add(e.getValue());
			set.addAll(extra.getOrDefault(e.getKey(), Set.of()));
			put(e.getKey(), e.getValue().getPath(), set, tagFor);
		}
		// "iron ore" = iron ore + deepslate iron ore
		for (var e : family.entrySet()) {
			if (e.getKey().endsWith("_ore") && e.getValue().size() >= 2) put(key(e.getKey()), e.getKey(), e.getValue(), tagFor);
		}
		// 2) groups ("log", "ore", "door") and "iron ore" style names, where no single block has that name
		for (var e : family.entrySet()) {
			String k = key(e.getKey());
			if (e.getValue().size() >= 2 && !byKey.containsKey(k)) put(k, e.getKey(), e.getValue(), tagFor);
		}
		// 3) materials ("diamond", "iron", "redstone")
		for (var e : material.entrySet()) {
			String k = key(e.getKey());
			if (!byKey.containsKey(k)) put(k, e.getKey(), e.getValue(), tagFor);
		}
		// 4) everyday words for groups of blocks
		alias("wood", tagFor, "#minecraft:logs", "#minecraft:planks");
		alias("log", tagFor, "#minecraft:logs");
		alias("tree", tagFor, "#minecraft:logs", "#minecraft:leaves");
		alias("leaf", tagFor, "#minecraft:leaves");
		alias("plank", tagFor, "#minecraft:planks");
		alias("grass", tagFor, "minecraft:grass_block", "minecraft:short_grass", "minecraft:tall_grass");
		alias("cobble", tagFor, "minecraft:cobblestone");
		alias("flower", tagFor, "#minecraft:flowers");
		alias("sapling", tagFor, "#minecraft:saplings");
		alias("wool", tagFor, "#minecraft:wool");
		alias("bed", tagFor, "#minecraft:beds");
		alias("ore", tagFor, oreTags(access));
		alias("rail", tagFor, "#minecraft:rails");
		alias("sign", tagFor, "#minecraft:all_signs");
	}

	private Set<String> knownTags = Set.of();

	private void alias(String spoken, Map<Set<Identifier>, String> unused, String... predicates) {
		List<String> ok = new ArrayList<>();
		for (String p : predicates) {
			if (p.startsWith("#") ? knownTags.contains(p) : BuiltInRegistries.BLOCK.containsKey(Identifier.parse(p))) ok.add(p);
		}
		if (!ok.isEmpty()) byKey.put(key(spoken), new Target(spoken, ok));
	}

	private static String[] oreTags(RegistryAccess access) {
		List<String> out = new ArrayList<>();
		access.lookupOrThrow(Registries.BLOCK).listTags().forEach(t -> {
			Identifier id = t.key().location();
			if (id.getNamespace().equals("minecraft") && id.getPath().endsWith("_ores")) out.add("#" + id);
		});
		out.sort(null);
		return out.toArray(new String[0]);
	}

	/** Block tags by their exact member set, so a group can be cleared with one /fill per tag instead of one per block. */
	private static Map<Set<Identifier>, String> tagIndex(RegistryAccess access) {
		Map<Set<Identifier>, String> out = new HashMap<>();
		try {
			access.lookupOrThrow(Registries.BLOCK).listTags().forEach((HolderSet.Named<Block> t) -> {
				Set<Identifier> members = new HashSet<>();
				t.stream().forEach(h -> h.unwrapKey().ifPresent(k -> members.add(k.identifier())));
				if (members.size() >= 2) out.merge(members, "#" + t.key().location(), (a, b) -> a.length() <= b.length() ? a : b);
			});
		} catch (Exception e) {
			SayBlockClient.LOG.warn("SayBlock: could not read block tags", e);
		}
		return out;
	}

	private void put(String k, String name, Set<Identifier> blocks, Map<Set<Identifier>, String> tagFor) {
		if (k.length() < 3) return;
		List<String> preds = compress(blocks, tagFor);
		byKey.put(k, new Target(name.replace('_', ' '), preds));
	}

	/** Cover the blocks with as few /fill filters as possible: whole tags that fit inside the set, then single blocks. */
	private static List<String> compress(Set<Identifier> blocks, Map<Set<Identifier>, String> tagFor) {
		List<String> out = new ArrayList<>();
		if (blocks.size() == 1) { out.add(blocks.iterator().next().toString()); return out; }
		Set<Identifier> left = new LinkedHashSet<>(blocks);
		String exact = tagFor.get(blocks);
		if (exact != null) return List.of(exact);
		List<Map.Entry<Set<Identifier>, String>> fits = new ArrayList<>();
		for (var e : tagFor.entrySet()) if (blocks.containsAll(e.getKey())) fits.add(e);
		fits.sort(Comparator.comparingInt((Map.Entry<Set<Identifier>, String> e) -> e.getKey().size()).reversed());
		for (var e : fits) {
			if (left.isEmpty()) break;
			Set<Identifier> overlap = new HashSet<>(e.getKey());
			overlap.retainAll(left);
			if (overlap.size() >= 2) { out.add(e.getValue()); left.removeAll(e.getKey()); }
		}
		for (Identifier id : left) out.add(id.toString());
		return out;
	}

	/** Every block named in the sentence, in the order spoken, without repeats. */
	public List<Target> find(String sentence) {
		String[] words = sentence.toLowerCase(Locale.ROOT).replace("'", "").split("[^a-z]+");
		List<String> w = new ArrayList<>();
		for (String s : words) if (!s.isEmpty()) w.add(s);
		List<Target> found = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		int i = 0;
		outer:
		while (i < w.size()) {
			for (int len = Math.min(MAX_WORDS, w.size() - i); len >= 1; len--) {
				StringBuilder sb = new StringBuilder();
				boolean ok = true;
				for (int j = i; j < i + len; j++) {
					if (len > 1 && w.get(j).length() < 2) { ok = false; break; } // "a"/"i" never join a name
					sb.append(w.get(j));
				}
				if (!ok) continue;
				Target t = lookup(sb.toString());
				if (t != null) {
					if (seen.add(t.name())) found.add(t);
					i += len;
					continue outer;
				}
			}
			i++;
		}
		return found;
	}

	private Target lookup(String k) {
		if (k.length() < 3) return null;
		Target t = byKey.get(k);
		if (t != null) return t;
		// plurals: "logs", "torches", "leaves" -> "leaf"
		if (k.endsWith("ves") && (t = byKey.get(k.substring(0, k.length() - 3) + "f")) != null) return t;
		if (k.endsWith("es") && (t = byKey.get(k.substring(0, k.length() - 2))) != null) return t;
		if (k.endsWith("s") && (t = byKey.get(k.substring(0, k.length() - 1))) != null) return t;
		return null;
	}
}
