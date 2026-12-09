package com.glamardor.roleplayersdice.roll;

import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import net.minecraft.network.chat.Component;

/**
 * One result on its way to the screen.
 *
 * @param roll    the number the server rolled
 * @param max     the size of the die it printed beside it
 * @param roller  who threw it, as the server named them – may be blank
 * @param flavor  what the roll was for, taken from the command that asked for it – may be blank
 * @param message the chat line being held back, or {@code null} when it was let through as usual
 * @param own     whether this is the player's own roll rather than somebody else's
 * @param demo    a die thrown by the settings screen, which throws itself and answers to nothing
 * @param player  who threw it, as the game knows them – null when the line carried no tag to say
 */
public record DiceRoll(int roll, int max, String roller, String flavor, @Nullable Component message,
		boolean own, boolean demo, @Nullable UUID player) {

	public static DiceRoll of(int roll, int max, String roller, String flavor, @Nullable Component message,
			boolean own, @Nullable UUID player) {
		return new DiceRoll(roll, max, roller, flavor, message, own, false, player);
	}

	/**
	 * A die for the settings screen and the demo command.
	 *
	 * <p>Carries the player's own uuid, even though nothing was rolled: a preview whose colour is not
	 * the colour your dice actually come out is a preview of the wrong thing, and the colour is one
	 * of the settings it exists to show.
	 */
	public static DiceRoll preview(int roll, int max, String roller, String flavor,
			@Nullable UUID player) {
		return new DiceRoll(roll, max, roller, flavor, null, true, true, player);
	}

	/** Somebody else's roll, made up on the spot, so the compact corner can be seen without them. */
	public static DiceRoll rehearsal(int roll, int max, String roller, String flavor,
			@Nullable UUID player) {
		return new DiceRoll(roll, max, roller, flavor, null, false, false, player);
	}

	public boolean hasFlavor() {
		return flavor != null && !flavor.isBlank();
	}

	public boolean hasRoller() {
		return roller != null && !roller.isBlank();
	}
}
