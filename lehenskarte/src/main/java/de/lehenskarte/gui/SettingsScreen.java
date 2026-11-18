package de.lehenskarte.gui;

import de.lehenskarte.Config;
import de.lehenskarte.data.LehenState;
import de.lehenskarte.xaero.XaeroBridge;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Einstellungen (über Mod Menu oder /lehenskarte einstellungen), in drei Reitern. Unter „Anzeige“ zeigt eine
 * Vorschau den gewählten Stil mit dem eigenen Lehen; wechselt der Stil, spielt sie das Einblenden neu ab.
 */
public class SettingsScreen extends Screen {
	private enum Tab {
		ANZEIGE("Anzeige"), KARTE("Karte"), ALLGEMEIN("Allgemein");

		final String label;

		Tab(String label) {
			this.label = label;
		}
	}

	private static final int W = 164, H = 20, GAP = 4, PANEL_TOP = 62, PREVIEW_H = 80;

	private final Screen parent;
	private Tab tab = Tab.ANZEIGE;
	/** Unterstrich unter dem aktiven Reiter: gleitet beim Wechsel (ease-in-out) zum neuen Reiter. */
	private float lineFromX, lineFromW, lineToX, lineToW;
	private long lineStart;
	private long previewStart = Theme.now();
	private LehenHud.Content preview;

	public SettingsScreen(Screen parent) {
		super(Component.literal("Lehenskarte – Einstellungen"));
		this.parent = parent;
	}

	/** Mit einem bestimmten Reiter öffnen (0 Anzeige, 1 Karte, 2 Allgemein). */
	public SettingsScreen(Screen parent, int tab) {
		this(parent);
		this.tab = Tab.values()[Math.max(0, Math.min(Tab.values().length - 1, tab))];
	}

	private int left() {
		return width / 2 - W - GAP / 2;
	}

	private int right() {
		return width / 2 + GAP / 2;
	}

	@Override
	protected void init() {
		preview = LehenHud.sample(minecraft);
		Config c = Config.get();

		// Reiter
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
			case ANZEIGE -> {
				y += PREVIEW_H;
				toggle(left(), y, "Anzeige oben", c.hudEnabled, v -> c.hudEnabled = v);
				addRenderableWidget(new Widgets.Cycle<>(right(), y, W, H, "Stil", java.util.List.of(HudStyle.values()), HudStyle.of(c.hudStyle),
						s -> s.label, v -> {
					c.hudStyle = v.name();
					previewStart = Theme.now();
					LehenHud.replay();
				}));
				y += H + GAP;
				addRenderableWidget(new Widgets.Cycle<>(left(), y, W, H, "Zeigen", java.util.List.of(false, true), c.hudOnlyOnEnter,
						v -> v ? "Beim Betreten" : "Immer", v -> c.hudOnlyOnEnter = v));
				toggle(right(), y, "Animationen", c.animations, v -> {
					c.animations = v;
					previewStart = Theme.now();
				});
			}
			case KARTE -> {
				toggle(left(), y, "Karte", c.overlayEnabled, v -> c.overlayEnabled = v);
				toggle(right(), y, "Gemalte Karte", c.paintedMap, v -> c.paintedMap = v);
				y += H + GAP;
				slider(left(), y, "Füllung", 0, 60, c.fillOpacity, v -> c.fillOpacity = v);
				slider(right(), y, "Grenzen", 0, 100, c.borderOpacity, v -> c.borderOpacity = v);
				y += H + GAP;
				toggle(left(), y, "Zusammenfassen", c.groupOnZoomOut, v -> c.groupOnZoomOut = v);
				toggle(right(), y, "Minimap-Grenzen", c.minimapBorders, v -> c.minimapBorders = v);
				y += H + GAP;
				toggle(left(), y, "Wappen auf Karte", c.bannersOnMap, v -> c.bannersOnMap = v);
				slider(right(), y, "Wappengröße", 50, 200, c.bannerScale, v -> c.bannerScale = v);
				y += H + GAP;
				toggle(left(), y, "NPC-Dörfer", c.npcVillages, v -> c.npcVillages = v);
			}
			case ALLGEMEIN -> {
				toggle(left(), y, "Chat-Meldungen", c.notifyChanges, v -> c.notifyChanges = v);
				toggle(right(), y, "Nur auf Ottonien", c.onlyOnOttonien, v -> c.onlyOnOttonien = v);
			}
		}

