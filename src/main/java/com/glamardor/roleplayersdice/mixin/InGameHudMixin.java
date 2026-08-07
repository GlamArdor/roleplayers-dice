package com.glamardor.roleplayersdice.mixin;

import com.glamardor.roleplayersdice.render.DiceOverlay;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Puts the die on screen, over everything else the interface has drawn.
 *
 * <p>At the tail rather than the head: a die that appeared underneath the hotbar and the chat would
 * be a die nobody could see.
 *
 * <p>Two hooks for one method, because it changed shape at 1.20.5: it took a bare float before, and
 * a tick counter from there on. The first is written the way mixins are normally written and covers
 * 1.21 to 1.21.11. The second names its target in intermediary and asks not to be remapped, which
 * is the only way to reach a signature that does not exist in the mappings this was compiled
 * against; it covers 1.20.5 and 1.20.6, and quietly does nothing anywhere else.
 *
 * <p>Neither is required on its own, since on any given version exactly one of them can apply.
 * {@link DiceOverlay#hasDrawn()} is what notices if somehow neither did.
 */
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {

	@Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/render/RenderTickCounter;)V",
			at = @At("TAIL"), require = 0)
	private void roleplayersdice$drawDie(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		DiceOverlay.render(context);
	}

	@Inject(method = "method_1753(Lnet/minecraft/class_332;F)V", at = @At("TAIL"),
			require = 0, remap = false)
	private void roleplayersdice$drawDieOnOldVersions(DrawContext context, float tickDelta, CallbackInfo ci) {
		DiceOverlay.render(context);
	}
}
