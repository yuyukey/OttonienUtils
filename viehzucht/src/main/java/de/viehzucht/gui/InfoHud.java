package de.viehzucht.gui;

import de.viehzucht.Config;
import de.viehzucht.ViehzuchtClient;
import de.viehzucht.api.ViehzuchtApi;
import de.viehzucht.data.AnimalInfo;
import de.viehzucht.data.AnimalStore;
import de.viehzucht.data.AutoQuery;
import de.viehzucht.data.Species;
import de.viehzucht.data.Tracker;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Tafel rechts neben dem Fadenkreuz, solange man ein Tier anguckt, im Stil der Lehenskarte: dunkle, durchsichtige
 * Tafel, Kopf eine Tonstufe heller, Pergament-Schrift. Der Zuchtstatus liegt als getönte Fläche unter dem Kopf,
 * statt als Streifen am Rand. Die Tafel blendet kurz ein und aus, Größe, Mastbalken und Statusfarbe gleiten weich.
 */
public final class InfoHud {
	/** Statusfarben, abgestimmt auf den dunklen Grund (keine reinen Minecraft-Farben). */
	public static final int READY = 0x9CCB7E, LOVE = 0xF08FB8, WAIT = 0xEFA45A, GROW = 0x86C7C0, BLOCK = 0xF0715C,
			MALE = 0x8DB4E8, FEMALE = 0xF0A0C4;

	private static final int PAD = 6, HEAD_H = 17, STATUS_H = 16, ROW_H = 11, BAR_W = 56, MIN_W = 132, MARKER = 7;
	/** Einblenden, Ausblenden (schneller als ein), Nachführen der Größe, Wechsel der Statusfarbe. */
	private static final long ENTER_MS = 130, EXIT_MS = 90, SIZE_MS = 60, STATE_MS = 180;

	/** Eine Zeile unter dem Status: Name links, Wert rechts, wahlweise mit Balken dazwischen. */
	private record Row(String label, String value, int color, int barValue, int barMax, int need) {
		static Row of(String label, String value, int color) {
			return new Row(label, value, color, -1, -1, -1);
		}
	}

	/** Alles, was auf der Tafel steht. */
	private record Card(UUID id, String name, int nameColor, String genderMark, String genderWord, int genderColor, AnimalInfo.State state,
						String status, boolean estimated, List<Row> rows, String footer, String hint) {
	}

	/** Zustand der Animation; das HUD und jede Vorschau haben einen eigenen. */
	public static final class Anim {
		private Card last;
		private long shownAt, hiddenAt = Long.MIN_VALUE / 2, lastFrame;
		private boolean visible;
		private float w = -1, h = -1, bar = -1;
		private int fromColor, toColor;
		private long colorAt;
		private UUID barFor;

		/** Alles neu einblenden (z. B. nach dem Öffnen einer Vorschau). */
		public void replay() {
			visible = false;
			last = null;
			w = h = bar = -1;
		}

		private void show(Card c, long now) {
			if (!visible) {
				// erst wieder einblenden, wenn die Tafel vorher wirklich weg war; kurzes Wegsehen flackert nicht
				if (last == null || now - hiddenAt > EXIT_MS) shownAt = now;
				visible = true;
			}
			int color = hue(c.state());
			if (last == null) fromColor = toColor = color;
			else if (color != toColor) {
				fromColor = stateColor(now);
				toColor = color;
				colorAt = now;
			}
			if (last == null || !c.id().equals(barFor)) bar = -1;
			barFor = c.id();
			last = c;
		}

		private void hide(long now) {
			if (visible) hiddenAt = now;
			visible = false;
		}

		private int stateColor(long now) {
			if (!Config.get().animations) return toColor;
			return blend(fromColor, toColor, Theme.easeOut((now - colorAt) / (float) STATE_MS));
		}

		/** Deckkraft der ganzen Tafel (0..1) und Versatz beim Einblenden. */
		private float alpha(long now) {
			if (!Config.get().animations) return visible ? 1 : 0;
			if (visible) return Theme.easeOut((now - shownAt) / (float) ENTER_MS);
			return 1 - Theme.easeOut((now - hiddenAt) / (float) EXIT_MS);
		}

