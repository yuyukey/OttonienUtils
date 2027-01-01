package de.schreibstube.gui;

import de.schreibstube.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** Wie Briefe aussehen: Pergament, Siegel, verzierter Anfang, Größe. */
public class ViewScreen extends Screen {
	private final Screen parent;

	public ViewScreen(Screen parent) {
		super(Component.literal("Briefansicht"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		Config c = Config.get();
		int y = 42;
		toggle(y, "Pergament", c.handwriting, v -> c.handwriting = v, "Briefe auf Pergament in gotischer Schrift zeigen statt als Buch");
		toggle(y += 24, "Siegel", c.seals, v -> c.seals = v, "Ungelesene Briefe sind mit Wachs versiegelt");
		toggle(y += 24, "Verzierter Anfang", c.initials, v -> c.initials = v, "Der erste Buchstabe ist groß und verziert");
		toggle(y += 24, "Briefarchiv", c.archive, v -> c.archive = v, "Jeden gelesenen Brief im Briefarchiv aufheben");
		addRenderableWidget(new SizeSlider(width / 2 - 100, y + 24, 200, () -> {
		}));
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(width / 2 - 100, height - 28, 200, 20).build());
	}

	private void toggle(int y, String label, boolean value, Consumer<Boolean> set, String tip) {
		CycleButton<Boolean> b = CycleButton.onOffBuilder(value).create(width / 2 - 100, y, 200, 20, Component.literal(label), (btn, v) -> set.accept(v));
		b.setTooltip(Tooltip.create(Component.literal(tip)));
		addRenderableWidget(b);
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		Ui.wood(g, 0, 0, width, 28);
		g.drawCenteredString(font, Component.literal(title.getString()).withStyle(ChatFormatting.BOLD), width / 2, 10, Ui.GOLD);
		super.render(g, mouseX, mouseY, partial);
	}

	@Override
	public void onClose() {
		Config.get().save();
		minecraft.setScreen(parent);
	}
}
