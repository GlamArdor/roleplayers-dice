package com.glamardor.roleplayersdice.render;

import com.glamardor.roleplayersdice.config.DiceShape;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The dots on a six sided die.
 *
 * <p>An ordinary die does not have numerals on it, and a d6 that does looks like a prop from a board
 * game rather than a die. Drawn the same way the numerals are – in the plane of the face, through a
 * {@link Digits.Surface} – so they lean and foreshorten with it.
 *
 * <p>Coordinates here are in half-faces: the centre of the face is the origin and its edges are at
 * ±1, which is what makes the classic three-by-three arrangement fall out as ±{@link #OFFSET}.
 */
public final class Pips {

	/** How far from the middle the outer pips sit, as a fraction of half the face. */
	private static final float OFFSET = 0.52f;
	/** Radius of one pip, same units. */
	private static final float RADIUS = 0.17f;
	private static final int SEGMENTS = 14;

	private Pips() {
	}

	/** @return true when this face should carry pips rather than a numeral */
	public static boolean carries(DiceShape shape, boolean enabled, int value) {
		return enabled && shape == DiceShape.D6 && value >= 1 && value <= 6;
	}

	/**
	 * The arrangement for each number, as an ordinary die has them: odd numbers keep the middle,
	 * even numbers are all corners, and six is two columns of three.
	 */
	private static float[][] spots(int value) {
		return switch (value) {
			case 1 -> new float[][]{{0.0f, 0.0f}};
			case 2 -> new float[][]{{-OFFSET, OFFSET}, {OFFSET, -OFFSET}};
			case 3 -> new float[][]{{-OFFSET, OFFSET}, {0.0f, 0.0f}, {OFFSET, -OFFSET}};
			case 4 -> new float[][]{
					{-OFFSET, OFFSET}, {OFFSET, OFFSET}, {-OFFSET, -OFFSET}, {OFFSET, -OFFSET}};
			case 5 -> new float[][]{
					{-OFFSET, OFFSET}, {OFFSET, OFFSET}, {0.0f, 0.0f},
					{-OFFSET, -OFFSET}, {OFFSET, -OFFSET}};
			case 6 -> new float[][]{
					{-OFFSET, OFFSET}, {OFFSET, OFFSET},
					{-OFFSET, 0.0f}, {OFFSET, 0.0f},
					{-OFFSET, -OFFSET}, {OFFSET, -OFFSET}};
			default -> new float[0][];
		};
	}

	/**
	 * @param surface maps half-face coordinates onto the screen
	 * @param scale   multiplies the pips, for the halo drawn behind a winning face
	 */
	public static void draw(GuiGraphicsExtractor context, int value, Digits.Surface surface, float scale,
			int argb) {
		if ((argb >>> 24) == 0) {
			return;
		}
		float[] point = new float[2];
		float[] xs = new float[SEGMENTS];
		float[] ys = new float[SEGMENTS];
		for (float[] spot : spots(value)) {
			for (int i = 0; i < SEGMENTS; i++) {
				double angle = 2.0 * Math.PI * i / SEGMENTS;
				surface.map(
						spot[0] + (float) Math.cos(angle) * RADIUS * scale,
						spot[1] + (float) Math.sin(angle) * RADIUS * scale,
						point);
				xs[i] = point[0];
				ys[i] = point[1];
			}
			Raster.polygon(context, xs, ys, SEGMENTS, argb);
		}
	}
}
