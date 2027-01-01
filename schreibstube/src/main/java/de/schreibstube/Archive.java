package de.schreibstube;

import de.schreibstube.send.HeldLetter;
import de.schreibstube.text.RichText;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Gelesene Briefe, je einer als Textdatei in config/schreibstube/archiv: oben Absender, Empfänger und Datum, darunter der Text. */
public final class Archive {
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

	/** @param text alle Seiten, mit Seitenumbruch getrennt */
	public record Entry(Path path, String sender, String recipient, LocalDateTime read, String id, RichText text) {
		public List<RichText> pages() {
			List<RichText> out = new ArrayList<>();
			int start = 0;
			for (int i = 0; i <= text.length(); i++) {
				if (i < text.length() && text.charAt(i) != RichText.PAGE_BREAK) continue;
				out.add(text.sub(start, i));
				start = i + 1;
			}
			return out;
		}
	}

	private static List<Entry> entries;

	private Archive() {
	}

	public static Path folder() {
		return Config.dir().resolve("archiv");
	}

	/** Alle Briefe, die neuesten oben. Liest den Ordner neu, damit dort gelöschte Dateien verschwinden. */
	public static List<Entry> reload() {
		entries = new ArrayList<>();
		if (Files.isDirectory(folder())) {
			try (Stream<Path> files = Files.list(folder())) {
				for (Path p : files.filter(f -> f.getFileName().toString().endsWith(".txt")).toList()) {
					try {
						entries.add(parse(p, Files.readString(p, StandardCharsets.UTF_8)));
					} catch (IOException | RuntimeException e) {
						SchreibstubeClient.LOGGER.warn("Konnte {} nicht lesen", p, e);
					}
				}
			} catch (IOException e) {
				SchreibstubeClient.LOGGER.warn("Konnte das Briefarchiv nicht lesen", e);
			}
		}
		entries.sort(Comparator.comparing(Entry::read).reversed());
		return List.copyOf(entries);
	}

	/** Gerade gelesenen Brief aufheben. Angefangene eigene Briefe gehören nicht hierher. */
	public static void add(HeldLetter.Letter letter) {
		if (!Config.get().archive || letter.pages().stream().allMatch(p -> p.plain().isBlank())) return;
		if (entries == null) reload();
		RichText text = HeldLetter.join(letter.pages());
		Entry old = entries.stream().filter(e -> e.id.equals(letter.id()) && sameLetter(e.text.plain(), text.plain())).findFirst().orElse(null);
		if (old != null && old.text.contentEquals(text) && Files.exists(old.path)) return;
		LocalDateTime read = old != null ? old.read : LocalDateTime.now();
		try {
			Files.createDirectories(folder());
			Entry e = new Entry(old != null ? old.path : free(read, letter.sender()), letter.sender(), letter.recipient(), read, letter.id(), text);
			Files.writeString(e.path, "Von: " + e.sender + "\nAn: " + e.recipient + "\nGelesen: " + DATE.format(read) + "\nKennung: " + e.id + "\n\n"
					+ Drafts.serialize(text), StandardCharsets.UTF_8);
			entries.remove(old);
			entries.add(e);
		} catch (IOException e) {
			SchreibstubeClient.LOGGER.warn("Konnte den Brief nicht archivieren", e);
		}
	}

	public static void delete(Entry e) throws IOException {
		Files.deleteIfExists(e.path);
		if (entries != null) entries.remove(e);
	}

	/**
	 * Die Kennung kennt nur die Längen der Seiten. Wer schlecht lesen kann, sieht denselben Brief jedes Mal anders verdreht:
	 * gleiche Wortlängen und gleiche oder überwiegend übereinstimmende Buchstaben. Alles andere ist ein neuer Brief.
	 */
	static boolean sameLetter(String a, String b) {
		if (a.equals(b)) return true;
		if (a.length() != b.length()) return false;
		int same = 0;
		for (int i = 0; i < a.length(); i++) {
			char x = a.charAt(i), y = b.charAt(i);
			if (Character.isWhitespace(x) != Character.isWhitespace(y)) return false;
			if (x == y) same++;
		}
		char[] ca = a.toCharArray(), cb = b.toCharArray();
		Arrays.sort(ca);
		Arrays.sort(cb);
		return Arrays.equals(ca, cb) || same * 10 > a.length() * 7;
	}

	private static Path free(LocalDateTime read, String sender) {
		String base = DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm").format(read) + " " + sender.replaceAll("[^\\p{L}\\p{N}_ -]", "").strip();
		Path p = folder().resolve(base + ".txt");
		for (int i = 2; Files.exists(p); i++) p = folder().resolve(base + " (" + i + ").txt");
		return p;
	}

	private static Entry parse(Path p, String s) throws IOException {
		s = s.replace("\r\n", "\n");
		if (s.startsWith("\uFEFF")) s = s.substring(1);
		int body = s.indexOf("\n\n");
		if (body < 0) throw new IOException("Kopf fehlt");
		String sender = "", recipient = "", id = "";
		LocalDateTime read = null;
		for (String line : s.substring(0, body).split("\n")) {
			int at = line.indexOf(':');
			if (at < 0) continue;
			String v = line.substring(at + 1).strip();
			switch (line.substring(0, at)) {
				case "Von" -> sender = v;
				case "An" -> recipient = v;
				case "Kennung" -> id = v;
				case "Gelesen" -> {
					try {
						read = LocalDateTime.parse(v, DATE);
					} catch (DateTimeParseException ignored) {
					}
				}
				default -> {
				}
			}
		}
		if (read == null) read = LocalDateTime.ofInstant(Files.getLastModifiedTime(p).toInstant(), java.time.ZoneId.systemDefault());
		return new Entry(p, sender, recipient, read, id, Drafts.deserialize(s.substring(body + 2), false));
	}
}
