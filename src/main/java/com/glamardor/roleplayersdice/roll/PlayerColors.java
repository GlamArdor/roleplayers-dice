package com.glamardor.roleplayersdice.roll;

import net.minecraft.util.math.MathHelper;

import java.util.UUID;

/**
 * The colour that belongs to a player.
 *
 * <p>The same function, bit for bit, as the one Voice Subtitles uses to colour who is speaking: both
 * halves of the uuid folded together, the result taken round the hue wheel, and saturation and
 * brightness held fixed. That is the whole point of copying it rather than inventing something
 * prettier – on a server where both mods are installed, the die somebody throws and the subtitles
 * they speak in come out the same colour, and after an evening of play that colour is that person.
 *
 * <p>Folding the halves matters on servers in offline mode, which hand out uuids in sequence: unfolded,
 * a whole village would be within a few degrees of the same hue.
 *
 * <p>Saturation is low and brightness full, so every colour that comes out of this is a pale one.
 * There it keeps subtitles legible against a night sky; here it keeps the die light enough for the
 * engraving on it to read as engraving.
 */
public final class PlayerColors {

	private static final float SATURATION = 0.45f;
	private static final float BRIGHTNESS = 1.0f;

	private PlayerColors() {
	}

	/** @return the player's colour, opaque */
	public static int of(UUID id) {
		long bits = id.getMostSignificantBits() ^ id.getLeastSignificantBits();
		bits ^= bits >>> 32;
		bits ^= bits >>> 16;
		float hue = Math.floorMod(bits, 360L) / 360.0f;
		return 0xFF000000 | (MathHelper.hsvToRgb(hue, SATURATION, BRIGHTNESS) & 0xFFFFFF);
	}
}
