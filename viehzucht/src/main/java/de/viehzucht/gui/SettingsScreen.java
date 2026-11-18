package de.viehzucht.gui;

import de.viehzucht.Config;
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
 * Einstellungen (über Mod Menu oder /viehzucht einstellungen) im Stil der Lehenskarte, in zwei Reitern. Unter
 * „Tafel“ zeigt eine Vorschau die Tafel, wie sie im Spiel aussieht; ein Klick darauf öffnet das Verschieben.
 */
public class SettingsScreen extends Screen {
	private enum Tab {
		TAFEL("Tafel"), ALLGEMEIN("Allgemein");

		final String label;

		Tab(String label) {
			this.label = label;
		}
	}

	private static final int W = 164, H = 20, GAP = 4, PANEL_TOP = 58, TAB_Y = 38, PREVIEW_H = 88;

	private final Screen parent;
	private Tab tab = Tab.TAFEL;
	private final InfoHud.Anim previewAnim = new InfoHud.Anim();
	private float previewHover;
	/** Unterstrich unter dem aktiven Reiter: gleitet beim Wechsel (ease-in-out) zum neuen Reiter. */
	private float lineFromX, lineFromW, lineToX, lineToW;
	private long lineStart;

	public SettingsScreen(Screen parent) {
		super(Component.literal("Viehzucht – Einstellungen"));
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
			addRenderableWidget(new TabButton(tabX, TAB_Y, tabW, 16, t));
			if (t == tab && lineStart == 0) {
				lineFromX = lineToX = tabX;
				lineFromW = lineToW = tabW;
			}
			tabX += tabW;
		}

		int y = PANEL_TOP + 8;
		switch (tab) {
			case TAFEL -> {
				y += PREVIEW_H + 4;
				toggle(left(), y, "Tafel", c.overlayEnabled, v -> c.overlayEnabled = v);
				toggle(right(), y, "♂ / ♀ am Namen", c.nametagGender, v -> c.nametagGender = v);
				y += H + GAP;
				slider(left(), y, "Größe", " %", 50, 200, Math.round(InfoHud.scale() * 100), v -> c.hudScale = v / 100f);
				slider(right(), y, "Hintergrund", " %", 0, 100, c.backgroundOpacity, v -> c.backgroundOpacity = v);
			}
			case ALLGEMEIN -> {
				toggle(left(), y, "Automatisch abfragen", c.autoQuery, v -> c.autoQuery = v);
				toggle(right(), y, "Antworten ausblenden", c.hideAutoChat, v -> c.hideAutoChat = v);
				y += H + GAP;
				toggle(left(), y, "Auch eigene ausblenden", c.hideChatInfo, v -> c.hideChatInfo = v);
				toggle(right(), y, "Animationen", c.animations, v -> {
					c.animations = v;
					previewAnim.replay();
				});
				y += H + GAP;
				toggle(left(), y, "Geschorene leuchten", c.glowSheared, v -> c.glowSheared = v);
				toggle(right(), y, "Gepaarte leuchten", c.glowBred, v -> c.glowBred = v);
				y += H + GAP;
				toggle(left(), y, "Nur auf Ottonien", c.onlyOnOttonien, v -> c.onlyOnOttonien = v);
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
		int px = left() - 10, pw = W * 2 + GAP + 20, py = PANEL_TOP, ph = height - 34 - PANEL_TOP;
		Theme.panel(g, px, py, pw, ph, 1);
		Theme.brackets(g, px + 2, py + 2, pw - 4, ph - 4, 6, Theme.argb(Theme.GOLD, 0.9f));

		// Kopf wie bei der Lehenskarte: Name groß, darunter klein
		Theme.centered(g, font, "Viehzucht", width / 2, 8, Theme.INK, 1, true, 2);
		Theme.centered(g, font, "Einstellungen", width / 2, 26, Theme.SUB, 1, false, 1);

		float k = Theme.easeInOut((Theme.now() - lineStart) / 200f);
		float lx = lineFromX + (lineToX - lineFromX) * k, lw = lineFromW + (lineToW - lineFromW) * k;
		Theme.goldRule(g, Math.round(lx + 14), Math.round(lx + lw - 14), TAB_Y + 15, 1);

		if (tab == Tab.TAFEL) drawPreview(g, mouseX, mouseY);
	}

	/** Vorschau oben in der Tafel: Beispiel-Tafel links in Originalgröße, rechts der Hinweis. */
	private void drawPreview(GuiGraphics g, int mouseX, int mouseY) {
		int[] a = previewArea();
		int ax = a[0], ay = a[1], aw = a[2], ah = a[3];
		g.fill(ax, ay, ax + aw, ay + ah, Theme.argb(Theme.RAISED, 0xC0, 1));
		float target = inPreview(mouseX, mouseY) ? 1 : 0;
		previewHover += (target - previewHover) * 0.3f;
		if (previewHover > 0.02f) Theme.brackets(g, ax, ay, aw, ah, 6, Theme.argb(Theme.GOLD, previewHover));

		int[] size = InfoHud.sampleSize();
		int cardX = ax + 10, cardY = ay + (ah - size[1]) / 2;
		g.enableScissor(ax, ay, ax + aw, ay + ah);
		InfoHud.drawSampleAt(g, cardX, cardY, previewAnim);
		g.disableScissor();

		int textX = cardX + size[0] + 12, textR = ax + aw - 10, cx = (textX + textR) / 2;
		int color = previewHover > 0.5f ? Theme.SUB : Theme.MUTED;
		Theme.centered(g, font, "Vorschau", cx, ay + ah / 2 - 10, Theme.INK, 1, false, 1);
		Theme.centered(g, font, "Klicken zum Verschieben", cx, ay + ah / 2 + 2, color, 1, false, 1);
	}

	/** Vorschaufläche {x, y, w, h}. */
	private int[] previewArea() {
		int px = left() - 10, pw = W * 2 + GAP + 20;
		return new int[]{px + 8, PANEL_TOP + 8, pw - 16, PREVIEW_H};
	}

	private boolean inPreview(double mx, double my) {
		if (tab != Tab.TAFEL) return false;
		int[] a = previewArea();
		return mx >= a[0] && mx < a[0] + a[2] && my >= a[1] && my < a[1] + a[3];
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		if (e.button() == 0 && inPreview(e.x(), e.y())) {
			Button.playButtonClickSound(minecraft.getSoundManager());
			Config.get().save();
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
		if (t == Tab.TAFEL) previewAnim.replay();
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
