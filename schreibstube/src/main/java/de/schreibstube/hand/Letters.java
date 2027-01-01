package de.schreibstube.hand;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import de.schreibstube.Config;
import de.schreibstube.SchreibstubeClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.ObjectContents;
import net.minecraft.network.chat.contents.objects.AtlasSprite;
import net.minecraft.resources.Identifier;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Merkt sich, welche Briefe schon geöffnet sind und welches Wappen ihre Absender führen. */
public final class Letters {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final int MAX_OPENED = 3000;

	private static class Data {
		LinkedHashSet<String> opened = new LinkedHashSet<>();
		/** Absender (klein geschrieben) → Wappen-Textur, für Briefe von Spielern, die gerade nicht online sind. */
		Map<String, String> banners = new HashMap<>();
	}

	private static Data data;
	/** Wappen aller Spieler, die in dieser Sitzung in der TAB-Liste standen. Wird nicht gespeichert. */
	private static final Map<String, Identifier> SEEN = new HashMap<>();
	private static int ticks;

	private Letters() {
	}

	/**
	 * Kennung eines Briefs. Nur die Längen der Seiten, nicht ihr Wortlaut: Wer schlecht lesen kann, bekommt vom Server
	 * verdrehte Wörter, und die können bei jedem Öffnen anders sein.
	 */
	public static String id(String sender, String lore, List<String> pages) {
		StringBuilder sb = new StringBuilder(sender.toLowerCase(Locale.ROOT)).append('|').append(lore);
		for (String p : pages) sb.append('|').append(p.length());
		return Integer.toHexString(Hand.hash(sb.toString())) + Integer.toHexString(sb.toString().hashCode());
	}

	public static boolean isOpened(String id) {
		return data().opened.contains(id);
	}

	public static void setOpened(String id) {
		if (!data().opened.add(id)) return;
		while (data.opened.size() > MAX_OPENED) data.opened.remove(data.opened.getFirst());
		save();
	}

	public static void tick(Minecraft mc) {
		if (++ticks % 200 == 0) scan(mc);
	}

	private static void scan(Minecraft mc) {
		ClientPacketListener net = mc.getConnection();
		if (net == null) return;
		for (PlayerInfo info : net.getOnlinePlayers()) {
			Identifier banner = banner(info.getTabListDisplayName());
			if (banner != null) SEEN.put(info.getProfile().name().toLowerCase(Locale.ROOT), banner);
		}
	}

	/** Wappen des Absenders als Textur, null wenn unbekannt. */
	public static Identifier bannerOf(String sender) {
		Minecraft mc = Minecraft.getInstance();
		scan(mc);
		String key = sender.toLowerCase(Locale.ROOT);
		Identifier now = SEEN.get(key);
		String old = data().banners.get(key);
		if (now != null && !now.toString().equals(old)) {
			data.banners.put(key, now.toString());
			save();
		}
		Identifier id = now != null ? now : old == null ? null : Identifier.tryParse(old);
		return id != null && mc.getResourceManager().getResource(id).isPresent() ? id : null;
	}

	/** Das Wappen steht als Bild im Namen in der TAB-Liste. */
	public static Identifier banner(Component name) {
		if (name == null) return null;
		if (name.getContents() instanceof ObjectContents obj && obj.contents() instanceof AtlasSprite sprite) {
			Identifier id = sprite.sprite();
			if (id.getPath().contains("wappen_") && !id.getPath().endsWith("kein_wappen")) {
				return Identifier.fromNamespaceAndPath(id.getNamespace(), "textures/" + id.getPath() + ".png");
			}
		}
		for (Component c : name.getSiblings()) {
			Identifier id = banner(c);
			if (id != null) return id;
		}
		return null;
	}

	private static Path file() {
		return Config.dir().resolve("gelesen.json");
	}

	private static Data data() {
		if (data != null) return data;
		data = new Data();
		if (Files.exists(file())) {
			try (Reader r = Files.newBufferedReader(file(), StandardCharsets.UTF_8)) {
				Data d = GSON.fromJson(r, Data.class);
				if (d != null && d.opened != null && d.banners != null) data = d;
			} catch (Exception e) {
				SchreibstubeClient.LOGGER.warn("Konnte {} nicht lesen", file(), e);
			}
		}
		return data;
	}

	private static void save() {
		try {
			Files.createDirectories(file().getParent());
			try (Writer w = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
				GSON.toJson(data, w);
			}
		} catch (Exception e) {
			SchreibstubeClient.LOGGER.warn("Konnte {} nicht speichern", file(), e);
		}
	}
}
