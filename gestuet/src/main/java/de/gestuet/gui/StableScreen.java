package de.gestuet.gui;

import de.gestuet.GestuetClient;
import de.gestuet.Names;
import de.gestuet.data.HorseEntry;
import de.gestuet.data.ServerValues;
import de.gestuet.data.Stable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Das Gestüt: links alle Pferde zum Suchen und Sortieren, rechts der Pferdepass des gewählten Pferdes mit Vorschau,
 * Name, Werten, Ort, Notizen und den Schaltern für Wegweiser und Karte. Öffnet man es beim Anschauen eines fremden
 * Pferdes, steht rechts das neue Pferd zum Benennen bereit.
 */
public class StableScreen extends Screen {
	private enum Sort {
		NAME("Name"), NAEHE("Nähe"), TEMPO("Tempo"), GESEHEN("Zuletzt gesehen");

		final String label;

		Sort(String label) {
			this.label = label;
		}
	}

	private static final int ITEM_H = 24, LW = 136, PREVIEW = 84;
	private static Sort sort = Sort.NAME;

	private final Screen parent;
	/** Pferd zum Aufnehmen (noch ohne Namen) oder null. */
	private AbstractHorse candidate;
	private final HorseEntry candidateEntry = new HorseEntry();
	private UUID selected;
	private final List<UUID> list = new ArrayList<>();
	private String search = "";
	private double scroll;
	private boolean confirmRemove, autoSelected;
	private long openedAt;

	private int left, top, panelW, panelH, body, lx, listTop, listBottom, rx, rw, buttonsY;
	private EditBox searchBox, nameBox;
	private MultiLineEditBox notesBox;

	public StableScreen(Screen parent, AbstractHorse target) {
		super(Component.literal("Gestüt"));
		this.parent = parent;
		if (target != null) {
			selected = target.getUUID();
			if (!Stable.isMine(target)) {
				candidate = target;
				Stable.observe(candidateEntry, target);
			}
		}
	}

	private HorseEntry current() {
		if (selected == null) return null;
		if (candidate != null && candidate.getUUID().equals(selected)) return candidateEntry;
		return Stable.get(selected);
	}

	private boolean isCandidate() {
		return candidate != null && selected != null && candidate.getUUID().equals(selected);
	}