		addRenderableWidget(new Widgets.Action(width / 2 - 100, height - 28, 200, 20, "Fertig", this::onClose));
	}

	private int panelBottom() {
		return height - 36;
	}

	private void toggle(int x, int y, String label, boolean value, Consumer<Boolean> set) {
		addRenderableWidget(new Widgets.Toggle(x, y, W, H, label, value, set));
	}

	private void slider(int x, int y, String label, int min, int max, int value, IntConsumer set) {
		addRenderableWidget(new Widgets.Slider(x, y, W, H, label, min, max, value, set));
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
		super.renderBackground(g, mouseX, mouseY, partial);
		int px = left() - 10, pw = W * 2 + GAP + 20, py = PANEL_TOP, ph = panelBottom() - PANEL_TOP;
		Theme.panel(g, px, py, pw, ph, 1);
		Theme.brackets(g, px + 2, py + 2, pw - 4, ph - 4, 6, Theme.argb(Theme.GOLD, 0.9f));

		// Kopf: Name groß, darunter klein, wie die Anzeige selbst
		Theme.centered(g, font, "Lehenskarte", width / 2, 10, Theme.INK, 1, true, 2);
		Theme.centered(g, font, "Einstellungen", width / 2, 28, Theme.SUB, 1, false, 1);

		// Unterstrich des aktiven Reiters
		float k = Theme.easeInOut((Theme.now() - lineStart) / 200f);
		float lx = lineFromX + (lineToX - lineFromX) * k, lw = lineFromW + (lineToW - lineFromW) * k;
		Theme.goldRule(g, Math.round(lx + 14), Math.round(lx + lw - 14), 56, 1);

		if (tab == Tab.ANZEIGE) drawPreview(g, px, py, pw, mouseX, mouseY);
		if (tab == Tab.KARTE) {
			Theme.centered(g, font, "„Gemalte Karte“ wirkt vollständig erst nach einem Neustart",
					width / 2, panelBottom() - 14, Theme.MUTED, 1, false, 1);
		}
	}

	/** Vorschau des gewählten Stils, mittig im oberen Teil der Tafel, mit Einblenden bei jedem Wechsel. */
	private void drawPreview(GuiGraphics g, int px, int py, int pw, int mouseX, int mouseY) {
		HudStyle style = HudStyle.of(Config.get().hudStyle);
		int[] wh = LehenHud.size(style, font, preview);
		int[] a = previewArea();
		int ax = a[0], ay = a[1], aw = a[2], ah = a[3];
		g.fill(ax, ay, ax + aw, ay + ah, Theme.argb(Theme.RAISED, 0xC0, 1));
		// Klick auf die Vorschau öffnet das Verschieben; beim Überfahren Eckwinkel und Hinweis
		float target = inPreview(mouseX, mouseY) ? 1 : 0;
		previewHover += (target - previewHover) * 0.3f;
		if (previewHover > 0.02f) Theme.brackets(g, ax, ay, aw, ah, 6, Theme.argb(Theme.GOLD, previewHover));
		// feste Bildunterschrift statt eines Hinweises über der Vorschau; beim Überfahren in Gold
		Theme.centered(g, font, "Vorschau · zum Verschieben klicken", ax + aw / 2, ay + ah - 10,
				previewHover > 0.5f ? Theme.SUB : Theme.MUTED, 1, false, 1);
		float t = Config.get().animations ? Theme.clamp01((Theme.now() - previewStart) / (float) LehenHud.ENTER_MS) : 1;
		int x = ax + (aw - wh[0]) / 2, y = ay + Math.max(3, (ah - 12 - wh[1]) / 2);
		g.enableScissor(ax, ay, ax + aw, ay + ah);
		LehenHud.draw(g, font, style, preview, x, y, t, 1);
		g.disableScissor();
	}

	private float previewHover;

	/** Vorschaufläche {x, y, w, h} im oberen Teil der Tafel. */
	private int[] previewArea() {
		int px = left() - 10, pw = W * 2 + GAP + 20;
		return new int[]{px + 8, PANEL_TOP + 8, pw - 16, PREVIEW_H - 6};
	}

	private boolean inPreview(double mx, double my) {
		if (tab != Tab.ANZEIGE) return false;
		int[] a = previewArea();
		return mx >= a[0] && mx < a[0] + a[2] && my >= a[1] && my < a[1] + a[3];
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		if (e.button() == 0 && inPreview(e.x(), e.y())) {
			Button.playButtonClickSound(minecraft.getSoundManager());
			minecraft.setScreen(new HudPositionScreen(this));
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
		if (t == Tab.ANZEIGE) previewStart = Theme.now();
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
		LehenState.rebuild();
		XaeroBridge.refresh();
		minecraft.setScreen(parent);
	}
}
