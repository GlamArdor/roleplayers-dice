package com.glamardor.roleplayersdice.mixin;

import com.glamardor.roleplayersdice.config.DiceConfig;
import com.glamardor.roleplayersdice.roll.RollDirector;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Escape takes the die off the screen instead of opening the game menu.
 *
 * <p>Hooked at the menu rather than at the key, because this is the one place every way of asking
 * to get out of what you are looking at arrives — and because a key hook would have to know which
 * key that is on this player's keyboard.
 *
 * <p>Only the first press. The die is gone by the time it returns, so pressing escape again opens
 * the menu as it always did, and nobody is ever trapped behind a d20.
 */
@Mixin(MinecraftClient.class)
public class GameMenuMixin {

	@Inject(method = "openGameMenu", at = @At("HEAD"), cancellable = true, require = 0)
	private void roleplayersdice$dismissDie(boolean pauseOnly, CallbackInfo ci) {
		if (!DiceConfig.get().dismissOnEscape) {
			return;
		}
		MinecraftClient client = (MinecraftClient) (Object) this;
		if (client.currentScreen != null) {
			return;
		}
		if (RollDirector.dismiss()) {
			ci.cancel();
		}
	}
}