	@Override
	protected void init() {
		if (openedAt == 0) openedAt = Theme.now();
		panelW = Math.min(width - 12, 460);
		panelH = Math.min(height - 12, 244);
		left = (width - panelW) / 2;
		top = (height - panelH) / 2;
		body = top + 28;
		lx = left + 8;
		listTop = body + 40;
		listBottom = top + panelH - 8;
		rx = lx + LW + 10;
		rw = left + panelW - 8 - rx;
		buttonsY = top + panelH - 8 - 18;

		searchBox = new EditBox(font, lx + 6, body + 4, LW - 12, 10, Component.literal("Suchen"));
		searchBox.setBordered(false);
		searchBox.setTextColor(0xFF000000 | Theme.INK);
		searchBox.setHint(Component.literal("Suchen …").withColor(Theme.MUTED));
		searchBox.setValue(search);
		searchBox.setResponder(s -> {
			search = s;
			scroll = 0;
			refresh();
		});
		addRenderableWidget(searchBox);
		addRenderableWidget(new Widgets.Cycle<>(lx, body + 20, LW, 16, "Sortieren", List.of(Sort.values()), sort, s -> s.label, s -> {
			sort = s;
			refresh();
		}));
		addRenderableWidget(new Widgets.Action(left + panelW - 8 - 70, top + 6, 70, 14, "Einstellungen",
				() -> minecraft.setScreen(new SettingsScreen(this))));
		refresh();
		// Beim ersten Öffnen gleich das oberste Pferd zeigen
		if (selected == null && !autoSelected && !list.isEmpty()) selected = list.getFirst();
		autoSelected = true;

		HorseEntry e = current();
		if (e == null) return;
		int nameX = rx + PREVIEW + 8;
		nameBox = new EditBox(font, nameX + 6, body + 4, nameFieldW() - 12, 10, Component.literal("Name"));
		nameBox.setBordered(false);
		nameBox.setMaxLength(32);
		nameBox.setTextColor(0xFF000000 | Names.NAME_COLOR);
		nameBox.setHint(Component.literal("Name eingeben …").withColor(Theme.MUTED));
		nameBox.setValue(e.name);
		UUID id = selected;
		if (!isCandidate()) nameBox.setResponder(s -> Stable.rename(id, s));
		addRenderableWidget(nameBox);

		int notesY = body + PREVIEW + 52;
		notesBox = MultiLineEditBox.builder().setX(rx).setY(notesY).setShowBackground(false).setShowDecorations(false).setTextColor(0xFF000000 | Theme.INK)
				.setPlaceholder(Component.literal("Notizen zum Pferd, z. B. gekauft von …").withColor(Theme.MUTED))
				.build(font, rw, Math.max(20, buttonsY - 6 - notesY), Component.literal("Notizen"));
		notesBox.setCharacterLimit(400);
		notesBox.setValue(e.notes);
		notesBox.setValueListener(s -> {
			e.notes = s;
			if (!isCandidate()) Stable.markDirty();
		});
		addRenderableWidget(notesBox);

		if (isCandidate()) {
			addRenderableWidget(new Widgets.Action(rx, buttonsY, rw, 18, "Ins Gestüt aufnehmen", this::accept));
			setInitialFocus(nameBox);
			return;
		}
		// Favorit als Raute rechts neben dem Namen
		addRenderableWidget(new Widgets.Mark(rx + rw - 16, body, 16, 16, "Favorit", e.favorite, v -> {
			e.favorite = v;
			Stable.markDirty();
			refresh();
		}));
		int removeW = 64, bw = (rw - removeW - 2 * 4) / 2;
		addRenderableWidget(new Widgets.Toggle(rx, buttonsY, bw, 18, "Wegweiser", e.guide, v -> {
			GestuetClient.setGuide(id, v);
			rebuildWidgets();
		}));
		Widgets.Toggle map = new Widgets.Toggle(rx + bw + 4, buttonsY, bw, 18, GestuetClient.XAERO ? "Karte" : "Karte (ohne Xaero)",
				e.waypoint, v -> {
			e.waypoint = v;
			Stable.markDirty();
		});
		map.active = GestuetClient.XAERO && e.hasPosition();
		addRenderableWidget(map);
		addRenderableWidget(new Widgets.Action(rx + rw - removeW, buttonsY, removeW, 18,
				confirmRemove ? "Sicher?" : "Entfernen", this::remove));
	}

	/** Breite des Namensfelds; bei eigenen Pferden bleibt rechts Platz für die Favoriten-Raute. */
	private int nameFieldW() {
		return rw - PREVIEW - 8 - (isCandidate() ? 0 : 20);
	}

	private void accept() {
		String name = nameBox == null ? "" : nameBox.getValue().strip();
		if (name.isEmpty() || candidate == null) {
			if (nameBox != null) setFocused(nameBox);
			return;
		}
		HorseEntry e = Stable.name(candidate, name);
		e.notes = candidateEntry.notes;
		Stable.markDirty();
		candidate = null;
		rebuildWidgets();
	}

	private void remove() {
		if (!confirmRemove) {
			confirmRemove = true;
			rebuildWidgets();
			return;
		}
		Stable.remove(selected);
		selected = null;
		confirmRemove = false;
		rebuildWidgets();
	}

	private void select(UUID id) {
		if (id.equals(selected)) return;
		selected = id;
		confirmRemove = false;
		rebuildWidgets();
	}

