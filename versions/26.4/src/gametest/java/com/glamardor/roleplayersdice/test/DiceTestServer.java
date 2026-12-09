package com.glamardor.roleplayersdice.test;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * A stand-in for a roleplay server's /dice: answers "/dice 20 Stealth" with
 * "Name Stealth [13 из 20]", the number being whatever the test asked for.
 */
public final class DiceTestServer implements ModInitializer {
	static volatile int next = 13;

	@Override
	public void onInitialize() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
				dispatcher.register(Commands.literal("dice")
						.executes(c -> roll(c.getSource(), "20"))
						.then(Commands.argument("args", net.minecraft.commands.arguments.StringArgument.greedyString())
								.executes(c -> roll(c.getSource(), StringArgumentType.getString(c, "args"))))));
	}

	private static int roll(CommandSourceStack source, String args) {
		String[] parts = args.trim().split("\\s+", 2);
		int max = Integer.parseInt(parts[0].replaceAll("\\D", ""));
		String flavor = parts.length > 1 ? " " + parts[1] : "";
		ServerPlayer player = source.getPlayer();
		String name = player != null ? player.getName().getString() : "Server";
		source.getServer().getPlayerList().broadcastSystemMessage(
				Component.literal(name + flavor + " [" + next + " из " + max + "]"), false);
		return 1;
	}
}
