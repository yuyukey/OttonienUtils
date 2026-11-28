package de.advancedtab;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Einstellungen in config/advancedtab.json. */
public final class Config {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Config instance = new Config();

	/** Eigenes Bündnis: mehrere Gefolge, die zusammen gezählt und angezeigt werden. */
	public static final class Group {
		public String name = "Neues Bündnis";
		public List<String> factions = new ArrayList<>();
		/** Farbe des Rahmens in der TAB-Liste (RGB); 0 = automatisch nach Reihenfolge. */
		public int color = 0;

		public Group() {
		}

		public Group(String name, List<String> factions) {
			this.name = name;
			this.factions = new ArrayList<>(factions);
		}
	}

	/** TAB-Liste nach Bündnissen/Gefolgen sortieren. */
	public boolean enabled = true;
	/** Unter der Liste anzeigen, wie viele je Bündnis/Gefolge online sind. */
	public boolean showCounts = true;
	/** Spieler eines Bündnisses in der Liste farbig umrahmen. */
	public boolean boxes = true;
	/** Nur auf Servern mit „ottonien“ in der Adresse (andere Server behalten ihre Liste). */
	public boolean onlyOnOttonien = true;
	/** Reihenfolge der Bündnisse und Gefolge in der Liste. */
	public enum SortMode {
		/** Die meisten Spieler online zuerst. */
		ONLINE("Nach Anzahl online"),
		/** Bündnisse in der Reihenfolge der Einstellungen. */
		CUSTOM("Eigene"),
		/** Höchster Stand zuerst (Herzogtum, Grafschaft, Freiherrschaft …). */
		RANK("Nach Stand");

		public final String label;

		SortMode(String label) {
			this.label = label;
		}
	}

	public SortMode sortMode = SortMode.ONLINE;
	/** Nur zum Einlesen alter Einstellungen (bis 0.2.2); wird nicht mehr gespeichert. */
	public Boolean customOrder;
	public List<Group> groups = new ArrayList<>();

	public static Config get() {
		return instance;
	}

	/** Sortieren, Rahmen und Anzahl gerade aktiv (an und, falls verlangt, auf Ottonien). */
	public static boolean activeHere() {
		if (!instance.enabled) return false;
		if (!instance.onlyOnOttonien) return true;
		var server = net.minecraft.client.Minecraft.getInstance().getCurrentServer();
		return server != null && server.ip.toLowerCase(Locale.ROOT).contains("ottonien");
	}

	/** Auswahl an Rahmenfarben: kräftig, aber nicht grell. */
	public static final int[] PALETTE = {0xE0A030, 0x4FA3E0, 0x6CC24A, 0xD9534F, 0xB07FE0, 0x3FC1B0, 0xE07FB5, 0xD8D8D8, 0xC8873A, 0x8FA0FF};

	/** Rahmenfarbe eines Bündnisses (eigene oder automatisch aus der Palette). */
	public int colorOf(Group g) {
		if (g.color != 0) return g.color;
		int i = groups.indexOf(g);
		return PALETTE[Math.floorMod(i, PALETTE.length)];
	}

	/**
	 * Bündnis, zu dem das Gefolge gehört, oder null. Teilen sich mehrere Gefolge ein Wappen („A / B“), zählt das
	 * Bündnis des ersten davon, das in einem Bündnis steht.
	 */
	public Group groupOf(String faction) {
		if (faction == null) return null;
		Group exact = groupOfSingle(faction);
		if (exact != null || !faction.contains(" / ")) return exact;
		for (String part : faction.split(" / ")) {
			Group g = groupOfSingle(part.strip());
			if (g != null) return g;
		}
		return null;
	}

	private Group groupOfSingle(String faction) {
		String f = faction.toLowerCase(Locale.ROOT);
		for (Group g : groups)
			for (String member : g.factions)
				if (member.toLowerCase(Locale.ROOT).equals(f)) return g;
		return null;
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("advancedtab.json");
	}

	public static void load() {
		Path p = path();
		if (Files.exists(p)) {
			try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
				Config c = GSON.fromJson(r, Config.class);
				if (c != null) instance = c;
			} catch (Exception e) {
				AdvancedTabClient.LOGGER.warn("Einstellungen konnten nicht gelesen werden", e);
			}
		}
		if (instance.sortMode == null) instance.sortMode = Boolean.TRUE.equals(instance.customOrder) ? SortMode.CUSTOM : SortMode.ONLINE;
		instance.customOrder = null;
		if (instance.groups == null) instance.groups = new ArrayList<>();
		instance.groups.removeIf(g -> g == null);
		for (Group g : instance.groups) {
			if (g.name == null || g.name.isBlank()) g.name = "Bündnis";
			if (g.factions == null) g.factions = new ArrayList<>();
		}
		save();
	}

	public static void save() {
		try (Writer w = Files.newBufferedWriter(path(), StandardCharsets.UTF_8)) {
			GSON.toJson(instance, w);
		} catch (IOException e) {
			AdvancedTabClient.LOGGER.warn("Einstellungen konnten nicht gespeichert werden", e);
		}
	}
}
