package com.glamardor.roleplayersdice.gui;

import com.glamardor.roleplayersdice.config.ConfigScreenMarker;
import com.glamardor.roleplayersdice.roll.RollDirector;
import net.minecraft.client.MinecraftClient;

/**
 * Keeps a die going behind the settings while they are open.
 *
 * <p>Every setting on that screen is about how a die looks or how long it takes, so the screen
 * throws one, over and over, for as long as somebody is standing in it. Slide the size, the die
 * changes size; slide the spin, the next throw is longer.
 *
 * <p>The die throws itself here rather than waiting to be clicked, because inside a menu the click
 * belongs to whatever widget is under the cursor. Both settings screens share this, and neither
 * owns it: it runs off the client tick and looks only at which screen is open.
 */
public final class PreviewLoop {

	/** How long after one preview die leaves before the next arrives. */
	private static final long GAP_MILLIS = 1100L;

	private static boolean running = true;
	private static long nextAt;

	private PreviewLoop() {
	}

	public static boolean isRunning() {
		return running;
	}

	public static void setRunning(boolean value) {
		running = value;
		nextAt = 0L;
	}

	/** Throws one now, whatever the loop was about to do. */
	public static void throwNow() {
		nextAt = 0L;
		RollDirector.demo();
	}

	public static void tick(MinecraftClient client) {
		if (!running || !ConfigScreenMarker.isOurs(client.currentScreen)) {
			nextAt = 0L;
			return;
		}
		// The die is drawn by the HUD, and there is no HUD at the title screen.
		if (client.world == null || client.player == null) {
			return;
		}
		if (RollDirector.isShowing()) {
			nextAt = 0L;
			return;
		}
		long now = System.currentTimeMillis();
		if (nextAt == 0L) {
			nextAt = now + GAP_MILLIS;
			return;
		}
		if (now >= nextAt) {
			nextAt = 0L;
			RollDirector.demo();
		}
	}
}