		/** Zeitbasiert nachführen, unabhängig von der Bildrate. */
		private void follow(int tw, int th, float tbar, long now) {
			boolean anim = Config.get().animations;
			float k = 1 - (float) Math.exp(-(now - lastFrame) / (double) SIZE_MS);
			if (w < 0 || !anim) {
				w = tw;
				h = th;
			} else {
				w += (tw - w) * k;
				h += (th - h) * k;
				if (Math.abs(tw - w) < 0.5f) w = tw;
				if (Math.abs(th - h) < 0.5f) h = th;
			}
			if (bar < 0 || !anim) bar = tbar;
			else bar += (tbar - bar) * (1 - (float) Math.exp(-(now - lastFrame) / 110.0));
			lastFrame = now;
		}
	}

	private static final Anim HUD = new Anim();

	private InfoHud() {
	}

	public static void render(GuiGraphics g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		long now = Theme.now();
		boolean allowed = ViehzuchtClient.isActive() && Config.get().overlayEnabled && !mc.options.hideGui && mc.player != null && mc.screen == null
				// solange die Spielerliste (TAB) offen ist, ausblenden
				&& !mc.options.keyPlayerList.isDown();
		Entity e = allowed ? target(mc) : null;
		if (e != null) HUD.show(card(e, System.currentTimeMillis()), now);
		else HUD.hide(now);
		// Beim Ausblenden die letzte Tafel weiterzeigen, bis sie verblasst ist; bei geschlossenem Menü sofort weg
		if (HUD.last == null || (!allowed && mc.screen != null)) return;
		if (HUD.alpha(now) <= 0.01f) return;
		drawPlaced(g, mc.font, HUD.last, HUD, now);
	}

	/** Das Tier, für das die Tafel gerade erscheint, oder {@code null}. */
	public static Entity target(Minecraft mc) {
		Entity e = mc.crosshairPickEntity;
		if (!Tracker.isAnimal(e)) return null;
		// Das eigene Reittier nicht anzeigen, solange man draufsitzt
		if (mc.player != null && e.hasIndirectPassenger(mc.player)) return null;
		return e;
	}

	public static AnimalInfo.Status status(Entity e, long now) {
		AnimalInfo info = AnimalStore.get(e.getUUID());
		if (info == null) info = new AnimalInfo();
		return info.breedStatus(now, Species.byName(name(e)), isBaby(e));
	}

	private static boolean isBaby(Entity e) {
		return e instanceof AgeableMob a && a.isBaby();
	}

	private static String name(Entity e) {
		return e.getCustomName() != null ? e.getCustomName().getString() : e.getDisplayName().getString();
	}

	// ------------------------------------------------------------------ Inhalt

