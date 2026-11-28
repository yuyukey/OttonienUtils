package de.gestuet;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Einstellungen in config/gestuet.json. */
public final class Config {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Config instance = new Config();

	/** Eigene Namen über den Pferden zeigen. */
	public boolean nameTags = true;
	/** Bis zu dieser Entfernung (Blöcke) steht der Name über dem Pferd. */
	public int nameRange = 24;
	/** Nur auf Servern mit „ottonien“ in der Adresse. Für Tests im Einzelspieler auf false setzen. */
	public boolean onlyOnOttonien = true;

	public static Config get() {
		return instance;
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("gestuet.json");
	}

	public static void load() {
		Path p = path();
		if (Files.exists(p)) {
			try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
				Config c = GSON.fromJson(r, Config.class);
				if (c != null) instance = c;
			} catch (Exception e) {
				GestuetClient.LOGGER.warn("Konnte {} nicht lesen, nehme Standardwerte", p, e);
			}
		}
		instance.nameRange = Math.clamp(instance.nameRange, 4, 64);
		instance.save();
	}

	public void save() {
		try {
			Files.createDirectories(path().getParent());
			try (Writer w = Files.newBufferedWriter(path(), StandardCharsets.UTF_8)) {
				GSON.toJson(this, w);
			}
		} catch (IOException e) {
			GestuetClient.LOGGER.warn("Konnte Einstellungen nicht speichern", e);
		}
	}
}
