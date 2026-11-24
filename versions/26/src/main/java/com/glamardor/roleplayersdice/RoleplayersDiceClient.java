package com.glamardor.roleplayersdice;

import com.glamardor.roleplayersdice.config.DiceConfig;
import com.glamardor.roleplayersdice.gui.ConfigScreenFactory;
import com.glamardor.roleplayersdice.gui.LivePreview;
import com.glamardor.roleplayersdice.gui.PreviewLoop;
import com.glamardor.roleplayersdice.roll.ChatInterceptor;
import com.glamardor.roleplayersdice.roll.DamageWatch;
import com.glamardor.roleplayersdice.roll.PendingCommands;
import com.glamardor.roleplayersdice.roll.RollDirector;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/** Wires the mod up. Everything it does is client side; the server is never told it exists. */
public class RoleplayersDiceClient implements ClientModInitializer {

	private static KeyMapping settingsKey;

	@Override
	public void onInitializeClient() {
		DiceConfig.load();
		ChatInterceptor.register();

		settingsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.roleplayersdice.settings",
				InputConstants.Type.KEYBOARD,
				InputConstants.UNKNOWN.getValue(),
				KeyMapping.Category.register(Identifier.fromNamespaceAndPath(RoleplayersDice.MOD_ID, "main"))));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			// The animation is driven by the clock, not by ticks, but a tick is what keeps it moving
			// when the game is not drawing – and what closes out a roll left over from last frame.
			RollDirector.advance(RollDirector.now());
			DamageWatch.tick(client);
			LivePreview.tick(client);
			PreviewLoop.tick(client);
			// The way a die gets thrown where the mouse hook could not apply. Harmless where it did:
			// a swallowed click never reaches the key binding in the first place.
			if (RollDirector.isShowing() && client.gui.screen() == null) {
				if (client.options.keyAttack.consumeClick()) {
					RollDirector.clickFromKeyBinding();
				}
				// And the release, which no key binding reports: without this a die held down on a
				// version where the mouse hook could not apply would never be let go of.
				// Only where the hook is dead: where it is live it swallows the press, so the key reads
				// as released the whole time and this would drop the die the instant it was picked up.
				if (!RollDirector.mouseHooked() && !client.options.keyAttack.isDown()) {
					RollDirector.pointer(false);
				}
			}
			while (settingsKey.consumeClick()) {
				client.gui.setScreen(ConfigScreenFactory.create(client.gui.screen()));
			}
		});

		// A held chat line must not survive the server that sent it.
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			PendingCommands.clear();
			DamageWatch.reset();
			RollDirector.flush();
		});

		// Two names for the same tree: the short one is what anybody will actually type, the long one
		// is the mod's own name and therefore the one people guess at.
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
			dispatcher.register(commands("rpdice"));
			dispatcher.register(commands("roleplayersdice"));
		});
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> commands(String name) {
		return literal(name)
				.executes(context -> openSettings(context.getSource()))
				.then(literal("settings").executes(context -> openSettings(context.getSource())))
				.then(literal("demo").executes(context -> {
					RollDirector.demo();
					return 1;
				}))
				.then(literal("on").executes(context -> setEnabled(context.getSource(), true)))
				.then(literal("off").executes(context -> setEnabled(context.getSource(), false)));
	}

	private static int openSettings(FabricClientCommandSource source) {
		Minecraft client = source.getClient();
		// Straight from a command, the chat screen is still open; the settings have to wait for it
		// to close or they will be closed with it.
		client.execute(() -> client.gui.setScreen(ConfigScreenFactory.create(null)));
		return 1;
	}

	private static int setEnabled(FabricClientCommandSource source, boolean enabled) {
		DiceConfig config = DiceConfig.get();
		config.enabled = enabled;
		DiceConfig.save();
		if (!enabled) {
			// Anything already held goes to the chat now rather than never.
			RollDirector.flush();
		}
		source.sendFeedback(Component.translatable(enabled
				? "roleplayersdice.command.on"
				: "roleplayersdice.command.off"));
		return 1;
	}
}