	private static Card card(Entity e, long now) {
		AnimalInfo info = AnimalStore.get(e.getUUID());
		Species species = Species.byName(info != null && info.name != null ? info.name : name(e));
		AnimalInfo data = info != null ? info : new AnimalInfo();
		AnimalInfo.Status status = data.breedStatus(now, species, isBaby(e));
		if (status.state() == AnimalInfo.State.UNKNOWN) {
			String wait = AutoQuery.waitingText(e.getUUID());
			if (wait != null) status = new AnimalInfo.Status(AnimalInfo.State.UNKNOWN, wait, false);
		}

		String mark = "", word = "";
		int genderColor = Theme.SUB;
		if ("m".equals(data.gender)) {
			mark = "♂";
			word = nz(data.genderWord, "männlich");
			genderColor = MALE;
		} else if ("w".equals(data.gender)) {
			mark = "♀";
			word = nz(data.genderWord, "weiblich");
			genderColor = FEMALE;
		}

		List<Row> rows = new ArrayList<>();
		String footer;
		if (data.hasCapture()) {
			if (data.mast >= 0 && data.mastMax > 0) {
				int need = species != null ? Math.min(species.breedMast(), data.mastMax) : data.mastMax;
				rows.add(new Row("Mast", data.mast + "/" + data.mastMax, Theme.INK, data.mast, data.mastMax, need));
			}
			for (AnimalInfo.Line l : data.lines) {
				String k = l.key.toLowerCase(Locale.ROOT);
				if (k.equals("geschlecht") || k.equals("mast") || k.equals("paarungsbereit") || k.equals("zuchtbereit")) continue;
				rows.add(lineRow(data, l, now));
			}
			footer = "Stand " + ago(now - data.capturedAt) + (data.touchedAt > data.capturedAt ? " · veraltet" : "");
		} else if (species != null) {
			rows.add(Row.of("Paarung ab", "Mast " + species.breedMast(), Theme.INK));
			rows.add(Row.of("Wartezeit", tableTime(species.cooldownMs()), Theme.INK));
			footer = "Laut Ottoniens Tabelle";
		} else {
			footer = "";
		}
		// Andere Mods (z. B. Gestüt) dürfen den Namen im Kopf ersetzen und einen Hinweis anhängen
		String title = null, hint = null;
		int titleColor = Theme.INK;
		for (ViehzuchtApi.CardExtension ext : ViehzuchtApi.extensions()) {
			try {
				String t = ext.title(e);
				if (t != null && title == null) {
					title = t;
					titleColor = ext.titleColor(e);
				}
				String h = ext.hint(e);
				if (h != null && hint == null) hint = h;
			} catch (RuntimeException ex) {
				ViehzuchtClient.LOGGER.warn("Erweiterung der Tafel fehlgeschlagen", ex);
			}
		}
		String name = name(e);
		if (title != null && !title.equalsIgnoreCase(name)) footer = footer.isEmpty() ? name : name + " · " + footer;
		return new Card(e.getUUID(), title != null ? title : name, titleColor, mark, word, genderColor, status.state(),
				capitalize(shortText(status.text())), false, rows, footer, hint);
	}

	/** Melkbar, Scherbar, Mastverlust, Leben … mit live laufender Zeit. */
	private static Row lineRow(AnimalInfo data, AnimalInfo.Line l, long now) {
		// Selbst geschoren: Wartezeit zeigen, auch wenn die letzte Info noch „Bereit“ sagt
		long shearReady = l.key.equalsIgnoreCase("Scherbar") ? data.shearReadyAt() : 0;
		if (shearReady > now)
			return Row.of(l.key, "in " + (data.shearEstimated() ? "~" : "") + AnimalInfo.formatDuration(shearReady - now), Theme.SUB);
		List<AnimalInfo.Part> parts = data.parts(l.value, now);
		boolean lossLine = l.key.toLowerCase(Locale.ROOT).startsWith("mastverlust");
		// Kurz halten: nur das, was gerade noch fehlt („wächst 1d 16h“ vor „Mast 0/80“); ist alles erfüllt, „bereit“
		String text = null;
		boolean allDone = true, anyStatus = false, anyOther = false;
		for (AnimalInfo.Part p : parts) {
			if (p.kind() != AnimalInfo.Kind.OTHER) anyStatus = true;
			else anyOther = true;
			if (!p.done()) allDone = false;
			if (text == null && (!p.done() || p.kind() == AnimalInfo.Kind.OTHER)) text = p.text();
		}
		if (text == null) text = lossLine ? "Mast sinkt" : "Bereit";
		int color;
		if (lossLine) color = parts.stream().anyMatch(p -> p.kind() == AnimalInfo.Kind.TIME) ? (allDone ? BLOCK : Theme.SUB) : Theme.MUTED;
		else if (anyStatus && allDone) color = READY;
		else if (anyStatus) color = Theme.SUB;
		else if (anyOther && l.value.toLowerCase(Locale.ROOT).startsWith("nur")) color = Theme.MUTED;
		else color = Theme.INK;
		return Row.of(shortLabel(l.key), shortText(text), color);
	}

	/** Beispiel-Tafel für Vorschau und Verschieben. */
	private static Card sample() {
		List<Row> rows = List.of(
				new Row("Mast", "80/80", Theme.INK, 80, 80, 80),
				Row.of("Mastverlust", "in 2h 10m", Theme.SUB),
				Row.of("Melkbar", "Bereit", READY));
		return new Card(new UUID(0, 1), "Rotvieh Rind", Theme.INK, "♀", "Kuh", FEMALE, AnimalInfo.State.READY, "Paarungsbereit", false, rows, "Stand vor 2 Min", null);
	}

