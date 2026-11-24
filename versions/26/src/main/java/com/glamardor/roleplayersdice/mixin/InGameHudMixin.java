package com.glamardor.roleplayersdice.mixin;

import com.glamardor.roleplayersdice.render.DiceOverlay;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Puts the die on screen, over everything else the interface has drawn.
 *
 * <p>At the tail rather than the head: a die that appeared underneath the hotbar and the chat would
 * be a die nobody could see. From 26.1 the in-game interface lives in its own class, {@link Hud},
 * and draws by extracting a render state rather than painting directly.
 */
@Mixin(Hud.class)
public abstract class InGameHudMixin {

	@Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
			at = @At("TAIL"))
	private void roleplayersdice$drawDie(GuiGraphicsExtractor context, DeltaTracker tickCounter, CallbackInfo ci) {
		DiceOverlay.render(context);
	}
}