	/** Liste nach Suche filtern und sortieren. */
	private void refresh() {
		list.clear();
		String q = search.strip().toLowerCase(Locale.ROOT);
		for (Map.Entry<UUID, HorseEntry> en : Stable.all().entrySet()) {
			HorseEntry e = en.getValue();
			if (!q.isEmpty() && !e.name.toLowerCase(Locale.ROOT).contains(q) && !Stable.kind(e).toLowerCase(Locale.ROOT).contains(q)
					&& !e.notes.toLowerCase(Locale.ROOT).contains(q)) continue;
			list.add(en.getKey());
		}
		Comparator<UUID> c = switch (sort) {
			case NAME -> Comparator.comparing(id -> Stable.get(id).name.toLowerCase(Locale.ROOT));
			case NAEHE -> Comparator.comparingDouble(this::distance);
			case TEMPO -> Comparator.comparingDouble(id -> -ServerValues.speedNumber(Stable.get(id)));
			case GESEHEN -> Comparator.comparingLong(id -> -Stable.get(id).seenAt);
		};
		// Favoriten immer oben
		list.sort(Comparator.<UUID, Boolean>comparing(id -> !Stable.get(id).favorite).thenComparing(c));
		if (candidate != null && !list.contains(candidate.getUUID())) list.addFirst(candidate.getUUID());
		clampScroll();
	}

	/** Entfernung in Blöcken, MAX_VALUE in anderer Dimension oder unbekannt. */
	private double distance(UUID id) {
		HorseEntry e = id.equals(candidate == null ? null : candidate.getUUID()) ? candidateEntry : Stable.get(id);
		if (e == null || minecraft.player == null || !e.hasPosition() || !e.dim.equals(Stable.currentDim())) return Double.MAX_VALUE;
		AbstractHorse live = Stable.loaded(id);
		double x = live != null ? live.getX() : e.x, z = live != null ? live.getZ() : e.z;
		double dx = x - minecraft.player.getX(), dz = z - minecraft.player.getZ();
		return Math.sqrt(dx * dx + dz * dz);
	}

	private String where(UUID id, HorseEntry e) {
		if (!e.hasPosition()) return "";
		if (!e.dim.equals(Stable.currentDim())) return Stable.dimName(e.dim);
		double d = distance(id);
		return d < 8 ? "hier" : Math.round(d) + " Bl.";
	}

	private void clampScroll() {
		double max = Math.max(0, list.size() * ITEM_H - (listBottom - listTop));
		scroll = Math.max(0, Math.min(max, scroll));
	}

	// ------------------------------------------------------------------ Zeichnen

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
		super.renderBackground(g, mouseX, mouseY, partial);
		float a = Theme.easeOut((Theme.now() - openedAt) / 160f);
		Theme.panel(g, left, top, panelW, panelH, 1);
		Theme.brackets(g, left + 2, top + 2, panelW - 4, panelH - 4, 6, Theme.argb(Theme.GOLD, 0.9f));
		Theme.text(g, font, "Gestüt", left + 10, top + 7, Theme.INK, 1, true, 1);
		int n = Stable.all().size();
		Theme.text(g, font, n == 1 ? "1 Pferd" : n + " Pferde", left + 12 + font.width("Gestüt") + 6, top + 7, Theme.MUTED, 1, false, 1);
		Theme.fadeRule(g, left + 8, left + panelW - 8, top + 22, 0, 0, 0.8f);

		// Suchfeld
		field(g, lx, body, LW, 16, searchBox != null && searchBox.isFocused());
		drawList(g, mouseX, mouseY);
		// Trennlinie zwischen Liste und Pass
		g.fill(rx - 6, body, rx - 5, top + panelH - 8, Theme.argb(Theme.EDGE, 1));