	// ------------------------------------------------------------------ Größe und Lage

	/** Zielgröße {w, h} ohne Vergrößerung. */
	private static int[] size(Font font, Card c) {
		int w = font.width(c.name()) + (c.genderMark().isEmpty() ? 0 : 12 + font.width(c.genderMark() + " " + c.genderWord()));
		w = Math.max(w, font.width(statusLine(c)) + 10 + MARKER);
		for (Row r : c.rows()) {
			int rw = font.width(r.label()) + 12 + font.width(r.value());
			if (r.barMax() > 0) rw += BAR_W + 6;
			w = Math.max(w, rw);
		}
		if (!c.footer().isEmpty()) w = Math.max(w, font.width(c.footer()));
		if (c.hint() != null) w = Math.max(w, font.width(c.hint()));
		int h = HEAD_H + STATUS_H + (c.rows().isEmpty() ? 0 : 4 + c.rows().size() * ROW_H) + (c.footer().isEmpty() ? 2 : 4 + 10) + 2
				+ (c.hint() != null ? 10 : 0);
		return new int[]{Math.max(MIN_W, w + 2 * PAD), h};
	}

	private static String statusLine(Card c) {
		return icon(c.state()) + " " + c.status() + (c.estimated() ? " · geschätzt" : "");
	}

	/** Größe der Tafel aus den Einstellungen, 50 % bis 200 %. */
	public static float scale() {
		return Math.max(0.5f, Math.min(2f, Config.get().hudScale));
	}

	/** Neben dem Fadenkreuz, um die eigene Verschiebung versetzt und im Bildschirm gehalten. */
	public static int[] position(int screenW, int screenH, int w, int h) {
		int x = screenW / 2 + 14 + Config.get().offsetX;
		int y = screenH / 2 - 14 + Config.get().offsetY;
		x = Math.max(2, Math.min(x, screenW - 2 - w));
		y = Math.max(2, Math.min(y, screenH - 2 - h));
		return new int[]{x, y};
	}

	/** Beispiel-Tafel an der eingestellten Stelle, für das Verschieben. @return {x, y, w, h} auf dem Bildschirm */
	public static int[] drawPreview(GuiGraphics g, Anim anim) {
		long now = Theme.now();
		anim.show(sample(), now);
		return drawPlaced(g, Minecraft.getInstance().font, anim.last, anim, now);
	}

	/** Beispiel-Tafel in Originalgröße an fester Stelle (Vorschau in den Einstellungen). */
	public static void drawSampleAt(GuiGraphics g, int x, int y, Anim anim) {
		long now = Theme.now();
		anim.show(sample(), now);
		Font font = Minecraft.getInstance().font;
		draw(g, font, anim.last, x, y, anim, now);
	}

	public static int[] sampleSize() {
		return size(Minecraft.getInstance().font, sample());
	}

	private static int[] drawPlaced(GuiGraphics g, Font font, Card c, Anim anim, long now) {
		int[] target = size(font, c);
		float tbar = barFraction(c);
		anim.follow(target[0], target[1], tbar, now);
		float scale = scale();
		int sw = Math.round(anim.w * scale), sh = Math.round(anim.h * scale);
		int[] pos = position(g.guiWidth(), g.guiHeight(), sw, sh);
		g.pose().pushMatrix();
		g.pose().translate(pos[0], pos[1]);
		g.pose().scale(scale, scale);
		paint(g, font, c, Math.round(anim.w), Math.round(anim.h), anim, now);
		g.pose().popMatrix();
		return new int[]{pos[0], pos[1], sw, sh};
	}

	private static void draw(GuiGraphics g, Font font, Card c, int x, int y, Anim anim, long now) {
		int[] target = size(font, c);
		anim.follow(target[0], target[1], barFraction(c), now);
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		paint(g, font, c, Math.round(anim.w), Math.round(anim.h), anim, now);
		g.pose().popMatrix();
	}

