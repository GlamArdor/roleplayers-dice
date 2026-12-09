package com.glamardor.roleplayersdice.mixin;

import com.glamardor.roleplayersdice.roll.RollDirector;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets the click that throws the die be only that.
 *
 * <p>Taken this early – before the game has turned the button into a key binding – because by the
 * time anything downstream sees it, the swing has already been queued and the block already hit.
 *
 * <p>Only the press is swallowed, never the release. A player who was mining when the die appeared
 * has a button already down, and eating their release would leave the game convinced it is still
 * held: the pick would keep swinging at nothing until they clicked again.
 */
@Mixin(MouseHandler.class)
public class MouseMixin {

	@Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
	private void roleplayersdice$throwDie(long window, MouseButtonInfo button, int action, CallbackInfo ci) {
		if (button.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.getWindow() == null || window != client.getWindow().handle()) {
			return;
		}
		RollDirector.noticeMouse();
		// A menu, the chat box, an inventory: the cursor is free and the click belongs to whatever
		// it is pointing at, not to the die behind it.
		if (client.gui.screen() != null) {
			return;
		}
		if (action == InputConstants.RELEASE) {
			// Never swallowed, only noticed: a player who was mining when the die appeared has a
			// button already down, and eating their release would leave the pick swinging at nothing.
			RollDirector.pointer(false);
			return;
		}
		if (action != InputConstants.PRESS || !RollDirector.isShowing()) {
			return;
		}
		if (RollDirector.pointer(true)) {
			ci.cancel();
		}
	}
}
