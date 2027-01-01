package de.schreibstube.mixin;

import de.schreibstube.Archive;
import de.schreibstube.Config;
import de.schreibstube.gui.ParchmentScreen;
import de.schreibstube.send.HeldLetter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundOpenBookPacket;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Briefe öffnen sich als Pergament statt als Buch. Andere Bücher bleiben, wie sie sind. */
@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {
	@Inject(method = "handleOpenBook", cancellable = true,
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;setScreen(Lnet/minecraft/client/gui/screens/Screen;)V"))
	private void schreibstube$openLetter(ClientboundOpenBookPacket packet, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		ItemStack stack = mc.player.getItemInHand(packet.getHand());
		if (!HeldLetter.isLetter(stack)) return;
		if (!Config.get().handwriting) {
			if (!HeldLetter.isStarted(stack)) Archive.add(HeldLetter.read(stack));
			return;
		}
		mc.setScreen(new ParchmentScreen(stack));
		ci.cancel();
	}
}