	private static float barFraction(Card c) {
		for (Row r : c.rows()) if (r.barMax() > 0) return Math.min(1f, r.barValue() / (float) r.barMax());
		return 0;
	}

	// ------------------------------------------------------------------ Zeichnen

	/** Zeichnet die Tafel mit der linken oberen Ecke bei (0, 0). */
	private static void paint(GuiGraphics g, Font font, Card c, int w, int h, Anim anim, long now) {
		float a = anim.alpha(now);
		// kommt 3 px vom Fadenkreuz her (links), geht ohne Bewegung
		int dx = anim.visible && Config.get().animations ? Math.round((1 - a) * -3) : 0;
		g.pose().pushMatrix();
		g.pose().translate(dx, 0);

		float op = Config.get().backgroundOpacity / 100f;
		g.fill(0, 0, w, h, Theme.argb(Theme.EDGE, a * Math.min(1, op * 1.1f)));
		g.fill(1, 1, w - 1, h - 1, Theme.argb(Theme.GROUND, a * op));
		g.fill(1, 1, w - 1, HEAD_H, Theme.argb(Theme.RAISED, a * Math.min(1, op * 1.1f)));
		g.enableScissor(1, 1, w - 1, h - 1);

		// Kopf: Name links, Geschlecht rechts
		Theme.text(g, font, c.name(), PAD, 5, c.nameColor(), a, true, 1);
		if (!c.genderMark().isEmpty()) {
			int ww = font.width(c.genderWord());
			Theme.text(g, font, c.genderWord(), w - PAD - ww, 5, Theme.SUB, a, false, 1);
			Theme.text(g, font, c.genderMark(), w - PAD - ww - 4 - font.width(c.genderMark()), 5, c.genderColor(), a, true, 1);
		}

		// Status: getönte Fläche in der Statusfarbe statt Streifen am Rand
		int hue = anim == null ? hue(c.state()) : anim.stateColor(now);
		int sy = HEAD_H;
		g.fill(1, sy, w - 1, sy + STATUS_H, Theme.argb(blend(Theme.GROUND, hue, 0.24f), a * Math.max(0.6f, Math.min(1, op * 1.15f))));
		String line = icon(c.state()) + " " + c.status();
		Theme.text(g, font, line, PAD, sy + 4, hue, a, true, 1);
		if (c.estimated()) Theme.text(g, font, " · geschätzt", PAD + font.width(line), sy + 4, Theme.MUTED, a, false, 1);
		// Raute rechts; nur „verliebt“ pulsiert, weil der Zustand gleich wieder vergeht
		boolean pulse = c.state() == AnimalInfo.State.LOVE && Config.get().animations;
		float p = pulse ? 0.5f + 0.5f * (float) Math.sin(now / 160.0) : 1;
		marker(g, w - PAD - 3, sy + STATUS_H / 2 - 1, Theme.argb(hue, a * (0.45f + 0.55f * p)));

		// Zeilen: Name gedämpft links, Wert rechtsbündig
		int ty = sy + STATUS_H + 4;
		for (Row r : c.rows()) {
			Theme.text(g, font, r.label(), PAD, ty, Theme.MUTED, a, false, 1);
			int vw = font.width(r.value());
			int vx = w - PAD - vw;
			Theme.text(g, font, r.value(), vx, ty, r.color(), a, false, 1);
			if (r.barMax() > 0) bar(g, vx - 6 - BAR_W, ty + 2, r, anim, a);
			ty += ROW_H;
		}
		int fy = ty + (c.rows().isEmpty() ? 2 : 3);
		if (!c.footer().isEmpty()) {
			Theme.text(g, font, c.footer(), PAD, fy, Theme.MUTED, a * 0.9f, false, 1);
			fy += 10;
		}
		if (c.hint() != null) Theme.text(g, font, c.hint(), PAD, fy, Theme.SUB, a * 0.9f, false, 1);
		g.disableScissor();
		g.pose().popMatrix();
	}

