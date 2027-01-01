package de.schreibstube.gui;

import de.schreibstube.Archive;
import de.schreibstube.SchreibstubeClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** Briefarchiv: gelesene Briefe suchen und auf Pergament nachlesen. */
public class ArchiveScreen extends Screen {
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
	private static final int ROW = 22;

	/** Ein Treffer samt der Zeile, die darunter steht. */
	private record Hit(Archive.Entry entry, String line) {
	}

	private final Screen parent;
	private List<Archive.Entry> all;
	private List<Hit> hits = List.of();
	private String query = "";
	private int selected = -1, scroll;
	private Button read, delete;
	private boolean confirmDelete;
	private Component status;
	private int listX, listY, listW, listH;

	public ArchiveScreen(Screen parent) {
		super(Component.literal("Briefarchiv"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		if (all == null) {
			all = Archive.reload();
			filter();
		}
		listW = Math.min(380, width - 40);
		listX = (width - listW) / 2;
		listY = 62;
		listH = (height - listY - 50) / ROW * ROW;

		EditBox search = addRenderableWidget(new EditBox(font, listX, 36, listW, 20, Component.literal("Suche")));
		search.setMaxLength(60);
		search.setValue(query);
		search.setResponder(s -> {
			if (s.equals(query)) return;
			query = s;
			filter();
			select(-1);
			scroll = 0;
		});
		setInitialFocus(search);

		int by = height - 28, bw = (listW - 12) / 4;
		read = addRenderableWidget(Button.builder(Component.literal("Lesen"), b -> read()).bounds(listX, by, bw, 20).build());
		delete = addRenderableWidget(Button.builder(Component.literal("Löschen"), b -> delete()).bounds(listX + bw + 4, by, bw, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Ordner öffnen"), b -> {
			try {
				Files.createDirectories(Archive.folder());
			} catch (IOException ignored) {
			}
			Util.getPlatform().openPath(Archive.folder());
		}).bounds(listX + 2 * (bw + 4), by, bw, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Zurück"), b -> onClose()).bounds(listX + 3 * (bw + 4), by, bw, 20).build());
		select(selected);
	}

	/** Gefundene Briefe (für Tests). */
	public int found() {
		return hits.size();
	}

	private void filter() {
		String q = fold(query.strip());
		hits = all.stream().map(e -> hit(e, q)).filter(java.util.Objects::nonNull).toList();
	}

	private static Hit hit(Archive.Entry e, String q) {
		String text = e.text().readable().plain().replaceAll("\\s+", " ").strip();
		if (q.isEmpty() || fold(e.sender()).contains(q) || fold(e.recipient()).contains(q)) return new Hit(e, text);
		if (!fold(text).contains(q)) return null;
		// Fundstelle zeigen: das letzte Wort davor, mit dem die Suche noch gelingt
		int from = 0;
		for (int i = text.indexOf(' '); i >= 0 && fold(text.substring(i + 1)).contains(q); i = text.indexOf(' ', i + 1)) from = i + 1;
		int start = from;
		for (int back = 0; back < 2 && start > 0; back++) start = text.lastIndexOf(' ', start - 2) + 1;
		return new Hit(e, (start > 0 ? "… " : "") + text.substring(start));
	}

	/** Groß und klein sowie „ue“ und „ü“ gelten als gleich, viele schreiben Briefe ohne Umlaute. */
	private static String fold(String s) {
		return s.toLowerCase(Locale.ROOT).replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss");
	}

	private void select(int i) {
		if (i != selected) confirmDelete = false;
		selected = i >= 0 && i < hits.size() ? i : -1;
		int rows = listH / ROW;
		if (selected >= 0) scroll = Math.clamp(scroll, Math.max(0, selected - rows + 1), selected);
		read.active = delete.active = selected >= 0;
		delete.setMessage(Component.literal(confirmDelete ? "Wirklich?" : "Löschen"));
	}

	private void read() {
		if (selected >= 0) minecraft.setScreen(new ParchmentScreen(this, hits.get(selected).entry));
	}

	private void delete() {
		if (selected < 0) return;
		if (!confirmDelete) {
			confirmDelete = true;
			select(selected);
			return;
		}
		try {
			Archive.delete(hits.get(selected).entry);
			status = null;
		} catch (IOException e) {
			SchreibstubeClient.LOGGER.warn("Löschen fehlgeschlagen", e);
			status = Component.literal("Löschen fehlgeschlagen: " + e.getMessage()).withStyle(ChatFormatting.RED);
		}
		all = Archive.reload();
		filter();
		select(-1);
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		Ui.wood(g, 0, 0, width, 30);
		g.drawCenteredString(font, Component.literal("✉ Briefarchiv").withStyle(ChatFormatting.BOLD), width / 2, 11, Ui.GOLD);
		String count = query.isBlank() ? all.size() + (all.size() == 1 ? " Brief" : " Briefe") : hits.size() + " von " + all.size();
		g.drawString(font, count, listX + listW - font.width(count), 11, 0xFFCFC2A8, true);
		Ui.parchment(g, listX, listY, listW, listH);
		int rows = listH / ROW;
		scroll = Math.max(0, Math.min(scroll, hits.size() - rows));
		if (hits.isEmpty()) {
			g.drawCenteredString(font, all.isEmpty() ? "Noch keine Briefe." : "Nichts gefunden.", listX + listW / 2, listY + 12, 0xFF8A7A60);
			if (all.isEmpty()) g.drawCenteredString(font, "Jeder Brief, den du liest, landet hier.", listX + listW / 2, listY + 24, 0xFF8A7A60);
		}
		for (int i = scroll; i < Math.min(hits.size(), scroll + rows); i++) {
			Archive.Entry e = hits.get(i).entry;
			int ry = listY + (i - scroll) * ROW;
			boolean hover = mouseX >= listX && mouseX < listX + listW && mouseY >= ry && mouseY < ry + ROW;
			if (i == selected) g.fill(listX + 2, ry + 1, listX + listW - 4, ry + ROW - 1, 0x40A0522D);
			else if (hover) g.fill(listX + 2, ry + 1, listX + listW - 4, ry + ROW - 1, 0x20A0522D);
			String date = DATE.format(e.read());
			int dateX = listX + listW - 8 - font.width(date);
			g.drawString(font, Component.literal(e.sender()).withStyle(ChatFormatting.BOLD), listX + 6, ry + 2, RichTextEditor.INK, false);
			int after = listX + 6 + font.width(Component.literal(e.sender()).withStyle(ChatFormatting.BOLD)) + 5;
			if (!e.recipient().isEmpty()) g.drawString(font, font.plainSubstrByWidth("an " + e.recipient(), Math.max(0, dateX - after - 4)), after, ry + 2, 0xFF8A7A60, false);
			g.drawString(font, date, dateX, ry + 2, 0xFF8A7A60, false);
			g.drawString(font, font.plainSubstrByWidth(hits.get(i).line, listW - 14), listX + 6, ry + 12, 0xFF6B5A40, false);
		}
		if (hits.size() > rows && rows > 0) {
			int bar = Math.max(8, listH * rows / hits.size());
			int by = listY + (listH - bar) * scroll / (hits.size() - rows);
			g.fill(listX + listW - 3, by, listX + listW - 1, by + bar, 0xFFA08458);
		}
		if (status != null) g.drawCenteredString(font, status, width / 2, height - 42, 0xFFFFFFFF);
		super.render(g, mouseX, mouseY, delta);
		// Der eingebaute Hinweis verschwindet, sobald das Feld angewählt ist, und das ist es hier von Anfang an
		if (query.isEmpty()) g.drawString(font, "Suchen: Name oder Text", listX + 12, 42, 0xFF8A8A8A, false);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		if (super.mouseClicked(e, doubleClick)) return true;
		if (e.x() < listX || e.x() >= listX + listW || e.y() < listY || e.y() >= listY + listH) return false;
		int i = scroll + (int) ((e.y() - listY) / ROW);
		if (i >= hits.size()) return false;
		boolean again = i == selected;
		select(i);
		if (doubleClick && again) read();
		return true;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		scroll -= (int) Math.signum(sy);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		switch (e.key()) {
			case GLFW.GLFW_KEY_DOWN -> select(Math.min(selected + 1, hits.size() - 1));
			case GLFW.GLFW_KEY_UP -> select(Math.max(selected - 1, 0));
			case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
				// Auf einem angewählten Knopf gilt Enter dem Knopf
				if (getFocused() instanceof Button) return super.keyPressed(e);
				if (selected < 0) select(0);
				read();
			}
			default -> {
				return super.keyPressed(e);
			}
		}
		return true;
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
