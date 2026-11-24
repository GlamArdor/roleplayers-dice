package com.glamardor.roleplayersdice.render;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Numbers, drawn as strokes rather than typed.
 *
 * <p>The game's own text renderer can only draw at the size it was built at – scaling it means the
 * matrix stack, and that is the one part of the drawing API whose very type changed inside the
 * version range this jar covers. Since the numbers are the thing the whole animation exists to
 * show, and they have to be big, they are drawn as line work instead: the same rasteriser the die
 * uses, at whatever size the moment calls for, engraved rather than printed.
 *
 * <p>Every glyph is defined in a box one unit tall and {@link #ADVANCE} wide, y up. Nothing here
 * knows about the screen: each point is handed to a {@link Surface}, which decides where it lands.
 * That is what lets the same glyphs be engraved into the plane of a turning face – the surface is
 * the face, so the number leans, foreshortens and disappears round the edge exactly as the face
 * does, and can no more spill over onto a neighbouring face than the face itself can.
 */
public final class Digits {

	/** Width of one glyph box, as a fraction of its height. */
	private static final float WIDTH = 0.62f;
	/** Glyph box plus the gap after it. */
	private static final float ADVANCE = 0.76f;
	/** Corners of a stroke join, as a fraction of its thickness. */
	private static final int JOIN_SEGMENTS = 8;

	/** One quad, reused: a numeral is a few hundred of them and none of them outlives the call. */
	private static final float[] QUAD_X = new float[4];
	private static final float[] QUAD_Y = new float[4];

	private Digits() {
	}

	/**
	 * Where a point of the drawing goes.
	 *
	 * <p>Coordinates are in glyph units: one unit is the cap height, the middle of the text is at
	 * the origin, y up.
	 */
	public interface Surface {
		/** Writes the screen position of {@code (u, v)} into {@code out}. */
		void map(float u, float v, float[] out);
	}

	/** @return how wide {@code text} is, in glyph units. */
	public static float width(String text) {
		if (text.isEmpty()) {
			return 0.0f;
		}
		return text.length() * ADVANCE - (ADVANCE - WIDTH);
	}

	/** @return how wide {@code text} would be drawn at this height, in pixels. */
	public static float width(String text, float height) {
		return width(text) * height;
	}

	// ── Flat, on the screen ──────────────────────────────────────────────────

	/** Draws a number centred on a point of the screen, upright. */
	public static void drawCentered(GuiGraphicsExtractor context, String text, float centerX, float centerY,
			float height, int argb) {
		draw(context, text, flat(centerX, centerY, height), 0.135f, argb);
	}

	/** Draws a number on the screen with a dark outline behind it. */
	public static void drawCenteredOutlined(GuiGraphicsExtractor context, String text, float centerX,
			float centerY, float height, int argb, int outline) {
		Surface surface = flat(centerX, centerY, height);
		draw(context, text, surface, 0.28f, outline);
		draw(context, text, surface, 0.135f, argb);
	}

	/** A surface that is simply the screen: upright, centred, at a fixed height in pixels. */
	public static Surface flat(float centerX, float centerY, float height) {
		return (u, v, out) -> {
			out[0] = centerX + u * height;
			out[1] = centerY - v * height;
		};
	}

	// ── Anywhere ─────────────────────────────────────────────────────────────

	/**
	 * Draws a number onto a surface.
	 *
	 * @param thickness stroke width, in glyph units, so it foreshortens with everything else
	 */
	public static void draw(GuiGraphicsExtractor context, String text, Surface surface, float thickness,
			int argb) {
		if ((argb >>> 24) == 0 || text.isEmpty()) {
			return;
		}
		float pen = -width(text) * 0.5f;
		float[] a = new float[2];
		float[] b = new float[2];
		float[] c = new float[2];
		float[] d = new float[2];
		float[] xs = new float[JOIN_SEGMENTS];
		float[] ys = new float[JOIN_SEGMENTS];
		for (int i = 0; i < text.length(); i++) {
			for (float[][] stroke : strokes(text.charAt(i))) {
				drawStroke(context, stroke, pen, thickness, argb, surface, a, b, c, d, xs, ys);
			}
			pen += ADVANCE;
		}
	}

	/**
	 * The bar under a 6 or a 9, as every real die has.
	 *
	 * <p>Without it the two numbers are the same number, and on a die that has spent two seconds
	 * turning there is nothing else left to tell them apart by.
	 */
	public static boolean needsUnderline(String text) {
		return text.equals("6") || text.equals("9");
	}

	public static void underline(GuiGraphicsExtractor context, String text, Surface surface, float thickness,
			int argb) {
		float half = width(text) * 0.36f;
		float bottom = -0.60f;
		float[][] bar = {{-half, bottom + 0.5f}, {half, bottom + 0.5f}};
		float[] a = new float[2];
		float[] b = new float[2];
		float[] c = new float[2];
		float[] d = new float[2];
		float[] xs = new float[JOIN_SEGMENTS];
		float[] ys = new float[JOIN_SEGMENTS];
		drawStroke(context, bar, 0.0f, thickness, argb, surface, a, b, c, d, xs, ys);
	}

	private static void drawStroke(GuiGraphicsExtractor context, float[][] points, float pen, float thickness,
			int argb, Surface surface, float[] a, float[] b, float[] c, float[] d,
			float[] xs, float[] ys) {
		float half = thickness * 0.5f;
		for (int i = 0; i + 1 < points.length; i++) {
			float x0 = pen + points[i][0];
			float y0 = points[i][1] - 0.5f;
			float x1 = pen + points[i + 1][0];
			float y1 = points[i + 1][1] - 0.5f;
			float dx = x1 - x0;
			float dy = y1 - y0;
			float length = (float) Math.sqrt(dx * dx + dy * dy);
			if (length < 1.0e-5f) {
				continue;
			}
			// The stroke is given its width here, in glyph space, so the surface can lean it.
			float nx = -dy / length * half;
			float ny = dx / length * half;
			surface.map(x0 + nx, y0 + ny, a);
			surface.map(x1 + nx, y1 + ny, b);
			surface.map(x1 - nx, y1 - ny, c);
			surface.map(x0 - nx, y0 - ny, d);
			QUAD_X[0] = a[0];
			QUAD_X[1] = b[0];
			QUAD_X[2] = c[0];
			QUAD_X[3] = d[0];
			QUAD_Y[0] = a[1];
			QUAD_Y[1] = b[1];
			QUAD_Y[2] = c[1];
			QUAD_Y[3] = d[1];
			Raster.polygon(context, QUAD_X, QUAD_Y, 4, argb);
		}
		// Round the joins off, or every corner of every glyph has a notch in it.
		for (float[] point : points) {
			float cx = pen + point[0];
			float cy = point[1] - 0.5f;
			for (int i = 0; i < JOIN_SEGMENTS; i++) {
				double angle = 2.0 * Math.PI * i / JOIN_SEGMENTS;
				surface.map(cx + (float) Math.cos(angle) * half, cy + (float) Math.sin(angle) * half, a);
				xs[i] = a[0];
				ys[i] = a[1];
			}
			Raster.polygon(context, xs, ys, JOIN_SEGMENTS, argb);
		}
	}

	// ── The glyphs ───────────────────────────────────────────────────────────

	private static List<float[][]> strokes(char glyph) {
		return switch (glyph) {
			case '0' -> List.<float[][]>of(ellipse(0.31f, 0.5f, 0.26f, 0.46f));
			case '1' -> List.<float[][]>of(
					path(0.10f, 0.76f, 0.31f, 1.0f),
					path(0.31f, 1.0f, 0.31f, 0.0f),
					path(0.10f, 0.0f, 0.52f, 0.0f));
			case '2' -> List.<float[][]>of(
					arc(0.31f, 0.72f, 0.25f, 0.26f, 195.0f, -20.0f),
					path(0.55f, 0.62f, 0.06f, 0.03f),
					path(0.06f, 0.03f, 0.58f, 0.03f));
			case '3' -> List.<float[][]>of(
					arc(0.30f, 0.75f, 0.24f, 0.24f, 170.0f, -70.0f),
					arc(0.30f, 0.27f, 0.27f, 0.27f, 75.0f, -195.0f));
			case '4' -> List.<float[][]>of(
					path(0.46f, 1.0f, 0.04f, 0.30f, 0.58f, 0.30f),
					path(0.46f, 1.0f, 0.46f, 0.0f));
			case '5' -> List.<float[][]>of(
					path(0.53f, 0.98f, 0.14f, 0.98f, 0.14f, 0.56f),
					arc(0.31f, 0.30f, 0.27f, 0.30f, 100.0f, -155.0f));
			case '6' -> List.<float[][]>of(
					arc(0.31f, 0.60f, 0.25f, 0.38f, 55.0f, 200.0f),
					ellipse(0.31f, 0.28f, 0.26f, 0.27f));
			case '7' -> List.<float[][]>of(path(0.05f, 1.0f, 0.56f, 1.0f, 0.20f, 0.0f));
			case '8' -> List.<float[][]>of(
					ellipse(0.31f, 0.75f, 0.23f, 0.24f),
					ellipse(0.31f, 0.26f, 0.27f, 0.26f));
			case '9' -> List.<float[][]>of(
					mirrored(arc(0.31f, 0.60f, 0.25f, 0.38f, 55.0f, 200.0f)),
					mirrored(ellipse(0.31f, 0.28f, 0.26f, 0.27f)));
			case '-' -> List.<float[][]>of(path(0.08f, 0.46f, 0.54f, 0.46f));
			case '+' -> List.<float[][]>of(path(0.08f, 0.46f, 0.54f, 0.46f), path(0.31f, 0.23f, 0.31f, 0.69f));
			case '/' -> List.<float[][]>of(path(0.08f, 0.0f, 0.54f, 1.0f));
			case '?' -> List.<float[][]>of(
					arc(0.31f, 0.75f, 0.24f, 0.22f, 190.0f, -30.0f),
					path(0.50f, 0.66f, 0.31f, 0.40f, 0.31f, 0.26f),
					path(0.31f, 0.06f, 0.31f, 0.02f));
			default -> List.of();
		};
	}

	/** A polyline through the pairs given. */
	private static float[][] path(float... coordinates) {
		float[][] points = new float[coordinates.length / 2][2];
		for (int i = 0; i < points.length; i++) {
			points[i][0] = coordinates[i * 2];
			points[i][1] = coordinates[i * 2 + 1];
		}
		return points;
	}

	private static float[][] ellipse(float centerX, float centerY, float radiusX, float radiusY) {
		return arc(centerX, centerY, radiusX, radiusY, 0.0f, 360.0f);
	}

	/** Angles in degrees, zero to the right, counting anticlockwise. */
	private static float[][] arc(float centerX, float centerY, float radiusX, float radiusY,
			float fromDegrees, float toDegrees) {
		float sweep = Math.abs(toDegrees - fromDegrees);
		int steps = Math.max(4, Math.round(sweep / 18.0f));
		List<float[]> points = new ArrayList<>(steps + 1);
		for (int i = 0; i <= steps; i++) {
			float degrees = fromDegrees + (toDegrees - fromDegrees) * i / steps;
			double radians = Math.toRadians(degrees);
			points.add(new float[]{
					centerX + (float) Math.cos(radians) * radiusX,
					centerY + (float) Math.sin(radians) * radiusY});
		}
		return points.toArray(new float[0][]);
	}

	/** The same stroke turned half a turn inside its box – how a nine is a six. */
	private static float[][] mirrored(float[][] points) {
		float[][] turned = new float[points.length][2];
		for (int i = 0; i < points.length; i++) {
			turned[i][0] = WIDTH - points[i][0];
			turned[i][1] = 1.0f - points[i][1];
		}
		return turned;
	}
}
