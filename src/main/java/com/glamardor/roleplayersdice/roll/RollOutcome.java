package com.glamardor.roleplayersdice.roll;

import com.glamardor.roleplayersdice.config.DiceConfig;

/**
 * What the number means, in the four words a table actually says out loud.
 *
 * <p>The server rolls the die and prints a number; whether that number is a triumph or a disaster
 * is a reading of it, and the reading belongs to the client because nothing else knows what the
 * player was rolling for. The thresholds are settings rather than constants for the same reason:
 * one server treats a d100 under fifty as a failure, another wants a third of the range, and both
 * are right about their own table.
 */
public enum RollOutcome {
	CRITICAL_FAILURE("critical_failure", 0xFFE0483C),
	FAILURE("failure", 0xFFC98A62),
	SUCCESS("success", 0xFF6FC66F),
	CRITICAL_SUCCESS("critical_success", 0xFFF2C13D);

	private final String key;
	private final int defaultColor;

	RollOutcome(String key, int defaultColor) {
		this.key = key;
		this.defaultColor = defaultColor;
	}

	public String key() {
		return key;
	}

	public String translationKey() {
		return "roleplayersdice.outcome." + key;
	}

	public int defaultColor() {
		return defaultColor;
	}

	public boolean isCritical() {
		return this == CRITICAL_FAILURE || this == CRITICAL_SUCCESS;
	}

	/**
	 * Reads a result the way the settings say to read it.
	 *
	 * <p>The two critical rules are checked first and in that order, because a one on a d1 — which
	 * the server does print, and the screenshot this was written against has one — is the whole
	 * range and a triumph, not a fumble.
	 *
	 * <p>A roll above its own maximum is not impossible either: servers add bonuses to the number
	 * after rolling it, so 10659 out of 10000 is a thing that happens, and it can only ever mean
	 * the best possible reading.
	 */
	public static RollOutcome of(int roll, int max, DiceConfig config) {
		if (max <= 0) {
			return roll > 0 ? SUCCESS : FAILURE;
		}
		if (roll >= criticalSuccessFrom(max, config)) {
			return CRITICAL_SUCCESS;
		}
		if (config.criticalFailureUpTo > 0 && roll <= config.criticalFailureUpTo) {
			return CRITICAL_FAILURE;
		}
		// Held as a percentage so that one setting fits a d6, a d20 and a d100 alike.
		return roll * 100L >= (long) max * config.successFromPercent ? SUCCESS : FAILURE;
	}

	private static int criticalSuccessFrom(int max, DiceConfig config) {
		int threshold = (int) Math.ceil(max * config.criticalSuccessFromPercent / 100.0);
		// A percentage that rounds down to nothing would turn every roll into a triumph.
		return Math.max(1, Math.min(max, threshold));
	}
}
