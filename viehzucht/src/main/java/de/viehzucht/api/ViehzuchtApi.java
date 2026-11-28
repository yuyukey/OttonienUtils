package de.viehzucht.api;

import de.viehzucht.data.AnimalInfo;
import de.viehzucht.data.AnimalStore;
import net.minecraft.world.entity.Entity;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Schnittstelle für andere Mods (z. B. Gestüt): eigene Angaben auf der Tafel zeigen und die Werte lesen, die der
 * Server zu einem Tier geschickt hat. So gibt es nur eine Tafel neben dem Fadenkreuz.
 */
public final class ViehzuchtApi {
	/** Ergänzt die Tafel eines Tieres. Alles darf null liefern, dann bleibt die Tafel wie sie ist. */
	public interface CardExtension {
		/** Name im Kopf der Tafel statt des Namens über dem Tier. Der Servername wandert dann in die Fußzeile. */
		default String title(Entity e) {
			return null;
		}

		/** Farbe für {@link #title}. */
		default int titleColor(Entity e) {
			return 0xF3EBDB;
		}

		/** Kurzer Hinweis ganz unten, z. B. „[H] benennen“. */
		default String hint(Entity e) {
			return null;
		}
	}

	private static final List<CardExtension> EXTENSIONS = new CopyOnWriteArrayList<>();

	private ViehzuchtApi() {
	}

	public static void register(CardExtension extension) {
		EXTENSIONS.add(extension);
	}

	public static List<CardExtension> extensions() {
		return EXTENSIONS;
	}

	/** Zeilen der letzten Server-Info zu diesem Tier („Leben“ → „25“, „Geschwindigkeit“ → „14.97 Blöcke/s“ …), sonst leer. */
	public static Map<String, String> serverValues(UUID id) {
		Map<String, String> out = new LinkedHashMap<>();
		AnimalInfo info = AnimalStore.get(id);
		if (info == null || !info.hasCapture()) return out;
		for (AnimalInfo.Line l : info.lines) out.put(l.key, l.value);
		return out;
	}

	/** Wann die letzte Server-Info zu diesem Tier kam, 0 = nie. */
	public static long capturedAt(UUID id) {
		AnimalInfo info = AnimalStore.get(id);
		return info == null ? 0 : info.capturedAt;
	}
}
