package de.gestuet.mixin;

import de.gestuet.GestuetClient;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gestüt-Taste abfangen, bevor andere Mods oder Tastenbelegungen sie bekommen. */
@Mixin(value = KeyboardHandler.class, priority = 900)
public abstract class KeyboardHandlerMixin {
	@Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
	private void gestuet$key(long window, int action, KeyEvent event, CallbackInfo ci) {
		if (GestuetClient.onRawKey(event.key(), action, event.modifiers())) ci.cancel();
	}
}
