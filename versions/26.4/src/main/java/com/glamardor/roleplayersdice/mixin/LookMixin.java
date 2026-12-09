package com.glamardor.roleplayersdice.mixin;

import com.glamardor.roleplayersdice.roll.DiceGrab;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Takes the mouse off the camera while a die is being held.
 *
 * <p>This is the one seam where the pointer's movement is still the pointer's movement: the game
 * hands it here to be turned into a heading, and cancelling it means the view does not move at all.
 * Which is the point – a player dragging a die should look, to everyone else on the server, like a
 * player standing still, not like one having a fit.
 *
 * <p>The arguments are the movement itself, in the units the game uses before multiplying them by
 * fifteen hundredths of a degree, so the drag is read at exactly the sensitivity the player set.
 */
@Mixin(Entity.class)
public class LookMixin {

	@Inject(method = "turn(DD)V", at = @At("HEAD"), cancellable = true)
	private void roleplayersdice$dragInstead(double lookX, double lookY, CallbackInfo ci) {
		if ((Object) this != Minecraft.getInstance().player) {
			return;
		}
		if (DiceGrab.steer(lookX, lookY)) {
			ci.cancel();
		}
	}
}
