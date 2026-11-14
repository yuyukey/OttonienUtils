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
		Component counts = TabSort.summary(connection.getListedOnlinePlayers());
		if (counts.getString().isEmpty()) return;
		advancedtab$serverFooter = footer;
		advancedtab$swapped = true;
		footer = footer == null ? counts : Component.empty().append(footer).append("\n").append(counts);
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
