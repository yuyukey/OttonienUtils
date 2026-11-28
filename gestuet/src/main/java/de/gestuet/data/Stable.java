package de.gestuet.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import de.gestuet.GestuetClient;
import de.gestuet.mixin.HorseAccessor;
import de.gestuet.mixin.LlamaAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.animal.equine.Markings;
import net.minecraft.world.entity.animal.equine.Variant;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Alle benannten Pferde, je Server in config/gestuet/&lt;server&gt;.json. Ein Pferd gehört zum Gestüt, sobald man ihm
 * einen Namen gibt. Solange es geladen ist, merkt sich die Mod laufend Ort, Werte und Aussehen.
 */
public final class Stable {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Type TYPE = new TypeToken<LinkedHashMap<UUID, HorseEntry>>() {
	}.getType();
	private static final long SAVE_EVERY_MS = 30_000;

	private static String server;
	private static Map<UUID, HorseEntry> horses = new LinkedHashMap<>();
	private static boolean dirty;
	private static long lastSave;
	private static int tick;
	/** Geladene Pferde nach UUID, jede Sekunde neu gesammelt. */
	private static final Map<UUID, AbstractHorse> loaded = new HashMap<>();
	/** Ersatz-Tiere für die Vorschau im Menü, wenn das echte Pferd nicht geladen ist. */
	private static final Map<UUID, LivingEntity> dummies = new HashMap<>();

	private Stable() {
	}

	public static void switchTo(String serverKey) {
		if (serverKey.equals(server)) return;
		save();
		server = serverKey;
		horses = load();
		loaded.clear();
		dummies.clear();
	}

	private static Path file() {
		String safe = server == null ? "unbekannt" : server.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
		return FabricLoader.getInstance().getConfigDir().resolve("gestuet").resolve(safe + ".json");
	}

