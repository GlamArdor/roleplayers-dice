package com.glamardor.roleplayersdice.mixin;

import com.glamardor.roleplayersdice.config.ConfigScreenMarker;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Leaves the world visible behind our own settings screen, so a die thrown from it can be seen.
 *
 * <p>Strictly for our screen: every other menu in the game, this mod's or anyone else's, keeps the
 * background it always had. The mod's own screen does not need this — it simply draws no background
 * — but the Cloth Config one is not ours to override, and this is the only way at it.
 *
 * <p>Both injections are optional, and both name the full signature rather than just the method.
 * Both of these methods have been reshaped inside the range this jar covers, and on a version where
 * the shape is different the right outcome is "the background is blurred again", not a game that
 * will not start.
 */
@Mixin(Screen.class)
public abstract class ScreenMixin {

	@Inject(method = "applyBlur(Lnet/minecraft/client/gui/DrawContext;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void roleplayersdice$noBlur(DrawContext context, CallbackInfo ci) {
		if (ConfigScreenMarker.isOurs((Screen) (Object) this)) {
			ci.cancel();
		}
	}

	@Inject(method = "renderDarkening(Lnet/minecraft/client/gui/DrawContext;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void roleplayersdice$noDarkening(DrawContext context, CallbackInfo ci) {
		if (ConfigScreenMarker.isOurs((Screen) (Object) this)) {
			ci.cancel();
		}
	}
}
