package com.glamardor.roleplayersdice.mixin;

import com.glamardor.roleplayersdice.roll.RollDirector;
import net.minecraft.client.Mouse;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets the click that throws the die be only that.
 *
 * <p>Taken this early — before the game has turned the button into a key binding — because by the
 * time anything downstream sees it, the swing has already been queued and the block already hit.
 *
 * <p>Only the press is swallowed, never the release. A player who was mining when the die appeared
 * has a button already down, and eating their release would leave the game convinced it is still
 * held: the pick would keep swinging at nothing until they clicked again.
 */
@Mixin(Mouse.class)
public class MouseMixin {

	/**
	 * Optional, because this method's arguments changed at 1.21.9: the button and its modifiers are
	 * one object there instead of two ints. Where this cannot apply, the attack key is watched from
	 * the client tick instead — the die can still be thrown with a click, the click simply also
	 * reaches the world behind it.
	 */
	@Inject(method = "onMouseButton(JIII)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void roleplayersdice$throwDie(long window, int button, int action, int mods, CallbackInfo ci) {
		if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			return;
		}
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.getWindow() == null || window != client.getWindow().getHandle()) {
			return;
		}
		RollDirector.noticeMouse();
		// A menu, the chat box, an inventory: the cursor is free and the click belongs to whatever
		// it is pointing at, not to the die behind it.
		if (client.currentScreen != null) {
			return;
		}
		if (action == GLFW.GLFW_RELEASE) {
			// Never swallowed, only noticed: a player who was mining when the die appeared has a
			// button already down, and eating their release would leave the pick swinging at nothing.
			RollDirector.pointer(false);
			return;
		}
		if (action != GLFW.GLFW_PRESS || !RollDirector.isShowing()) {
			return;
		}
		if (RollDirector.pointer(true)) {
			ci.cancel();
		}
	}
}