	/** Mastbalken: Spur als Tonstufe, Füllung gold bis zur Paarungsgrenze, ab dort grün; Kerbe an der Grenze. */
	private static void bar(GuiGraphics g, int x, int y, Row r, Anim anim, float a) {
		float f = anim != null && anim.bar >= 0 ? anim.bar : Math.min(1f, r.barValue() / (float) r.barMax());
		boolean enough = r.barValue() >= r.need();
		g.fill(x, y, x + BAR_W, y + 4, Theme.argb(Theme.EDGE, a));
		int fw = Math.round(BAR_W * f);
		if (fw > 0) g.fill(x, y, x + fw, y + 4, Theme.argb(enough ? READY : Theme.GOLD, a));
		if (r.need() > 0 && r.need() < r.barMax()) {
			int nx = x + Math.round(BAR_W * r.need() / (float) r.barMax());
			g.fill(nx, y - 1, nx + 1, y + 5, Theme.argb(Theme.INK, a * 0.8f));
		}
	}

	/** Gefüllte Raute, 7 px breit, Mitte bei (cx, cy). */
	private static void marker(GuiGraphics g, int cx, int cy, int color) {
		for (int d = -3; d <= 3; d++) {
			int half = 3 - Math.abs(d);
			g.fill(cx - half, cy + d, cx + half + 1, cy + d + 1, color);
		}
	}

	public static int hue(AnimalInfo.State s) {
		return switch (s) {
			case READY -> READY;
			case LOVE -> LOVE;
			case WAIT -> WAIT;
			case GROWING -> GROW;
			case NEED_MAST, BLOCKED -> BLOCK;
			case UNKNOWN -> Theme.MUTED;
		};
	}

	private static String icon(AnimalInfo.State s) {
		return switch (s) {
			case READY, LOVE -> "❤";
			case WAIT -> "⌛";
			case GROWING -> "✿";
			case NEED_MAST, BLOCKED -> "✖";
			case UNKNOWN -> "?";
		};
	}

	static int blend(int a, int b, float k) {
		int r = Math.round(((a >> 16) & 0xFF) * (1 - k) + ((b >> 16) & 0xFF) * k);
		int gg = Math.round(((a >> 8) & 0xFF) * (1 - k) + ((b >> 8) & 0xFF) * k);
		int bb = Math.round((a & 0xFF) * (1 - k) + (b & 0xFF) * k);
		return (r << 16) | (gg << 8) | bb;
	}

	/** Kurze Namen für lange Zeilen des Servers, damit die Tafel schmal bleibt. */
	private static String shortLabel(String key) {
		return switch (key.toLowerCase(Locale.ROOT)) {
			case "geschwindigkeit" -> "Tempo";
			case "sprunghöhe" -> "Sprung";
			default -> key;
		};
	}

	/** Lange Texte des Servers und der Mod sinnvoll kürzen; „~“ steht schon für geschätzt. */
	private static String shortText(String s) {
		String t = s.strip();
		String low = t.toLowerCase(Locale.ROOT);
		if (low.startsWith("sobald das tier gefüttert")) return "ab Fütterung";
		if (low.startsWith("shift + rechtsklick")) return "Noch keine Infos";
		if (low.startsWith("kurz anvisieren")) return "Noch keine Infos";
		if (low.startsWith("keine antwort")) return "Keine Antwort";
		if (low.startsWith("frage infos ab")) return "Frage ab …";
		t = t.replace("wächst noch ", "wächst ").replace("wartet noch ", "wartet ")
				.replace(" Blöcke/s", " Bl./s").replace(" Blöcke", " Bl.");
		return t;
	}

	/** Werte aus der Tabelle: „24h“, „40m“. */
	private static String tableTime(long ms) {
		long min = ms / 60_000;
		return min % 60 == 0 ? (min / 60) + "h" : min >= 60 ? (min / 60) + "h " + (min % 60) + "m" : min + "m";
	}

	static String ago(long ms) {
		long min = ms / 60_000;
		if (min < 1) return "gerade eben";
		if (min < 60) return "vor " + min + " Min";
		if (min < 48 * 60) return "vor " + (min / 60) + " Std";
		return "vor " + (min / 1440) + " Tagen";
	}

	private static String capitalize(String s) {
		return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	private static String nz(String s, String fallback) {
		return s == null || s.isBlank() ? fallback : s;
	}
}
