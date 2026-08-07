package com.glamardor.roleplayersdice.roll;

import com.glamardor.roleplayersdice.config.DiceConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

/**
 * Takes the die away the moment its owner is hit.
 *
 * <p>A die sits in the middle of the screen with the world dimmed behind it, which is exactly the
 * cover somebody would want for walking up and stabbing you. So the animation loses: one point of
 * health lost and it is gone, with the roll printed to the chat where it would have gone anyway.
 *
 * <p>Watched from the client tick rather than through a damage event, because the client is only
 * ever told the result – health went down – and that is enough. It also catches the cases a damage
 * event would miss: drowning, burning, falling, poison.
 */
public final class DamageWatch {

	private static float lastHealth = Float.NaN;

	private DamageWatch() {
	}

	public static void tick(MinecraftClient client) {
		ClientPlayerEntity player = client.player;
		if (player == null) {
			lastHealth = Float.NaN;
			return;
		}
		float health = player.getHealth();
		float previous = lastHealth;
		lastHealth = health;
		if (Float.isNaN(previous) || health >= previous) {
			return;
		}
		if (DiceConfig.get().dismissOnDamage) {
			RollDirector.dismiss();
		}
	}

	/** Forgets the last reading, so respawning or changing worlds is not mistaken for a wound. */
	public static void reset() {
		lastHealth = Float.NaN;
	}
}
