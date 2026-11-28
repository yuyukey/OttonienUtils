package de.gestuet.compat;

import de.gestuet.GestuetClient;
import de.gestuet.Names;
import de.gestuet.data.HorseEntry;
import de.gestuet.data.Stable;
import de.viehzucht.api.ViehzuchtApi;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;

import java.util.Map;
import java.util.UUID;

/**
 * Verbindung zu Viehzucht: Gestüt zeigt nichts eigenes neben dem Fadenkreuz, sondern schreibt den Namen und den
 * Hinweis zum Benennen in Viehzuchts Tafel. Die Werte des Servers liest es von dort. Nur laden, wenn Viehzucht da ist.
 */
public final class ViehzuchtCompat {
	private ViehzuchtCompat() {
	}

	public static void init() {
		ViehzuchtApi.register(new ViehzuchtApi.CardExtension() {
			@Override
			public String title(Entity e) {
				if (!(e instanceof AbstractHorse) || !GestuetClient.isActive()) return null;
				HorseEntry h = Stable.get(e.getUUID());
				return h == null || h.name.isBlank() ? null : h.name;
			}

			@Override
			public int titleColor(Entity e) {
				return Names.NAME_COLOR;
			}

			@Override
			public String hint(Entity e) {
				if (!(e instanceof AbstractHorse) || !GestuetClient.isActive() || Stable.isMine(e)) return null;
				return "[" + GestuetClient.openKey.getTranslatedKeyMessage().getString() + "] benennen";
			}
		});
	}

	/** Neueste Werte des Servers übernehmen, falls Viehzucht neuere hat. */
	public static void copyValues(UUID id, HorseEntry e) {
		long at = ViehzuchtApi.capturedAt(id);
		if (at <= 0 || at <= e.valuesAt) return;
		Map<String, String> v = ViehzuchtApi.serverValues(id);
		if (v.isEmpty()) return;
		e.values = new java.util.LinkedHashMap<>(v);
		e.valuesAt = at;
	}
}
