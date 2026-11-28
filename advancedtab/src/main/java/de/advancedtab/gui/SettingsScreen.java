package de.advancedtab.gui;

import de.advancedtab.Config;
import de.advancedtab.Factions;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/**
 * Einstellungen: links die eigenen Bündnisse (anlegen, umbenennen, löschen), rechts alle Gefolge. Ein Klick auf ein
 * Gefolge nimmt es ins gewählte Bündnis auf bzw. wieder heraus. Bei eigener Sortierung lassen sich die Bündnisse mit
 * der Maus in eine neue Reihenfolge ziehen.
 */
public class SettingsScreen extends Screen {
	private static final int SECTION_COLOR = 0xFFE6D8B8, HINT_COLOR = 0xFF9A9A9A;
	private static final int ROW = 20, GAP = 2;
	private final Screen parent;
	private int selected = 0, groupScroll = 0, factionScroll = 0;
	private String search = "";
	private boolean focusSearch;
	private int leftX, rightX, listTop, factionRows, groupRows, rightW;
	private Map<String, Integer> online = Map.of();
	/** Sichtbare Bündnis-Knöpfe nach Index in der Liste. */
	private final Map<Integer, Button> groupButtons = new HashMap<>();
	/** Gedrücktes Bündnis (-1 = keins); gezogen wird erst, wenn sich die Maus ein Stück bewegt. */
	private int pressIndex = -1;
	private boolean dragging;
	private double pressY, dragX, dragY;
	private int leftW;

