package de.aktivitaeten.gui;

import de.aktivitaeten.Config;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Einstellungen (über Mod Menu oder /aktivitaeten einstellungen) im Stil der Lehenskarte, in zwei Reitern. Unter
 * „Liste“ zeigt eine Vorschau die Liste, wie sie im Spiel aussieht; ein Klick darauf öffnet das Verschieben.
 */
public class SettingsScreen extends Screen {
	private enum Tab {
		LISTE("Liste"), ALLGEMEIN("Allgemein");

		final String label;

		Tab(String label) {
			this.label = label;
		}
	}

	private static final int W = 164, H = 20, GAP = 4, PANEL_TOP = 62, PREVIEW_H = 80, PREVIEW_ROWS = 2;

	private final Screen parent;
	private Tab tab = Tab.LISTE;
	private final ActivityHud.Anim previewAnim = new ActivityHud.Anim();
	private float previewHover;
	/** Unterstrich unter dem aktiven Reiter: gleitet beim Wechsel (ease-in-out) zum neuen Reiter. */
	private float lineFromX, lineFromW, lineToX, lineToW;
	private long lineStart;

	public SettingsScreen(Screen parent) {
		super(Component.literal("Aktivitäten – Einstellungen"));
		this.parent = parent;
	}

	private int left() {
		return width / 2 - W - GAP / 2;
	}

	private int right() {
		return width / 2 + GAP / 2;
	}

	@Override
	protected void init() {
		Config c = Config.get();

		int tabW = 76, tabX = width / 2 - tabW * Tab.values().length / 2;
		for (Tab t : Tab.values()) {
			addRenderableWidget(new TabButton(tabX, 40, tabW, 16, t));
			if (t == tab && lineStart == 0) {
				lineFromX = lineToX = tabX;
				lineFromW = lineToW = tabW;
			}
			tabX += tabW;
		}

		int y = PANEL_TOP + 8;
		switch (tab) {
			case LISTE -> {
				y += PREVIEW_H + 4;
				toggle(left(), y, "Liste", c.hudEnabled, v -> c.hudEnabled = v);
				addRenderableWidget(new Widgets.Cycle<>(right(), y, W, H, "Position", List.of(Config.Position.values()), c.position,
						p -> p.label, v -> c.position = v));
				y += H + GAP;
				slider(left(), y, "Einträge", "", 1, 20, c.maxEntries, v -> c.maxEntries = v);
				slider(right(), y, "Größe", " %", Config.MIN_SCALE, Config.MAX_SCALE, c.scale, v -> c.scale = v);
			}
			case ALLGEMEIN -> {
				toggle(left(), y, "Auch wenn leer", c.showWhenEmpty, v -> c.showWhenEmpty = v);
				toggle(right(), y, "Chat-Meldungen", c.notifyNew, v -> c.notifyNew = v);
				y += H + GAP;
				toggle(left(), y, "Animationen", c.animations, v -> {
					c.animations = v;
					previewAnim.replay();
				});
				toggle(right(), y, "Nur auf Ottonien", c.onlyOnOttonien, v -> c.onlyOnOttonien = v);
				y += H + GAP;
				slider(left(), y, "Hintergrund", " %", 0, 100, c.backgroundOpacity, v -> c.backgroundOpacity = v);
			}
		}

		addRenderableWidget(new Widgets.Action(width / 2 - 100, height - 28, 200, 20, "Fertig", this::onClose));
	}

	private void toggle(int x, int y, String label, boolean value, Consumer<Boolean> set) {
		addRenderableWidget(new Widgets.Toggle(x, y, W, H, label, value, set));
	}

	private void slider(int x, int y, String label, String unit, int min, int max, int value, IntConsumer set) {
		addRenderableWidget(new Widgets.Slider(x, y, W, H, label, unit, min, max, value, set));
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
		super.renderBackground(g, mouseX, mouseY, partial);
		int px = left() - 10, pw = W * 2 + GAP + 20, py = PANEL_TOP, ph = height - 36 - PANEL_TOP;
		Theme.panel(g, px, py, pw, ph, 1);
		Theme.brackets(g, px + 2, py + 2, pw - 4, ph - 4, 6, Theme.argb(Theme.GOLD, 0.9f));

		// Kopf wie bei der Lehenskarte: Name groß, darunter klein
		Theme.centered(g, font, "Aktivitäten", width / 2, 10, Theme.INK, 1, true, 2);
		Theme.centered(g, font, "Einstellungen", width / 2, 28, Theme.SUB, 1, false, 1);

		float k = Theme.easeInOut((Theme.now() - lineStart) / 200f);
		float lx = lineFromX + (lineToX - lineFromX) * k, lw = lineFromW + (lineToW - lineFromW) * k;
		Theme.goldRule(g, Math.round(lx + 14), Math.round(lx + lw - 14), 56, 1);

		if (tab == Tab.LISTE) drawPreview(g, mouseX, mouseY);
	}