	private static Map<UUID, HorseEntry> load() {
		Path p = file();
		if (Files.exists(p)) {
			try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
				Map<UUID, HorseEntry> m = GSON.fromJson(r, TYPE);
				if (m != null) return new LinkedHashMap<>(m);
			} catch (Exception e) {
				GestuetClient.LOGGER.warn("Konnte {} nicht lesen", p, e);
			}
		}
		return new LinkedHashMap<>();
	}

	public static void save() {
		if (server == null || !dirty) return;
		Path p = file();
		try {
			Files.createDirectories(p.getParent());
			Path tmp = p.resolveSibling(p.getFileName() + ".tmp");
			try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
				GSON.toJson(horses, TYPE, w);
			}
			Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING);
			dirty = false;
			lastSave = System.currentTimeMillis();
		} catch (IOException e) {
			GestuetClient.LOGGER.warn("Konnte das Gestüt nicht speichern", e);
		}
	}

	public static void markDirty() {
		dirty = true;
	}

	public static Map<UUID, HorseEntry> all() {
		return horses;
	}

	public static HorseEntry get(UUID id) {
		return id == null ? null : horses.get(id);
	}

	public static boolean isMine(Entity e) {
		return e != null && horses.containsKey(e.getUUID());
	}

	/** Pferd ins Gestüt aufnehmen oder umbenennen. */
	public static HorseEntry name(AbstractHorse horse, String name) {
		HorseEntry e = horses.get(horse.getUUID());
		if (e == null) {
			e = new HorseEntry();
			e.addedAt = System.currentTimeMillis();
			horses.put(horse.getUUID(), e);
		}
		e.name = name.strip();
		observe(e, horse);
		dirty = true;
		save();
		return e;
	}

	public static void rename(UUID id, String name) {
		HorseEntry e = horses.get(id);
		if (e == null || name.isBlank() || name.strip().equals(e.name)) return;
		e.name = name.strip();
		dirty = true;
	}

	public static void remove(UUID id) {
		if (horses.remove(id) != null) {
			dirty = true;
			dummies.remove(id);
			save();
		}
	}

	/** Alles übernehmen, was der Client über das Pferd weiß. */
	public static void observe(HorseEntry e, AbstractHorse h) {
		e.type = EntityType.getKey(h.getType()).toString();
		if (GestuetClient.VIEHZUCHT) de.gestuet.compat.ViehzuchtCompat.copyValues(h.getUUID(), e);
		e.baby = h.isBaby();
		if (h instanceof Horse horse) e.variant = ((HorseAccessor) horse).gestuet$getTypeVariant();
		else if (h instanceof Llama llama) e.variant = llama.getVariant().getId();
		if (h.hasCustomName()) e.breed = h.getCustomName().getString();
		e.x = h.getX();
		e.y = h.getY();
		e.z = h.getZ();
		e.dim = h.level().dimension().identifier().toString();
		e.seenAt = System.currentTimeMillis();
	}

	public static void tick(Minecraft mc) {
		if (mc.level == null) return;
		if (++tick % 20 == 0) {
			loaded.clear();
			for (Entity en : mc.level.entitiesForRendering())
				if (en instanceof AbstractHorse h) loaded.put(h.getUUID(), h);
		}
		// eigene Pferde jede halbe Sekunde nachführen, das eigene Reittier jeden Tick
		if (tick % 10 == 0) {
			for (Map.Entry<UUID, AbstractHorse> en : loaded.entrySet()) {
				HorseEntry e = horses.get(en.getKey());
				AbstractHorse h = en.getValue();
				if (e == null || h.isRemoved() || h.level() != mc.level) continue;
				observe(e, h);
				dirty = true;
			}
		} else if (mc.player != null && mc.player.getVehicle() instanceof AbstractHorse h) {
			HorseEntry e = horses.get(h.getUUID());
			if (e != null) observe(e, h);
		}
		if (dirty && System.currentTimeMillis() - lastSave > SAVE_EVERY_MS) save();
	}

	/** Das geladene Pferd mit dieser UUID oder null. */
	public static AbstractHorse loaded(UUID id) {
		AbstractHorse h = loaded.get(id);
		if (h != null && !h.isRemoved()) return h;
		loaded.remove(id);
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return null;
		for (Entity en : mc.level.entitiesForRendering())
			if (en instanceof AbstractHorse a && a.getUUID().equals(id)) {
				loaded.put(id, a);
				return a;
			}
		return null;
	}

	/** Tier für die Vorschau: das echte, wenn es geladen ist, sonst ein Nachbau mit gleichem Fell. */
	public static LivingEntity preview(UUID id, HorseEntry e) {
		AbstractHorse real = loaded(id);
		if (real != null) return real;
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || e == null) return null;
		LivingEntity d = dummies.get(id);
		if (d != null && d.level() == level) return d;
		Entity made = EntityType.byString(e.type).map(t -> (Entity) t.create(level, EntitySpawnReason.LOAD)).orElse(null);
		if (!(made instanceof LivingEntity living)) return null;
		if (living instanceof Horse horse && e.variant >= 0) ((HorseAccessor) horse).gestuet$setTypeVariant(e.variant);
		if (living instanceof Llama llama && e.variant >= 0) ((LlamaAccessor) llama).gestuet$setVariant(Llama.Variant.byId(e.variant));
		if (living instanceof AbstractHorse ah) ah.setAge(e.baby ? -24000 : 0);
		dummies.put(id, living);
		return living;
	}

	/** Fell in Worten, z. B. „Fuchs, weiße Abzeichen“. */
	public static String coat(HorseEntry e) {
		if (e.variant < 0) return null;
		if ("minecraft:horse".equals(e.type)) {
			String base = switch (Variant.byId(e.variant & 0xFF)) {
				case WHITE -> "Schimmel";
				case CREAMY -> "Isabell";
				case CHESTNUT -> "Fuchs";
				case BROWN -> "Brauner";
				case BLACK -> "Rappe";
				case GRAY -> "Grauschimmel";
				case DARK_BROWN -> "Dunkelbrauner";
			};
			String marks = switch (Markings.byId((e.variant >> 8) & 0xFF)) {
				case NONE -> null;
				case WHITE -> "weiße Abzeichen";
				case WHITE_FIELD -> "weiß gescheckt";
				case WHITE_DOTS -> "weiße Tupfen";
				case BLACK_DOTS -> "schwarze Tupfen";
			};
			return marks == null ? base : base + ", " + marks;
		}
		if (e.type.endsWith("llama")) {
			return switch (Llama.Variant.byId(e.variant)) {
				case CREAMY -> "Cremefarben";
				case WHITE -> "Weiß";
				case BROWN -> "Braun";
				case GRAY -> "Grau";
			};
		}
		return null;
	}

	/** Art in Worten aus der Entity-ID („Pferd“, „Esel“ …). */
	public static String typeName(HorseEntry e) {
		return EntityType.byString(e.type).map(t -> t.getDescription().getString()).orElse("Pferd");
	}

	/** Was der Server über das Tier schreibt, sonst die Art: „Reitpferd“, „Esel“. */
	public static String kind(HorseEntry e) {
		return e.breed != null && !e.breed.isBlank() ? e.breed : typeName(e);
	}

	public static String dimName(String dim) {
		if (dim == null) return "";
		return switch (dim) {
			case "minecraft:overworld" -> "Oberwelt";
			case "minecraft:the_nether" -> "Nether";
			case "minecraft:the_end" -> "End";
			default -> dim.substring(dim.indexOf(':') + 1);
		};
	}

	/** Dimension der aktuellen Welt als Text. */
	public static String currentDim() {
		Minecraft mc = Minecraft.getInstance();
		return mc.level == null ? null : mc.level.dimension().identifier().toString();
	}
}
