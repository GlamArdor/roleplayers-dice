package com.glamardor.roleplayersdice.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Draws shapes out of rectangles.
 *
 * <p>Every other way of putting a polygon on screen – a texture, a vertex buffer, a render layer,
 * a matrix – has been rewritten at least twice between 1.20.5 and 1.21.8, and a mod that used one
 * of them would need a separate jar for each. {@code fill} has not changed since long before that
 * range began, so the die is rasterised here, by hand, and the result is a single jar that draws
 * identically everywhere.
 *
 * <p>It is a real rasteriser rather than a stack of rectangles: each row of the shape is sampled at
 * four heights, coverage per pixel is accumulated across those samples, and neighbouring pixels
 * that came out the same are emitted as one rectangle. That is what keeps the edges smooth – the
 * die turns, so every edge on it is a slope, and a slope drawn in whole pixels crawls.
 *
 * <p>Between {@link #begin} and {@link #flush} nothing is handed to the game at all: shapes are
 * composited into a buffer of this class's own, and only the finished picture is turned into
 * rectangles, merged in both directions. That matters more than it sounds. A rectangle is not free
 * on the other side – the gui renderer builds an object for each one and has to work out how they
 * overlap – and drawing the die shape by shape meant paying for every rectangle of every face, then
 * again for the edges over them, then again for each stroke of each numeral, and again for every
 * ring of the glow, most of which were covered up by the next thing drawn. Compositing first prices
 * the frame by what can be seen rather than by how it was built, which is a tenfold difference and
 * the whole reason the animation runs at frame rate.
 */
public final class Raster {

	/** Vertical samples per row. Four is where the stairstepping stops being visible. */
	private static final int SAMPLES = 4;

	/** Coverage is rounded to this many levels before neighbouring pixels are merged. */
	private static final int LEVELS = 64;

	/**
	 * How finely the finished picture is graded before equal pixels are merged into a rectangle.
	 *
	 * <p>Coarser means fewer rectangles and a cheaper frame; finer means smoother gradients. These
	 * are as coarse as they can be without the glow showing rings – a step of four in opacity is
	 * under two percent, which is below what can be seen against the world behind it.
	 */
	private static final int ALPHA_STEP = 2;
	private static final int COLOR_STEP = 6;

	/**
	 * How coarsely the glow is drawn: the side of one patch of even colour, in pixels.
	 *
	 * <p>A smooth ramp across a hundred pixels is the most expensive thing on screen – every shade
	 * of it is a ring and every ring is its own row of rectangles – and it is also the one thing on
	 * screen with no detail in it whatsoever. So it is drawn in patches. What that costs is a
	 * staircase four pixels deep along each ring; what it buys is four times fewer rectangles, and
	 * at a step of a hundredth in opacity there is nothing there to see a staircase in.
	 */
	private static final int GLOW_BLOCK = 4;

	/**
	 * The patch used out in the faint parts, and the opacity at which the fine one takes over.
	 *
	 * <p>Out there the ladder climbs in steps of one two-hundred-and-fiftieth and the rings are the
	 * widest circles on the screen, so they cost the most rectangles and show the least. Twice the
	 * patch out there is a third fewer rectangles for the glow and nothing at all to look at.
	 */
	private static final int GLOW_COARSE = 8;
	private static final int GLOW_FINE_FROM = 16;

	/**
	 * How many rows of the picture go between one anchor and the next.
	 *
	 * <p>Measured, not guessed. Anchoring every row costs more than it saves: each one starts a new
	 * layer, and placing an element walks the layers from the top down, so a die two hundred rows
	 * tall ends up walking two hundred layers for every rectangle in it. Four is where the two costs
	 * cross – a d20 goes from ten million comparisons a frame to half a million.
	 */
	private static final int ANCHOR_ROWS = 4;

	private static int clipWidth = 4096;
	private static int clipHeight = 4096;

	/** Where drawing is allowed to touch: the window, or the buffer while one is open. */
	private static int boundLeft;
	private static int boundTop;
	private static int boundRight = 4096;
	private static int boundBottom = 4096;

	/** Premultiplied argb, one int per pixel, kept between frames and grown as needed. */
	private static int[] buffer = new int[0];
	private static int[] keys = new int[0];
	private static int originX;
	private static int originY;
	private static int bufferWidth;
	private static int bufferHeight;
	private static boolean buffering;

	private static float[] coverage = new float[0];
	private static float[] crossings = new float[16];
	private static final float[] QUAD_X = new float[4];
	private static final float[] QUAD_Y = new float[4];

	private Raster() {
	}

	/** Anything outside the window is not worth rasterising, so the size is set once per frame. */
	public static void clip(int width, int height) {
		clipWidth = Math.max(1, width);
		clipHeight = Math.max(1, height);
		boundLeft = 0;
		boundTop = 0;
		boundRight = clipWidth;
		boundBottom = clipHeight;
	}

	// ── Compositing ──────────────────────────────────────────────────────────

	/**
	 * Starts collecting into a buffer over the given box, in window pixels.
	 *
	 * <p>Every call must be answered by {@link #flush} or {@link #discard}, or the next frame draws
	 * into a buffer nobody empties.
	 */
	public static void begin(int x, int y, int width, int height) {
		int left = Math.max(0, x);
		int top = Math.max(0, y);
		int right = Math.min(clipWidth, x + width);
		int bottom = Math.min(clipHeight, y + height);
		if (right <= left || bottom <= top) {
			buffering = false;
			return;
		}
		originX = left;
		originY = top;
		bufferWidth = right - left;
		bufferHeight = bottom - top;
		int count = bufferWidth * bufferHeight;
		if (buffer.length < count) {
			buffer = new int[count];
			keys = new int[count];
		}
		java.util.Arrays.fill(buffer, 0, count, 0);
		boundLeft = left;
		boundTop = top;
		boundRight = right;
		boundBottom = bottom;
		buffering = true;
	}

	/** Hands the collected picture to the game as as few rectangles as it can be said in. */
	public static void flush(GuiGraphicsExtractor context) {
		if (!buffering) {
			return;
		}
		buffering = false;
		boundLeft = 0;
		boundTop = 0;
		boundRight = clipWidth;
		boundBottom = clipHeight;

		int width = bufferWidth;
		int height = bufferHeight;
		int count = width * height;
		for (int i = 0; i < count; i++) {
			keys[i] = key(buffer[i]);
		}

		// Greedy rectangles: take the longest run of one colour, then take as many rows below it as
		// carry exactly the same run. Flat faces come out as a handful of blocks and only the graded
		// pixels along an edge are left costing one rectangle each.
		int anchored = -ANCHOR_ROWS;
		for (int y = 0; y < height; y++) {
			int row = y * width;
			int x = 0;
			while (x < width) {
				int color = keys[row + x];
				if (color == 0) {
					x++;
					continue;
				}
				if (y - anchored >= ANCHOR_ROWS) {
					anchor(context, y, width, height);
					anchored = y;
				}

				// Widest first, then as deep as that width will go. Trying it the other way about as
				// well – tallest first, then as broad as that goes – was measured and won nothing:
				// what is left after the merge is the graded pixels along an edge, and those are one
				// colour each whichever way they are read.
				int right = x + 1;
				while (right < width && keys[row + right] == color) {
					right++;
				}
				int bottom = y + 1;
				while (bottom < height && matches(bottom * width + x, right - x, color)) {
					bottom++;
				}
				for (int taken = y + 1; taken < bottom; taken++) {
					java.util.Arrays.fill(keys, taken * width + x, taken * width + right, 0);
				}
				context.fill(originX + x, originY + y, originX + right, originY + bottom, color);
				x = right;
			}
		}
	}

	/**
	 * An invisible rectangle laid across a row before the row is drawn.
	 *
	 * <p>It draws nothing – it is empty colour – and it exists for what the game does on the other
	 * side of {@code fill}. From 1.21.6 the gui keeps its elements in layers, and to place a new one
	 * it walks the elements already there until it finds one that overlaps. Rectangles that tile a
	 * picture never overlap, so every one of them walked past all the others, and a die drawn in
	 * four thousand of them cost ten million comparisons a frame. One empty rectangle across each
	 * row is something every rectangle of that row does overlap, so each of them is placed after a
	 * few comparisons instead of after all of them, and ten million becomes forty thousand.
	 *
	 * <p>Two rows deep so that consecutive rows' anchors overlap each other as well, and so cheap
	 * that on versions with no such bookkeeping – everything before 1.21.6 – it is one more empty
	 * quad per row of a die, which is nothing.
	 */
	private static void anchor(GuiGraphicsExtractor context, int y, int width, int height) {
		context.fill(originX, originY + y, originX + width,
				originY + Math.min(height, y + ANCHOR_ROWS + 1), 0);
	}

	/** Throws the buffer away undrawn, for when the frame is abandoned part way through. */
	public static void discard() {
		buffering = false;
		boundLeft = 0;
		boundTop = 0;
		boundRight = clipWidth;
		boundBottom = clipHeight;
	}

	private static boolean matches(int from, int length, int color) {
		for (int i = 0; i < length; i++) {
			if (keys[from + i] != color) {
				return false;
			}
		}
		return true;
	}

	/** One pixel of the buffer as the colour it will be asked for, or zero for nothing to draw. */
	private static int key(int premultiplied) {
		int alpha = premultiplied >>> 24;
		if (alpha == 0) {
			return 0;
		}
		int graded = grade(alpha, ALPHA_STEP);
		if (graded == 0) {
			return 0;
		}
		return (graded << 24)
				| (grade(straight((premultiplied >> 16) & 0xFF, alpha), COLOR_STEP) << 16)
				| (grade(straight((premultiplied >> 8) & 0xFF, alpha), COLOR_STEP) << 8)
				| grade(straight(premultiplied & 0xFF, alpha), COLOR_STEP);
	}

	/**
	 * Undoes the premultiplication, by multiplying.
	 *
	 * <p>Called three times for every pixel of the buffer, eighty thousand pixels a frame, and a
	 * division is worth twenty multiplications. The table is 255/alpha in sixteenths of a
	 * thousandth, which is exact enough that no pixel comes out even one step of grading different.
	 */
	private static final int[] RECIPROCAL = new int[256];

	static {
		for (int alpha = 1; alpha < 256; alpha++) {
			RECIPROCAL[alpha] = (255 * 65536 + alpha / 2) / alpha;
		}
	}

	private static int straight(int value, int alpha) {
		int out = (value * RECIPROCAL[alpha] + 32768) >> 16;
		return out > 255 ? 255 : out;
	}

	private static int grade(int value, int step) {
		int out = ((value + step / 2) / step) * step;
		return out > 255 ? 255 : out;
	}

	// ── Shapes ───────────────────────────────────────────────────────────────

	public static void polygon(GuiGraphicsExtractor context, float[] xs, float[] ys, int count, int argb) {
		int alpha = argb >>> 24;
		if (count < 3 || alpha == 0) {
			return;
		}

		float minY = Float.MAX_VALUE;
		float maxY = -Float.MAX_VALUE;
		float minX = Float.MAX_VALUE;
		float maxX = -Float.MAX_VALUE;
		for (int i = 0; i < count; i++) {
			minY = Math.min(minY, ys[i]);
			maxY = Math.max(maxY, ys[i]);
			minX = Math.min(minX, xs[i]);
			maxX = Math.max(maxX, xs[i]);
		}

		int rowStart = Math.max(boundTop, (int) Math.floor(minY));
		int rowEnd = Math.min(boundBottom, (int) Math.ceil(maxY));
		int columnStart = Math.max(boundLeft, (int) Math.floor(minX));
		int columnEnd = Math.min(boundRight, (int) Math.ceil(maxX) + 1);
		if (rowStart >= rowEnd || columnStart >= columnEnd) {
			return;
		}

		int columns = columnEnd - columnStart;
		if (coverage.length < columns) {
			coverage = new float[Math.max(columns, 256)];
		}
		if (crossings.length < count) {
			crossings = new float[count];
		}
		int rgb = argb & 0x00FFFFFF;

		for (int row = rowStart; row < rowEnd; row++) {
			java.util.Arrays.fill(coverage, 0, columns, 0.0f);
			for (int sample = 0; sample < SAMPLES; sample++) {
				float y = row + (sample + 0.5f) / SAMPLES;
				int found = 0;
				for (int i = 0; i < count; i++) {
					int j = (i + 1) % count;
					float ya = ys[i];
					float yb = ys[j];
					if ((ya <= y && yb > y) || (yb <= y && ya > y)) {
						float t = (y - ya) / (yb - ya);
						crossings[found++] = xs[i] + t * (xs[j] - xs[i]);
					}
				}
				if (found < 2) {
					continue;
				}
				java.util.Arrays.sort(crossings, 0, found);
				for (int i = 0; i + 1 < found; i += 2) {
					span(columnStart, columnEnd, crossings[i], crossings[i + 1], 1.0f / SAMPLES);
				}
			}
			if (buffering) {
				blend(columnStart, columns, row, alpha, rgb);
			} else {
				emit(context, columns, columnStart, row, alpha, rgb);
			}
		}
	}

	/** Adds one horizontal run of a scanline into the coverage buffer, ends included in part. */
	private static void span(int columnStart, int columnEnd, float left, float right, float weight) {
		if (right <= left) {
			return;
		}
		left = Math.max(left, columnStart);
		right = Math.min(right, columnEnd);
		if (right <= left) {
			return;
		}
		int first = (int) Math.floor(left);
		int last = (int) Math.floor(right - 1.0e-4f);
		if (first == last) {
			coverage[first - columnStart] += (right - left) * weight;
			return;
		}
		coverage[first - columnStart] += (first + 1 - left) * weight;
		for (int x = first + 1; x < last; x++) {
			coverage[x - columnStart] += weight;
		}
		coverage[last - columnStart] += (right - last) * weight;
	}

	/** Lays one row of coverage into the buffer, over whatever is already there. */
	private static void blend(int columnStart, int columns, int row, int alpha, int rgb) {
		int base = (row - originY) * bufferWidth + columnStart - originX;
		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;
		for (int i = 0; i < columns; i++) {
			float value = coverage[i];
			if (value <= 0.002f) {
				continue;
			}
			int source = value >= 1.0f ? alpha : (int) (alpha * value + 0.5f);
			if (source <= 0) {
				continue;
			}
			buffer[base + i] = over(buffer[base + i], source, r, g, b);
		}
	}

	/** Source over, in premultiplied colour, which is the same arithmetic the gui layer does. */
	private static int over(int under, int alpha, int r, int g, int b) {
		if (alpha >= 255) {
			return 0xFF000000 | (r << 16) | (g << 8) | b;
		}
		int rest = 255 - alpha;
		return (Math.min(255, alpha + divide((under >>> 24) * rest)) << 24)
				| (Math.min(255, divide(r * alpha) + divide(((under >> 16) & 0xFF) * rest)) << 16)
				| (Math.min(255, divide(g * alpha) + divide(((under >> 8) & 0xFF) * rest)) << 8)
				| Math.min(255, divide(b * alpha) + divide((under & 0xFF) * rest));
	}

	/** Divides by 255, rounded, without dividing. */
	private static int divide(int value) {
		return (value + 1 + (value >> 8)) >> 8;
	}

	/** Turns a row of coverage into as few rectangles as it can get away with. */
	private static void emit(GuiGraphicsExtractor context, int columns, int columnStart, int row,
			int alpha, int rgb) {
		int runStart = -1;
		int runLevel = 0;
		for (int i = 0; i <= columns; i++) {
			int level = 0;
			if (i < columns) {
				float value = coverage[i];
				if (value > 0.0f) {
					level = Math.min(LEVELS, Math.round(Math.min(1.0f, value) * LEVELS));
				}
			}
			if (level != runLevel) {
				if (runLevel > 0) {
					int blended = alpha * runLevel / LEVELS;
					if (blended > 0) {
						context.fill(columnStart + runStart, row, columnStart + i, row + 1,
								(blended << 24) | rgb);
					}
				}
				runStart = i;
				runLevel = level;
			}
		}
	}

	/** A straight line with square ends, drawn as the four-cornered shape it actually is. */
	public static void line(GuiGraphicsExtractor context, float x0, float y0, float x1, float y1,
			float width, int argb) {
		float dx = x1 - x0;
		float dy = y1 - y0;
		float length = (float) Math.sqrt(dx * dx + dy * dy);
		if (length < 1.0e-4f) {
			return;
		}
		float nx = -dy / length * width * 0.5f;
		float ny = dx / length * width * 0.5f;
		QUAD_X[0] = x0 + nx;
		QUAD_X[1] = x1 + nx;
		QUAD_X[2] = x1 - nx;
		QUAD_X[3] = x0 - nx;
		QUAD_Y[0] = y0 + ny;
		QUAD_Y[1] = y1 + ny;
		QUAD_Y[2] = y1 - ny;
		QUAD_Y[3] = y0 - ny;
		polygon(context, QUAD_X, QUAD_Y, 4, argb);
	}

	public static void disc(GuiGraphicsExtractor context, float centerX, float centerY, float radius, int argb) {
		int segments = radius < 24.0f ? 20 : (radius < 80.0f ? 32 : 48);
		float[] xs = new float[segments];
		float[] ys = new float[segments];
		for (int i = 0; i < segments; i++) {
			double angle = 2.0 * Math.PI * i / segments;
			xs[i] = centerX + (float) Math.cos(angle) * radius;
			ys[i] = centerY + (float) Math.sin(angle) * radius;
		}
		polygon(context, xs, ys, segments, argb);
	}

	/**
	 * A soft round glow.
	 *
	 * <p>Written as the falloff it is rather than as the stack of sixteen discs it used to be built
	 * from. The stack drew the middle of the glow sixteen times over – a third of a million pixels
	 * for something meant to be barely noticed – where this touches each pixel once. The shape is
	 * the same one those discs added up to: nothing from the rim inwards, rising as the cube of the
	 * distance travelled, flat across the middle third.
	 */
	public static void glow(GuiGraphicsExtractor context, float centerX, float centerY, float radius,
			int rgb, float strength) {
		if (strength <= 0.0f || radius <= 0.0f) {
			return;
		}
		if (!buffering) {
			discs(context, centerX, centerY, radius, rgb, strength);
			return;
		}
		float reach = radius * 1.02f;
		int left = Math.max(boundLeft, (int) Math.floor(centerX - reach));
		int right = Math.min(boundRight, (int) Math.ceil(centerX + reach));
		int top = Math.max(boundTop, (int) Math.floor(centerY - reach));
		int bottom = Math.min(boundBottom, (int) Math.ceil(centerY + reach));
		if (left >= right || top >= bottom) {
			return;
		}
		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;
		float peak = strength * 0.3467f * 255.0f;
		// Coarse patches everywhere, cut into fine ones only where there is enough colour for the
		// staircase to show. The outskirts are where the rectangles are – the rings out there are the
		// biggest circles on screen and their steps are a hundredth of an opacity each – and they are
		// also where nothing can be seen, so that is where the patches are allowed to be crude.
		for (int y = align(top, GLOW_COARSE); y < bottom; y += GLOW_COARSE) {
			for (int x = align(left, GLOW_COARSE); x < right; x += GLOW_COARSE) {
				int alpha = ladder(atPatch(x, y, GLOW_COARSE, centerX, centerY, radius, peak));
				if (alpha <= 0) {
					continue;
				}
				if (alpha < GLOW_FINE_FROM) {
					patch(x, y, GLOW_COARSE, left, top, right, bottom, alpha, r, g, b);
					continue;
				}
				for (int fineY = y; fineY < y + GLOW_COARSE; fineY += GLOW_BLOCK) {
					for (int fineX = x; fineX < x + GLOW_COARSE; fineX += GLOW_BLOCK) {
						int fine = ladder(atPatch(fineX, fineY, GLOW_BLOCK, centerX, centerY, radius, peak));
						if (fine > 0) {
							patch(fineX, fineY, GLOW_BLOCK, left, top, right, bottom, fine, r, g, b);
						}
					}
				}
			}
		}
	}

	/** The glow's opacity at the middle of one patch, before it is put on the ladder. */
	private static int atPatch(int x, int y, int side, float centerX, float centerY,
			float radius, float peak) {
		float dx = x + side * 0.5f - centerX;
		float dy = y + side * 0.5f - centerY;
		float t = (1.02f - (float) Math.sqrt(dx * dx + dy * dy) / radius) / 0.72f;
		if (t <= 0.0f) {
			return 0;
		}
		if (t > 1.0f) {
			t = 1.0f;
		}
		return (int) (peak * t * t * t + 0.5f);
	}

	private static void patch(int x, int y, int side, int left, int top, int right, int bottom,
			int alpha, int r, int g, int b) {
		int lastRow = Math.min(bottom, y + side);
		int lastColumn = Math.min(right, x + side);
		for (int row = Math.max(top, y); row < lastRow; row++) {
			int base = (row - originY) * bufferWidth - originX;
			for (int column = Math.max(left, x); column < lastColumn; column++) {
				buffer[base + column] = over(buffer[base + column], alpha, r, g, b);
			}
		}
	}

	/** Patches sit on the window's own grid, so they do not crawl as the die drifts about. */
	private static int align(int value, int side) {
		return Math.floorDiv(value, side) * side;
	}

	/**
	 * The rung of the glow's ladder nearest this opacity.
	 *
	 * <p>The rungs are spaced by an eighth of however far up they are, rather than evenly. Evenly is
	 * what a first attempt does and it draws a hard-edged disc: out at the rim, where the glow is a
	 * one percent haze, an even step is the whole of it, and the haze ends in a circle you can see.
	 * Spacing them by proportion puts the fine steps where the colour is faint and the coarse ones
	 * where there is plenty of colour to hide them in – which is, not by accident, also how the
	 * stack of discs this replaced happened to fall.
	 */
	private static int ladder(int alpha) {
		if (alpha < 2) {
			return 0;
		}
		int step = Math.max(2, alpha >> 4);
		return Math.min(255, (alpha + step / 2) / step * step);
	}

	/** The old glow, kept for drawing outside a buffer – the offline previews and nothing else. */
	private static void discs(GuiGraphicsExtractor context, float centerX, float centerY, float radius,
			int rgb, float strength) {
		int rings = 16;
		for (int i = 0; i < rings; i++) {
			float t = (i + 1.0f) / rings;
			float alpha = strength * 0.065f * t * t;
			int value = Math.round(Math.min(1.0f, alpha) * 255.0f);
			if (value <= 0) {
				continue;
			}
			disc(context, centerX, centerY, radius * (1.02f - t * 0.72f), (value << 24) | (rgb & 0xFFFFFF));
		}
	}

	/** Blends one colour towards another; used to bring the die round to the colour of its result. */
	public static int mix(int from, int to, float t) {
		float amount = Math.max(0.0f, Math.min(1.0f, t));
		int a = round(((from >>> 24) & 0xFF), ((to >>> 24) & 0xFF), amount);
		int r = round(((from >> 16) & 0xFF), ((to >> 16) & 0xFF), amount);
		int g = round(((from >> 8) & 0xFF), ((to >> 8) & 0xFF), amount);
		int b = round((from & 0xFF), (to & 0xFF), amount);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	private static int round(int from, int to, float t) {
		return Math.max(0, Math.min(255, Math.round(from + (to - from) * t)));
	}

	/** The same colour at a different opacity. */
	public static int withAlpha(int argb, float alpha) {
		int value = Math.round(Math.max(0.0f, Math.min(1.0f, alpha)) * ((argb >>> 24) & 0xFF));
		return (value << 24) | (argb & 0x00FFFFFF);
	}

	/** Multiplies the colour towards black, for the shaded side of the die. */
	public static int shade(int argb, float amount) {
		float factor = Math.max(0.0f, amount);
		int r = Math.min(255, Math.round(((argb >> 16) & 0xFF) * factor));
		int g = Math.min(255, Math.round(((argb >> 8) & 0xFF) * factor));
		int b = Math.min(255, Math.round((argb & 0xFF) * factor));
		return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
	}
}
