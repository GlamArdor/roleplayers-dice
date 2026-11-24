package com.glamardor.roleplayersdice.config;

/**
 * Which solid gets thrown.
 *
 * <p>{@link #AUTO} picks the die a table would have reached for: a d20 message gets the twenty
 * sided one, a d6 message the cube. Anything with no matching solid – the d100s and the d10000s
 * servers like – is thrown as a d20, which is the die the whole look is borrowed from.
 */
public enum DiceShape {
	AUTO(0),
	D4(4),
	D6(6),
	D8(8),
	D12(12),
	D20(20);

	private final int faces;

	DiceShape(int faces) {
		this.faces = faces;
	}

	public int faces() {
		return faces;
	}

	public String translationKey() {
		return "roleplayersdice.value.shape." + name().toLowerCase(java.util.Locale.ROOT);
	}

	/** The solid actually thrown for a roll out of {@code max}. */
	public DiceShape resolve(int max) {
		if (this != AUTO) {
			return this;
		}
		return switch (max) {
			case 4 -> D4;
			case 6 -> D6;
			case 8 -> D8;
			case 12 -> D12;
			default -> D20;
		};
	}
}