		g.pose().pushMatrix();
		g.pose().translate(0, Math.round((1 - a) * 4));
		HorseEntry e = current();
		if (e == null) drawEmpty(g);
		else drawPass(g, e, mouseX, mouseY);
		g.pose().popMatrix();
	}

	private void field(GuiGraphics g, int x, int y, int w, int h, boolean focused) {
		g.fill(x, y, x + w, y + h, Theme.argb(focused ? Theme.GOLD : Theme.EDGE, 0xF0, 1));
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, Theme.argb(Theme.TAIL, 0xF0, 1));
	}

	private void drawList(GuiGraphics g, int mouseX, int mouseY) {
		if (list.isEmpty()) {
			String t = search.isBlank() ? "Noch keine Pferde" : "Nichts gefunden";
			Theme.centered(g, font, t, lx + LW / 2, listTop + 10, Theme.MUTED, 1, false, 1);
			if (search.isBlank()) {
				String key = GestuetClient.openKey.getTranslatedKeyMessage().getString();
				Theme.centered(g, font, "Pferd anschauen,", lx + LW / 2, listTop + 26, Theme.MUTED, 0.8f, false, 1);
				Theme.centered(g, font, "dann [" + key + "] drücken", lx + LW / 2, listTop + 37, Theme.MUTED, 0.8f, false, 1);
			}
			return;
		}
		g.enableScissor(lx, listTop, lx + LW, listBottom);
		int y = listTop - (int) Math.round(scroll);
		for (UUID id : list) {
			if (y + ITEM_H >= listTop && y <= listBottom) drawItem(g, id, y, mouseX, mouseY);
			y += ITEM_H;
		}
		g.disableScissor();
		// Bildlaufleiste
		int total = list.size() * ITEM_H, view = listBottom - listTop;
		if (total > view) {
			int bh = Math.max(12, view * view / total);
			int by = listTop + (int) Math.round(scroll / (total - view) * (view - bh));
			g.fill(lx + LW + 2, by, lx + LW + 4, by + bh, Theme.argb(Theme.GOLD_DEEP, 1));
		}
	}

	private void drawItem(GuiGraphics g, UUID id, int y, int mouseX, int mouseY) {
		boolean cand = candidate != null && id.equals(candidate.getUUID());
		HorseEntry e = cand ? candidateEntry : Stable.get(id);
		boolean sel = id.equals(selected);
		boolean hover = mouseX >= lx && mouseX < lx + LW && mouseY >= Math.max(y, listTop) && mouseY < Math.min(y + ITEM_H, listBottom);
		if (sel) {
			g.fill(lx, y + 1, lx + LW, y + ITEM_H - 1, Theme.argb(Theme.RAISED, 0xF0, 1));
			g.fill(lx, y + 1, lx + 2, y + ITEM_H - 1, Theme.argb(Theme.GOLD, 1));
		} else if (hover) g.fill(lx, y + 1, lx + LW, y + ITEM_H - 1, Theme.argb(Theme.RAISED, 0x90, 1));
		String name = cand ? "Neues Pferd" : e.name;
		int nx = lx + 7;
		if (!cand && e.favorite) {
			Theme.text(g, font, "♦", nx, y + 4, Theme.GOLD, 1, false, 1);
			nx += font.width("♦") + 3;
		}
		String where = where(id, e);
		int ww = font.width(where);
		Theme.text(g, font, Text.clip(font, name, lx + LW - 6 - ww - 4 - nx), nx, y + 4, cand ? Theme.SUB : sel ? Names.NAME_COLOR : Theme.INK, 1, false, 1);
		Theme.text(g, font, where, lx + LW - 6 - ww, y + 4, Theme.MUTED, 1, false, 1);
		String kind = Stable.kind(e);
		String speed = ServerValues.speed(e) == null ? "" : ServerValues.pretty(ServerValues.speed(e));
		int sw = font.width(speed);
		Theme.text(g, font, Text.clip(font, kind, LW - 13 - sw - 4), lx + 7, y + 14, Theme.MUTED, 1, false, 1);
		if (!speed.isEmpty()) Theme.text(g, font, speed, lx + LW - 6 - sw, y + 14, Theme.SUB, 1, false, 1);
		if (e.guide) Theme.diamond(g, lx + LW - 10 - ww, y + 7, Theme.argb(Theme.GOLD, 1));
	}

	private void drawEmpty(GuiGraphics g) {
		int cx = rx + rw / 2, cy = body + (buttonsY - body) / 2 - 16;
		String key = GestuetClient.openKey.getTranslatedKeyMessage().getString();
		Theme.centered(g, font, "Pferdepass", cx, cy, Theme.SUB, 1, true, 1);
		Theme.centered(g, font, Stable.all().isEmpty() ? "Schau ein Pferd an und drück [" + key + "]," : "Wähle links ein Pferd aus.", cx, cy + 16, Theme.MUTED, 1, false, 1);
		if (Stable.all().isEmpty()) Theme.centered(g, font, "um ihm einen Namen zu geben.", cx, cy + 27, Theme.MUTED, 1, false, 1);
	}

	private void drawPass(GuiGraphics g, HorseEntry e, int mouseX, int mouseY) {
		// Vorschau
		g.fill(rx, body, rx + PREVIEW, body + PREVIEW, Theme.argb(Theme.TAIL, 0xE0, 1));
		Theme.brackets(g, rx, body, PREVIEW, PREVIEW, 5, Theme.argb(Theme.GOLD_DEEP, 1));
		LivingEntity preview = Stable.preview(selected, e);
		if (preview != null) {
			float bw = Math.max(0.6f, preview.getBbWidth()), bh = Math.max(0.6f, preview.getBbHeight());
			int scale = (int) Math.max(8, Math.min((PREVIEW - 18) / bh, (PREVIEW - 10) / (bw * 1.7f)));
			Names.previewing = true;
			try {
				InventoryScreen.renderEntityInInventoryFollowsMouse(g, rx + 2, body + 2, rx + PREVIEW - 2, body + PREVIEW - 2, scale, 0.0625f,
						mouseX, mouseY, preview);
			} finally {
				Names.previewing = false;
			}
		} else {
			Theme.centered(g, font, "?", rx + PREVIEW / 2, body + PREVIEW / 2 - 4, Theme.MUTED, 1, false, 1);
		}

		// Name, Art, Fell, Sterne
		int nx = rx + PREVIEW + 8, nw = rw - PREVIEW - 8;
		field(g, nx, body, nameFieldW(), 16, nameBox != null && nameBox.isFocused());
		// Hinweis im leeren Namensfeld (Minecraft zeigt ihn nicht, solange das Feld den Fokus hat)
		if (nameBox != null && nameBox.getValue().isEmpty() && nameBox.isFocused())
			Theme.text(g, font, "Wie soll es heißen?", nx + 10, body + 4, Theme.MUTED, 1, false, 1);
		String kind = Stable.kind(e);
		String type = Stable.typeName(e);
		Theme.text(g, font, Text.clip(font, kind.equals(type) ? kind : kind + " · " + type, nw), nx, body + 21, Theme.SUB, 1, false, 1);
		String coat = Stable.coat(e);
		if (coat != null) Theme.text(g, font, Text.clip(font, coat + (e.baby ? " · Fohlen" : ""), nw), nx, body + 32, Theme.MUTED, 1, false, 1);
		else if (e.baby) Theme.text(g, font, "Fohlen", nx, body + 32, Theme.MUTED, 1, false, 1);

		// Werte, wie der Server sie schickt (über Viehzucht)
		int y = body + 46;
		statRow(g, nx, nw, y, "Tempo", ServerValues.pretty(ServerValues.speed(e)));
		statRow(g, nx, nw, y + 11, "Sprung", ServerValues.pretty(ServerValues.jump(e)));
		statRow(g, nx, nw, y + 22, "Leben", ServerValues.pretty(ServerValues.health(e)));
		String note = !GestuetClient.VIEHZUCHT ? "Werte nur mit Viehzucht"
				: e.valuesAt > 0 ? "Stand " + Pass.ago(System.currentTimeMillis() - e.valuesAt) : "Werte: Pferd kurz anschauen";
		Theme.text(g, font, Text.clip(font, note, nw), nx, y + 34, Theme.MUTED, 0.85f, false, 1);

		// Steckbrief
		y = body + PREVIEW + 6;
		boolean cand = isCandidate();
		fact(g, y, cand ? "Gestüt" : "Im Gestüt seit", cand ? "noch nicht aufgenommen" : Pass.date(e.addedAt));
		AbstractHorse live = Stable.loaded(selected);
		String seen = live != null ? "jetzt, in der Nähe" : e.seenAt > 0 ? Pass.ago(System.currentTimeMillis() - e.seenAt) : "–";
		fact(g, y + 11, "Zuletzt gesehen", seen);
		String place = e.hasPosition() ? Math.round(live != null ? live.getX() : e.x) + ", " + Math.round(live != null ? live.getY() : e.y) + ", "
				+ Math.round(live != null ? live.getZ() : e.z) + " · " + Stable.dimName(e.dim) : "–";
		String w = where(selected, e);
		if (!w.isEmpty() && !w.equals(Stable.dimName(e.dim))) place += " · " + w;
		fact(g, y + 22, "Ort", place);

		// Notizen
		int notesY = body + PREVIEW + 52;
		Theme.text(g, font, "Notizen", rx, notesY - 11, Theme.MUTED, 1, false, 1);
		g.fill(rx - 1, notesY - 1, rx + rw + 1, buttonsY - 5, Theme.argb(notesBox != null && notesBox.isFocused() ? Theme.GOLD : Theme.EDGE, 0xF0, 1));
		g.fill(rx, notesY, rx + rw, buttonsY - 6, Theme.argb(Theme.TAIL, 0xF0, 1));
	}

	private void statRow(GuiGraphics g, int x, int w, int y, String label, String value) {
		Theme.text(g, font, label, x, y, Theme.MUTED, 1, false, 1);
		Theme.text(g, font, value, x + w - font.width(value), y, Theme.INK, 1, false, 1);
		// gepunktete Führungslinie zwischen Name und Wert
		int x0 = x + font.width(label) + 4, x1 = x + w - font.width(value) - 4;
		for (int px = x0; px < x1; px += 3) g.fill(px, y + 6, px + 1, y + 7, Theme.argb(Theme.EDGE, 1));
	}

	private void fact(GuiGraphics g, int y, String label, String value) {
		Theme.text(g, font, label, rx, y, Theme.MUTED, 1, false, 1);
		Theme.text(g, font, Text.clip(font, value, rw - 86), rx + 86, y, Theme.INK, 1, false, 1);
	}

	// ------------------------------------------------------------------ Eingaben

	@Override
	public boolean mouseClicked(MouseButtonEvent ev, boolean doubleClick) {
		if (ev.button() == 0 && ev.x() >= lx && ev.x() < lx + LW && ev.y() >= listTop && ev.y() < listBottom) {
			int i = (int) ((ev.y() - listTop + scroll) / ITEM_H);
			if (i >= 0 && i < list.size()) {
				select(list.get(i));
				return true;
			}
		}
		return super.mouseClicked(ev, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		if (mx >= lx && mx < lx + LW + 6 && my >= listTop && my < listBottom) {
			scroll -= dy * ITEM_H;
			clampScroll();
			return true;
		}
		return super.mouseScrolled(mx, my, dx, dy);
	}

	@Override
	public boolean keyPressed(KeyEvent ev) {
		if ((ev.key() == GLFW.GLFW_KEY_ENTER || ev.key() == GLFW.GLFW_KEY_KP_ENTER) && isCandidate() && getFocused() == nameBox) {
			accept();
			return true;
		}
		// Öffnen-Taste schließt wieder, solange man nicht gerade tippt
		if (GestuetClient.openKey.matches(ev) && !(getFocused() instanceof EditBox) && !(getFocused() instanceof MultiLineEditBox)) {
			onClose();
			return true;
		}
		return super.keyPressed(ev);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		Stable.save();
	}

	@Override
	public void onClose() {
		Stable.save();
		minecraft.setScreen(parent);
	}
}