	public SettingsScreen(Screen parent) {
		super(Component.literal("Advanced TAB – Einstellungen"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		Config c = Config.get();
		online = onlineCounts();
		leftW = 130;
		rightW = Math.min(220, width - leftW - 30);
		int total = leftW + 10 + rightW;
		leftX = (width - total) / 2;
		rightX = leftX + leftW + 10;

		int y = 20;
		int half = (total - GAP) / 2;
		addRenderableWidget(CycleButton.onOffBuilder(c.enabled).create(leftX, y, half, ROW,
				Component.literal("Sortieren"), (b, v) -> c.enabled = v));
		addRenderableWidget(CycleButton.onOffBuilder(c.onlyOnOttonien).create(leftX + half + GAP, y, total - half - GAP, ROW,
				Component.literal("Nur auf Ottonien"), (b, v) -> c.onlyOnOttonien = v));
		y += ROW + GAP;
		addRenderableWidget(CycleButton.onOffBuilder(c.boxes).create(leftX, y, half, ROW,
				Component.literal("Rahmen"), (b, v) -> c.boxes = v));
		addRenderableWidget(CycleButton.onOffBuilder(c.showCounts).create(leftX + half + GAP, y, total - half - GAP, ROW,
				Component.literal("Anzahl online"), (b, v) -> c.showCounts = v));
		y += ROW + GAP;
		addRenderableWidget(CycleButton.<Config.SortMode>builder(m -> Component.literal(m.label), c.sortMode)
				.withValues(Config.SortMode.values())
				.create(leftX, y, total, ROW, Component.literal("Sortierung"), (b, v) -> {
					c.sortMode = v;
					Config.save();
					rebuildWidgets();
				}));
		listTop = y + ROW + 16;
		int bottom = height - 30;

		// --- links: Bündnisse ---
		if (selected >= c.groups.size()) selected = c.groups.size() - 1;
		int reserved = 3 * (ROW + GAP); // Neu, Name, Farbe + Löschen
		groupRows = Math.max(1, (bottom - listTop - reserved) / (ROW + GAP));
		groupScroll = Math.clamp(groupScroll, 0, Math.max(0, c.groups.size() - groupRows));
		int gy = listTop;
		groupButtons.clear();
		for (int i = groupScroll; i < Math.min(c.groups.size(), groupScroll + groupRows); i++) {
			int index = i;
			Config.Group g = c.groups.get(i);
			int count = 0;
			for (String f : g.factions) count += online.getOrDefault(f.toLowerCase(Locale.ROOT), 0);
			Component label = Component.literal("■ ").withColor(c.colorOf(g))
					.append(Component.literal((c.sortMode == Config.SortMode.CUSTOM ? "≡ " : "") + (i == selected ? "▶ " : "") + g.name + " (" + g.factions.size() + ")")
							.withStyle(i == selected ? ChatFormatting.GOLD : ChatFormatting.WHITE));
			Button b = Button.builder(label, btn -> {
				selected = index;
				rebuildWidgets();
			}).bounds(leftX, gy, leftW, ROW).build();
			b.visible = !(dragging && i == pressIndex);
			groupButtons.put(i, b);
			addRenderableWidget(b);
			gy += ROW + GAP;
		}
		gy = Math.max(gy, listTop);
		addRenderableWidget(Button.builder(Component.literal("+ Neues Bündnis"), btn -> {
			c.groups.add(new Config.Group("Bündnis " + (c.groups.size() + 1), List.of()));
			selected = c.groups.size() - 1;
			groupScroll = Math.max(0, c.groups.size() - groupRows);
			Config.save();
			rebuildWidgets();
		}).bounds(leftX, gy, leftW, ROW).build());
		gy += ROW + GAP;
		if (selected >= 0) {
			Config.Group g = c.groups.get(selected);
			EditBox name = new EditBox(font, leftX + 1, gy + 1, leftW - 2, ROW - 2, Component.literal("Name"));
			name.setMaxLength(40);
			name.setValue(g.name);
			name.setResponder(v -> {
				if (!v.isBlank()) g.name = v.strip();
			});
			addRenderableWidget(name);
			gy += ROW + GAP;
			addRenderableWidget(Button.builder(Component.literal("Farbe ").append(Component.literal("■■■").withColor(c.colorOf(g))), btn -> {
				// nächste Farbe der Palette
				int now = c.colorOf(g), next = Config.PALETTE[0];
				for (int k = 0; k < Config.PALETTE.length; k++)
					if (Config.PALETTE[k] == now) next = Config.PALETTE[(k + 1) % Config.PALETTE.length];
				g.color = next;
				Config.save();
				rebuildWidgets();
			}).bounds(leftX, gy, (leftW - GAP) / 2, ROW).build());
			addRenderableWidget(Button.builder(Component.literal("Löschen").withStyle(ChatFormatting.RED), btn -> {
				c.groups.remove(selected);
				selected = Math.min(selected, c.groups.size() - 1);
				Config.save();
				rebuildWidgets();
			}).bounds(leftX + (leftW + GAP) / 2, gy, leftW - (leftW + GAP) / 2, ROW).build());
		}

		// --- rechts: Gefolge ---
		EditBox searchBox = new EditBox(font, rightX + 1, listTop + 1, rightW - 2, ROW - 2, Component.literal("Suche"));
		searchBox.setHint(Component.literal("Gefolge suchen …").withStyle(ChatFormatting.DARK_GRAY));
		searchBox.setValue(search);
		searchBox.setResponder(v -> {
			if (v.equals(search)) return;
			search = v;
			factionScroll = 0;
			focusSearch = true;
			rebuildWidgets();
		});
		addRenderableWidget(searchBox);
		if (focusSearch) {
			setFocused(searchBox);
			searchBox.setFocused(true);
			focusSearch = false;
		}

		List<String> factions = factions();
		int fy = listTop + ROW + GAP;
		factionRows = Math.max(1, (bottom - fy) / (ROW + GAP));
		factionScroll = Math.clamp(factionScroll, 0, Math.max(0, factions.size() - factionRows));
		Config.Group current = selected >= 0 ? c.groups.get(selected) : null;
		for (int i = factionScroll; i < Math.min(factions.size(), factionScroll + factionRows); i++) {
			String f = factions.get(i);
			Config.Group in = c.groupOf(f);
			int on = online.getOrDefault(f.toLowerCase(Locale.ROOT), 0);
			String suffix = on > 0 ? "  " + on + " online" : "";
			Component label;
			if (current != null && in == current) label = Component.literal("✔ " + f + suffix).withStyle(ChatFormatting.GREEN);
			else if (in != null) label = Component.literal(f + " → " + in.name + suffix).withStyle(ChatFormatting.DARK_GRAY);
			else label = Component.literal(f + suffix);
			Button b = Button.builder(label, btn -> toggle(f)).bounds(rightX, fy, rightW, ROW).build();
			b.active = current != null;
			addRenderableWidget(b);
			fy += ROW + GAP;
		}

		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(width / 2 - 100, height - 26, 200, 20).build());
	}

	/** Gefolge ins gewählte Bündnis aufnehmen (aus einem anderen heraus) bzw. wieder entfernen. */
	private void toggle(String faction) {
		Config c = Config.get();
		if (selected < 0) return;
		Config.Group current = c.groups.get(selected);
		Config.Group in = c.groupOf(faction);
		if (in != null) in.factions.removeIf(m -> m.equalsIgnoreCase(faction));
		if (in != current) current.factions.add(faction);
		Config.save();
		rebuildWidgets();
	}

	/** Alle Gefolge: aus der API, dazu die gerade online gesehenen und die in Bündnissen eingetragenen; gefiltert. */
	private List<String> factions() {
		TreeSet<String> all = new TreeSet<>(Factions.COLLATOR);
		all.addAll(Factions.all());
		var connection = minecraft != null ? minecraft.getConnection() : null;
		if (connection != null)
			for (PlayerInfo info : connection.getListedOnlinePlayers()) {
				String f = Factions.of(info);
				if (f != null && !f.contains(" / ")) all.add(f);
			}
		for (Config.Group g : Config.get().groups) all.addAll(g.factions);
		String q = search.strip().toLowerCase(Locale.ROOT);
		List<String> out = new ArrayList<>();
		for (String f : all) if (q.isEmpty() || f.toLowerCase(Locale.ROOT).contains(q)) out.add(f);
		// Gefolge mit Spielern online zuerst, dann alphabetisch
		out.sort((a, b) -> {
			int d = online.getOrDefault(b.toLowerCase(Locale.ROOT), 0) - online.getOrDefault(a.toLowerCase(Locale.ROOT), 0);
			return d != 0 ? d : Factions.COLLATOR.compare(a, b);
		});
		return out;
	}

	/** Spieler online je Gefolge (Schlüssel klein geschrieben); geteilte Wappen zählen für jedes Gefolge. */
	private Map<String, Integer> onlineCounts() {
		Map<String, Integer> out = new HashMap<>();
		var connection = minecraft != null ? minecraft.getConnection() : null;
		if (connection == null) return out;
		for (PlayerInfo info : connection.getListedOnlinePlayers()) {
			String f = Factions.of(info);
			if (f == null) continue;
			for (String part : f.split(" / ")) out.merge(part.toLowerCase(Locale.ROOT), 1, Integer::sum);
		}
		return out;
	}

	/** Index des Bündnis-Knopfs unter der Maus, oder -1. */
	private int groupAt(double mx, double my) {
		for (var e : groupButtons.entrySet()) if (e.getValue().isMouseOver(mx, my)) return e.getKey();
		return -1;
	}

	/** Einfügestelle beim Ziehen (0 … Anzahl Bündnisse), bezogen auf die Liste vor dem Verschieben. */
	private int dropIndex() {
		int n = Config.get().groups.size();
		int slot = (int) Math.round((dragY - listTop) / (double) (ROW + GAP));
		slot = Math.clamp(slot, 0, Math.min(groupRows, n - groupScroll));
		return Math.clamp(slot + groupScroll, 0, n);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		if (Config.get().sortMode == Config.SortMode.CUSTOM && e.button() == 0) {
			int i = groupAt(e.x(), e.y());
			if (i >= 0) {
				pressIndex = i;
				pressY = e.y();
				dragX = e.x();
				dragY = e.y();
				dragging = false;
				return true;
			}
		}
		return super.mouseClicked(e, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (pressIndex < 0) return super.mouseDragged(e, dx, dy);
		dragX = e.x();
		dragY = e.y();
		if (!dragging && Math.abs(dragY - pressY) > 3) {
			dragging = true;
			Button b = groupButtons.get(pressIndex);
			if (b != null) b.visible = false;
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		if (pressIndex < 0 || e.button() != 0) return super.mouseReleased(e);
		Config c = Config.get();
		if (dragging) move(pressIndex, dropIndex());
		else selected = pressIndex;
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
		pressIndex = -1;
		dragging = false;
		Config.save();
		rebuildWidgets();
		return true;
	}

	/** Bündnis an die Einfügestelle verschieben; die gewählte Auswahl und die Farben bleiben erhalten. */
	private void move(int from, int insertAt) {
		Config c = Config.get();
		if (from < 0 || from >= c.groups.size()) return;
		// automatische Farben hängen an der Position: vorher festschreiben, damit sie beim Verschieben bleiben
		for (Config.Group g : c.groups) if (g.color == 0) g.color = c.colorOf(g);
		Config.Group sel = selected >= 0 ? c.groups.get(selected) : null;
		Config.Group moved = c.groups.remove(from);
		if (insertAt > from) insertAt--;
		c.groups.add(Math.clamp(insertAt, 0, c.groups.size()), moved);
		selected = sel != null ? c.groups.indexOf(sel) : -1;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int step = scrollY > 0 ? -1 : 1;
		if (mouseX >= rightX) factionScroll += step * 3;
		else groupScroll += step;
		rebuildWidgets();
		return true;
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		super.render(g, mouseX, mouseY, partial);
		g.drawCenteredString(font, title, width / 2, 8, 0xFFFFFFFF);
		Config c = Config.get();
		g.drawString(font, c.sortMode == Config.SortMode.CUSTOM && c.groups.size() > 1 ? "Bündnisse (ziehen)" : "Bündnisse", leftX, listTop - 11, SECTION_COLOR);
		String right = selected >= 0 ? "Gefolge – Klick fügt zu „" + c.groups.get(selected).name + "“ hinzu" : "Gefolge";
		g.drawString(font, font.plainSubstrByWidth(right, rightW), rightX, listTop - 11, SECTION_COLOR);
		if (c.groups.isEmpty())
			g.drawString(font, "Noch kein Bündnis", leftX + 2, listTop + 6 + ROW + GAP, HINT_COLOR);
		if (Factions.all().isEmpty())
			g.drawString(font, "Gefolge werden geladen …", rightX + 2, listTop + ROW + GAP + 6, HINT_COLOR);
		if (dragging && pressIndex >= 0 && pressIndex < c.groups.size()) {
			// Einfügestelle als Linie, das gezogene Bündnis schwebt an der Maus
			int lineY = listTop + (dropIndex() - groupScroll) * (ROW + GAP) - 1 - GAP / 2;
			g.fill(leftX, lineY, leftX + leftW, lineY + 2, 0xFFFFC040);
			Config.Group dragged = c.groups.get(pressIndex);
			int top = (int) dragY - ROW / 2;
			g.fill(leftX + 4, top, leftX + leftW + 4, top + ROW, 0xF0202020);
			g.renderOutline(leftX + 4, top, leftW, ROW, c.colorOf(dragged) | 0xFF000000);
			g.drawString(font, Component.literal("■ ").withColor(c.colorOf(dragged))
					.append(Component.literal("≡ " + dragged.name).withStyle(ChatFormatting.GOLD)), leftX + 10, top + 6, 0xFFFFFFFF);
		}
	}

	@Override
	public void onClose() {
		Config.save();
		minecraft.setScreen(parent);
	}
}
