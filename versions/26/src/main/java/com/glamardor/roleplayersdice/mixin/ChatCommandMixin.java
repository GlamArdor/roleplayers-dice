package com.glamardor.roleplayersdice.mixin;

import com.glamardor.roleplayersdice.roll.PendingCommands;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Notices the roll command going out.
 *
 * <p>Watched here rather than registered as a client command on purpose. A client-side
 * {@code /dice} would take the name away from the server: its own arguments, its own completions
 * and its own permission checks would all stop working, and every server spells the command
 * differently. Here the command is untouched – it is sent exactly as typed, and the mod merely
 * knows that it was.
 */
@Mixin(ClientPacketListener.class)
public class ChatCommandMixin {

	/** The command arrives without its slash. */
	@Inject(method = "sendCommand", at = @At("HEAD"))
	private void roleplayersdice$noteCommand(String command, CallbackInfo ci) {
		PendingCommands.note(command);
	}
}
