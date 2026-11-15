package de.advancedtab.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.advancedtab.AllianceBoxes;
import de.advancedtab.Config;
import de.advancedtab.TabSort;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** TAB-Liste nach Bündnissen/Gefolgen sortieren und darunter die Anzahl online je Bündnis zeigen. */
@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayMixin {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	private Component footer;
	@Shadow
	private Component header;

	@Shadow
	protected abstract List<PlayerInfo> getPlayerInfos();

	@Shadow
	public abstract Component getNameForDisplay(PlayerInfo info);
	@Unique
	private Component advancedtab$serverFooter;
	@Unique
	private boolean advancedtab$swapped;

	@Inject(method = "getPlayerInfos", at = @At("RETURN"), cancellable = true)
	private void advancedtab$sort(CallbackInfoReturnable<List<PlayerInfo>> cir) {
		cir.setReturnValue(TabSort.sort(cir.getReturnValue()));
	}

	/** Die Liste, die render() gleich zeichnet, für die Bündnis-Boxen merken. */
	@ModifyExpressionValue(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;getPlayerInfos()Ljava/util/List;"))
	private List<PlayerInfo> advancedtab$shown(List<PlayerInfo> shown) {
		AllianceBoxes.begin(shown);
		return shown;
	}

	/** Hintergrund-Feld jedes Eintrags (dritter fill-Aufruf in render). */
	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V", ordinal = 2))
	private void advancedtab$slot(GuiGraphics g, int x0, int y0, int x1, int y1, int color, Operation<Void> original) {
		original.call(g, x0, y0, x1, y1, color);
		AllianceBoxes.slot(g, x0, y0, x1, y1);
	}

	@Inject(method = "render", at = @At("HEAD"))
	private void advancedtab$addCounts(GuiGraphics g, int width, Scoreboard scoreboard, @Nullable Objective objective, CallbackInfo ci) {
		ClientPacketListener connection = minecraft.getConnection();
		if (!Config.activeHere() || !Config.get().showCounts || connection == null) return;
		Component counts = TabSort.summary(connection.getListedOnlinePlayers(), minecraft.font, advancedtab$listWidth(width, objective));
		if (counts.getString().isEmpty()) return;
		advancedtab$serverFooter = footer;
		advancedtab$swapped = true;
		footer = footer == null ? counts : Component.empty().append(footer).append("\n").append(counts);
	}

	/**
	 * Breite, die die Liste ohne unsere Zeilen hätte (wie in render berechnet: Spalten aus den Namen, dazu Kopf und
	 * Punkte, mindestens so breit wie der Header des Servers). Die Übersicht wird darauf umgebrochen.
	 */
	@Unique
	private int advancedtab$listWidth(int width, @Nullable Objective objective) {
		var font = minecraft.font;
		List<PlayerInfo> infos = getPlayerInfos();
		int name = 0;
		for (PlayerInfo info : infos) name = Math.max(name, font.width(getNameForDisplay(info)));
		int rows = infos.size(), cols = 1;
		while (rows > 20) rows = (infos.size() + ++cols - 1) / cols;
		int score = objective == null ? 0 : 40;
		int col = Math.min(cols * (9 + name + score + 13), width - 50) / cols;
		int list = col * cols + (cols - 1) * 5;
		if (header != null)
			for (var line : font.split(header, width - 50)) list = Math.max(list, font.width(line));
		if (footer != null)
			for (var line : font.split(footer, width - 50)) list = Math.max(list, font.width(line));
		return Math.max(list, 150);
	}

	@Inject(method = "render", at = @At("RETURN"))
	private void advancedtab$restore(GuiGraphics g, int width, Scoreboard scoreboard, @Nullable Objective objective, CallbackInfo ci) {
		AllianceBoxes.finish(g);
		if (!advancedtab$swapped) return;
		footer = advancedtab$serverFooter;
		advancedtab$serverFooter = null;
		advancedtab$swapped = false;
	}
}
