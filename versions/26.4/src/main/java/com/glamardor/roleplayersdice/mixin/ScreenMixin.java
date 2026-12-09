package com.glamardor.roleplayersdice.mixin;

import com.glamardor.roleplayersdice.config.ConfigScreenMarker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Leaves the world visible behind our own settings screen, so a die thrown from it can be seen.
 *
 * <p>Strictly for our screen: every other menu in the game, this mod's or anyone else's, keeps the
 * background it always had. The mod's own screen does not need this – it simply draws no background
 * – but the Cloth Config one is not ours to override, and this is the only way at it.
 *
 * <p>Three ways in, because in 26.x a screen picks one of two backgrounds: a translucent gradient
 * for in-game interfaces, a blur with the menu texture for everything else.
 */
@Mixin(Screen.class)
public abstract class ScreenMixin {

	@Inject(method = "extractBlurredBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
			at = @At("HEAD"), cancellable = true)
	private void roleplayersdice$noBlur(GuiGraphicsExtractor context, CallbackInfo ci) {
		if (ConfigScreenMarker.isOurs((Screen) (Object) this)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractMenuBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
			at = @At("HEAD"), cancellable = true)
	private void roleplayersdice$noDarkening(GuiGraphicsExtractor context, CallbackInfo ci) {
		if (ConfigScreenMarker.isOurs((Screen) (Object) this)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractTransparentBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
			at = @At("HEAD"), cancellable = true)
	private void roleplayersdice$noGradient(GuiGraphicsExtractor context, CallbackInfo ci) {
		if (ConfigScreenMarker.isOurs((Screen) (Object) this)) {
			ci.cancel();
		}
	}
}
