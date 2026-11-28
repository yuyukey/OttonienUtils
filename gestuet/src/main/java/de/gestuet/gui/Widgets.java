package de.gestuet.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;

/**
 * Bedienelemente im Aussehen der Lehenskarte (gleicher Stil wie dort) statt Minecrafts grauer Knöpfe. Alle teilen dieselbe Kachel:
 * Grund mit feiner Kante, beim Überfahren eine Tonstufe heller (weich übergeblendet), bei Tastaturfokus eine
 * goldene Kante, beim Drücken kurz einen Pixel tiefer.
 */
final class Widgets {
	private Widgets() {
	}

	/** Gemeinsamer Zustand für Überfahren und Drücken. */
	private static final class Feel {
		float hover;
		long pressedAt;

		void tick(boolean hovered) {
			hover += ((hovered ? 1 : 0) - hover) * 0.3f;
		}

		void press() {
			pressedAt = Theme.now();
		}

		/** 1 während der ersten 110 ms nach dem Drücken. */
		int dip() {
			return Theme.now() - pressedAt < 110 ? 1 : 0;
		}
	}

	private static void tile(GuiGraphics g, int x, int y, int w, int h, Feel f, boolean focused, boolean active) {
		int base = active ? Theme.RAISED : Theme.GROUND;
		g.fill(x, y, x + w, y + h, Theme.argb(focused ? Theme.GOLD : Theme.EDGE, 0xF0, 1));
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, Theme.argb(base, 0xF0, 1));
		if (f.hover > 0.02f && active) g.fill(x + 1, y + 1, x + w - 1, y + h - 1, Theme.argb(0x3A3228, 0xF0, f.hover));
		g.fill(x + 1, y + 1, x + w - 1, y + 2, Theme.argb(0x3B3329, 0xC0, 1));
	}

	private static String clip(String s, int max) {
		var font = Minecraft.getInstance().font;
		if (font.width(s) <= max) return s;
		while (s.length() > 1 && font.width(s + "…") > max) s = s.substring(0, s.length() - 1);
		return s + "…";
	}

	/** Schalter: Name links, rechts ein kleiner Schieber, der beim Umschalten weich hinübergleitet. */
	static final class Toggle extends AbstractButton {
		private final String label;
		private final Consumer<Boolean> set;
		private boolean value;
		private long changed;
		private final Feel feel = new Feel();

		Toggle(int x, int y, int w, int h, String label, boolean value, Consumer<Boolean> set) {
			super(x, y, w, h, Component.literal(label));
			this.label = label;
			this.value = value;
			this.set = set;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			value = !value;
			changed = Theme.now();
			feel.press();
			set.accept(value);
		}

		@Override
		protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float partial) {
			feel.tick(isHovered());
			int x = getX(), y = getY() + feel.dip(), w = getWidth(), h = getHeight();
			tile(g, x, y, w, h, feel, isFocused(), active);
			var font = Minecraft.getInstance().font;
			Theme.text(g, font, clip(label, w - 34), x + 7, y + (h - 8) / 2, Theme.INK, 1, false, 1);
			// Schieber: Spur 16×8, Knopf 6×6; gleitet in 140 ms mit ease-out
			float k = Theme.easeOut((Theme.now() - changed) / 140f);
			float pos = value ? k : 1 - k;
			int tx = x + w - 7 - 16, ty = y + (h - 8) / 2;
			g.fill(tx, ty, tx + 16, ty + 8, Theme.argb(Theme.EDGE, 1));
			g.fill(tx + 1, ty + 1, tx + 15, ty + 7, Theme.argb(blend(Theme.GROUND, Theme.GOLD_DEEP, pos), 1));
			int kx = tx + 1 + Math.round(8 * pos);
			g.fill(kx, ty + 1, kx + 6, ty + 7, Theme.argb(blend(Theme.MUTED, Theme.GOLD, pos), 1));
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput out) {
			defaultButtonNarrationText(out);
		}

		@Override
		public Component getMessage() {
			return Component.literal(label + ": " + (value ? "an" : "aus"));
		}
	}

	/** Auswahl: Name links, Wert rechts zwischen zwei Pfeilen; Linksklick vor, Rechtsklick zurück. */
	static final class Cycle<T> extends AbstractButton {
		private final String label;
		private final List<T> values;
		private final Function<T, String> name;
		private final Consumer<T> set;
		private int index;
		private long changed;
		private final Feel feel = new Feel();

		Cycle(int x, int y, int w, int h, String label, List<T> values, T value, Function<T, String> name, Consumer<T> set) {
			super(x, y, w, h, Component.literal(label));
			this.label = label;
			this.values = values;
			this.name = name;
			this.set = set;
			this.index = Math.max(0, values.indexOf(value));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			step(input.hasShiftDown() ? -1 : 1);
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
			if (e.button() == 1 && active && visible && isMouseOver(e.x(), e.y())) {
				playDownSound(Minecraft.getInstance().getSoundManager());
				step(-1);
				return true;
			}
			return super.mouseClicked(e, doubleClick);
		}

		private void step(int d) {
			index = Math.floorMod(index + d, values.size());
			changed = Theme.now();
			feel.press();
			set.accept(values.get(index));
		}

		@Override
		protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float partial) {
			feel.tick(isHovered());
			int x = getX(), y = getY() + feel.dip(), w = getWidth(), h = getHeight();
			tile(g, x, y, w, h, feel, isFocused(), active);
			var font = Minecraft.getInstance().font;
			int ty = y + (h - 8) / 2;
			String v = name.apply(values.get(index));
			int vw = font.width(v);
			Theme.text(g, font, clip(label, w - vw - 34), x + 7, ty, Theme.INK, 1, false, 1);
			// neuer Wert blendet kurz ein
			float k = Theme.easeOut((Theme.now() - changed) / 160f);
			int right = x + w - 7;
			Theme.text(g, font, "›", right - font.width("›"), ty, Theme.GOLD, 0.5f + 0.5f * feel.hover, false, 1);
			Theme.text(g, font, v, right - 8 - vw, ty, Theme.SUB, 0.3f + 0.7f * k, false, 1);
			Theme.text(g, font, "‹", right - 8 - vw - 8, ty, Theme.GOLD, 0.5f + 0.5f * feel.hover, false, 1);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput out) {
			defaultButtonNarrationText(out);
		}

		@Override
		public Component getMessage() {
			return Component.literal(label + ": " + name.apply(values.get(index)));
		}
	}

	/** Schieberegler: Name und Wert in einer Zeile, darunter eine goldene Spur mit Raute als Griff. */
	static final class Slider extends AbstractSliderButton {
		private final String label, unit;
		private final int min, max;
		private final IntConsumer set;
		private final Feel feel = new Feel();

		Slider(int x, int y, int w, int h, String label, String unit, int min, int max, int value, IntConsumer set) {
			super(x, y, w, h, Component.empty(), (value - min) / (double) (max - min));
			this.label = label;
			this.unit = unit;
			this.min = min;
			this.max = max;
			this.set = set;
			updateMessage();
		}

		private int current() {
			return (int) Math.round(min + value * (max - min));
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.literal(label + ": " + current() + unit));
		}

		@Override
		protected void applyValue() {
			set.accept(current());
		}

		@Override
		public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
			feel.tick(isHovered());
			int x = getX(), y = getY(), w = getWidth(), h = getHeight();
			tile(g, x, y, w, h, feel, isFocused(), active);
			var font = Minecraft.getInstance().font;
			String v = current() + unit;
			Theme.text(g, font, clip(label, w - font.width(v) - 20), x + 7, y + 4, Theme.INK, 1, false, 1);
			Theme.text(g, font, v, x + w - 7 - font.width(v), y + 4, Theme.SUB, 1, false, 1);
			int x0 = x + 7, x1 = x + w - 7, ly = y + h - 5;
			int kx = x0 + (int) Math.round((x1 - x0) * value);
			g.fill(x0, ly, x1, ly + 1, Theme.argb(Theme.EDGE, 1));
			g.fill(x0, ly, kx, ly + 1, Theme.argb(Theme.GOLD, 1));
			Theme.diamond(g, kx, ly, Theme.argb(Theme.GOLD, 0.75f + 0.25f * feel.hover));
		}
	}

	/** Schlichter Knopf mit Text in der Mitte. */
	static final class Action extends AbstractButton {
		private final Runnable run;
		private final Feel feel = new Feel();

		Action(int x, int y, int w, int h, String label, Runnable run) {
			super(x, y, w, h, Component.literal(label));
			this.run = run;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			feel.press();
			run.run();
		}

		@Override
		protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float partial) {
			feel.tick(isHovered());
			int x = getX(), y = getY() + feel.dip(), w = getWidth(), h = getHeight();
			tile(g, x, y, w, h, feel, isFocused(), active);
			var font = Minecraft.getInstance().font;
			Theme.centered(g, font, getMessage().getString(), x + w / 2, y + (h - 8) / 2, Theme.INK, 1, false, 1);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput out) {
			defaultButtonNarrationText(out);
		}
	}

	/** Kleiner Umschalter mit Raute: gefüllt in Gold, wenn an (z. B. Favorit). */
	static final class Mark extends AbstractButton {
		private final String label;
		private final Consumer<Boolean> set;
		private boolean value;
		private long changed;
		private final Feel feel = new Feel();

		Mark(int x, int y, int w, int h, String label, boolean value, Consumer<Boolean> set) {
			super(x, y, w, h, Component.literal(label));
			this.label = label;
			this.value = value;
			this.set = set;
			setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(label)));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			value = !value;
			changed = Theme.now();
			feel.press();
			set.accept(value);
		}

		@Override
		protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float partial) {
			feel.tick(isHovered());
			int x = getX(), y = getY() + feel.dip(), w = getWidth(), h = getHeight();
			tile(g, x, y, w, h, feel, isFocused(), active);
			int cx = x + w / 2, cy = y + h / 2;
			float k = Theme.easeOut((Theme.now() - changed) / 160f);
			float on = value ? k : 1 - k;
			// Umriss immer, Füllung blendet ein
			for (int d = -3; d <= 3; d++) {
				int half = 3 - Math.abs(d);
				g.fill(cx - half, cy + d, cx + half + 1, cy + d + 1, Theme.argb(Theme.GOLD_DEEP, 0.6f + 0.4f * feel.hover));
			}
			for (int d = -3; d <= 3; d++) {
				int half = 3 - Math.abs(d);
				g.fill(cx - half, cy + d, cx + half + 1, cy + d + 1, Theme.argb(Theme.GOLD, on));
			}
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput out) {
			defaultButtonNarrationText(out);
		}

		@Override
		public Component getMessage() {
			return Component.literal(label + ": " + (value ? "an" : "aus"));
		}
	}

	private static int blend(int a, int b, float k) {
		int r = Math.round(((a >> 16) & 0xFF) * (1 - k) + ((b >> 16) & 0xFF) * k);
		int gg = Math.round(((a >> 8) & 0xFF) * (1 - k) + ((b >> 8) & 0xFF) * k);
		int bb = Math.round((a & 0xFF) * (1 - k) + (b & 0xFF) * k);
		return (r << 16) | (gg << 8) | bb;
	}
}