	/** Vorschau oben in der Tafel: die ersten Einträge in Originalgröße, mittig. */
	private void drawPreview(GuiGraphics g, int mouseX, int mouseY) {
		int[] a = previewArea();
		int ax = a[0], ay = a[1], aw = a[2], ah = a[3];
		g.fill(ax, ay, ax + aw, ay + ah, Theme.argb(Theme.RAISED, 0xC0, 1));
		float target = inPreview(mouseX, mouseY) ? 1 : 0;
		previewHover += (target - previewHover) * 0.3f;
		if (previewHover > 0.02f) Theme.brackets(g, ax, ay, aw, ah, 6, Theme.argb(Theme.GOLD, previewHover));
		Theme.centered(g, font, "Vorschau · zum Verschieben klicken", ax + aw / 2, ay + ah - 11,
				previewHover > 0.5f ? Theme.SUB : Theme.MUTED, 1, false, 1);

		var all = ActivityHud.rowsOrSample();
		var rows = all.subList(0, Math.min(PREVIEW_ROWS, all.size()));
		int[] wh = ActivityHud.size(font, rows);
		int x = ax + (aw - wh[0]) / 2, y = ay + Math.max(3, (ah - 13 - wh[1]) / 2);
		g.enableScissor(ax, ay, ax + aw, ay + ah - 13);
		ActivityHud.drawAt(g, rows, x, y, previewAnim);
		g.disableScissor();
	}

	/** Vorschaufläche {x, y, w, h}. */
	private int[] previewArea() {
		int px = left() - 10, pw = W * 2 + GAP + 20;
		return new int[]{px + 8, PANEL_TOP + 8, pw - 16, PREVIEW_H};
	}

	private boolean inPreview(double mx, double my) {
		if (tab != Tab.LISTE) return false;
		int[] a = previewArea();
		return mx >= a[0] && mx < a[0] + a[2] && my >= a[1] && my < a[1] + a[3];
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		if (e.button() == 0 && inPreview(e.x(), e.y())) {
			Button.playButtonClickSound(minecraft.getSoundManager());
			Config.get().save();
			minecraft.setScreen(new OverlayMoveScreen(this));
			return true;
		}
		return super.mouseClicked(e, doubleClick);
	}

	private void select(Tab t, int x, int w) {
		if (t == tab) return;
		float k = Theme.easeInOut((Theme.now() - lineStart) / 200f);
		lineFromX = lineFromX + (lineToX - lineFromX) * k;
		lineFromW = lineFromW + (lineToW - lineFromW) * k;
		lineToX = x;
		lineToW = w;
		lineStart = Theme.now();
		tab = t;
		if (t == Tab.LISTE) previewAnim.replay();
		rebuildWidgets();
	}

	/** Reiter: nur Schrift, aktiv in Pergament, sonst gedämpft; beim Überfahren heller. */
	private final class TabButton extends AbstractWidget {
		private final Tab target;

		TabButton(int x, int y, int w, int h, Tab target) {
			super(x, y, w, h, Component.literal(target.label));
			this.target = target;
		}

		@Override
		protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
			boolean active = tab == target;
			int color = active ? Theme.INK : isHoveredOrFocused() ? Theme.SUB : 0xC4B9A4;
			Theme.centered(g, font, target.label, getX() + getWidth() / 2, getY() + 4, color, 1, true, 1);
		}

		@Override
		public void onClick(MouseButtonEvent event, boolean doubleClick) {
			select(target, getX(), getWidth());
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput out) {
			defaultButtonNarrationText(out);
		}
	}

	@Override
	public void onClose() {
		Config.get().save();
		minecraft.setScreen(parent);
	}
}
