package com.glamardor.roleplayersdice;

import com.glamardor.roleplayersdice.config.DiceConfig;
import com.glamardor.roleplayersdice.gui.ConfigScreenFactory;
import com.glamardor.roleplayersdice.gui.LivePreview;
import com.glamardor.roleplayersdice.gui.PreviewLoop;
import com.glamardor.roleplayersdice.roll.ChatInterceptor;
import com.glamardor.roleplayersdice.roll.DamageWatch;
import com.glamardor.roleplayersdice.roll.DiceRoll;
import com.glamardor.roleplayersdice.roll.PendingCommands;
import com.glamardor.roleplayersdice.roll.RollDirector;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

/** Wires the mod up. Everything it does is client side; the server is never told it exists. */
public class RoleplayersDiceClient implements ClientModInitializer {

	private static KeyBinding settingsKey;

	@Override
	public void onInitializeClient() {
		DiceConfig.load();
		ChatInterceptor.register();

		settingsKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.roleplayersdice.settings",
				InputUtil.Type.KEYSYM,
				GLFW.GLFW_KEY_UNKNOWN,
				"key.categories.roleplayersdice"));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			// The animation is driven by the clock, not by ticks, but a tick is what keeps it moving
			// when the game is not drawing – and what closes out a roll left over from last frame.
			RollDirector.advance(RollDirector.now());
			DamageWatch.tick(client);
			LivePreview.tick(client);
			PreviewLoop.tick(client);
			// The way a die gets thrown where the mouse hook could not apply. Harmless where it did:
			// a swallowed click never reaches the key binding in the first place.
			if (RollDirector.isShowing() && client.currentScreen == null) {
				if (client.options.attackKey.wasPressed()) {
					RollDirector.clickFromKeyBinding();
				}
				// And the release, which no key binding reports: without this a die held down on a
				// version where the mouse hook could not apply would never be let go of.
				// Only where the hook is dead: where it is live it swallows the press, so the key reads
				// as released the whole time and this would drop the die the instant it was picked up.
				if (!RollDirector.mouseHooked() && !client.options.attackKey.isPressed()) {
					RollDirector.pointer(false);
				}
			}
			while (settingsKey.wasPressed()) {
				client.setScreen(ConfigScreenFactory.create(client.currentScreen));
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
				.then(literal("other")
						.then(argument("roll", IntegerArgumentType.integer())
								.then(argument("outOf", IntegerArgumentType.integer(1))
										.then(argument("name", StringArgumentType.greedyString())
												.executes(context -> {
													RollDirector.rehearse(
															IntegerArgumentType.getInteger(context, "roll"),
															IntegerArgumentType.getInteger(context, "outOf"),
															StringArgumentType.getString(context, "name"));
													return 1;
												})))))
				.then(literal("on").executes(context -> setEnabled(context.getSource(), true)))
				.then(literal("off").executes(context -> setEnabled(context.getSource(), false)))
				.then(literal("test")
						.then(argument("roll", IntegerArgumentType.integer())
								.then(argument("outOf", IntegerArgumentType.integer(1))
										.executes(context -> test(context.getSource(),
												IntegerArgumentType.getInteger(context, "roll"),
												IntegerArgumentType.getInteger(context, "outOf"),
												""))
										.then(argument("about", StringArgumentType.greedyString())
												.executes(context -> test(context.getSource(),
														IntegerArgumentType.getInteger(context, "roll"),
														IntegerArgumentType.getInteger(context, "outOf"),
														StringArgumentType.getString(context, "about")))))));
	}

	private static int openSettings(FabricClientCommandSource source) {
		MinecraftClient client = source.getClient();
		// Straight from a command, the chat screen is still open; the settings have to wait for it
		// to close or they will be closed with it.
		client.execute(() -> client.setScreen(ConfigScreenFactory.create(null)));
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
		source.sendFeedback(Text.translatable(enabled
				? "roleplayersdice.command.on"
				: "roleplayersdice.command.off"));
		return 1;
	}

	/** Throws a die with a number of your choosing, for setting the thing up without a server. */
	private static int test(FabricClientCommandSource source, int roll, int outOf, String about) {
		MinecraftClient client = MinecraftClient.getInstance();
		RollDirector.enqueue(DiceRoll.of(roll, outOf, RollDirector.playerName(), about, null, true,
				client.player == null ? null : client.player.getUuid()));
		return 1;
	}
}
