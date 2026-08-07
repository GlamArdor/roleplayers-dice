import com.glamardor.roleplayersdice.config.DiceShape;
import com.glamardor.roleplayersdice.render.Digits;
import com.glamardor.roleplayersdice.render.Pips;
import com.glamardor.roleplayersdice.render.Quat;
import com.glamardor.roleplayersdice.render.Raster;
import com.glamardor.roleplayersdice.render.Solid;
import com.glamardor.roleplayersdice.render.Vec3;
import net.minecraft.client.gui.DrawContext;

import java.awt.image.BufferedImage;
import java.util.Random;

/**
 * What one frame of the animation costs, split by who pays for it.
 *
 * <p>Three numbers. The milliseconds are what this rasteriser spends working out the picture. The
 * rectangles are what the game is handed, and it builds an object for each one and turns each into
 * vertices. The comparisons are what those rectangles cost the game on top of that: from 1.21.6 it
 * places each new one by testing it against the ones already there, so rectangles that do not
 * overlap — which is every rectangle of a tiled picture — cost the square of their number unless
 * something is done about it.
 *
 * <pre>
 * javac -encoding UTF-8 -d build/tools-perf tools/stub/net/minecraft/client/gui/DrawContext.java \
 *       src/main/java/com/glamardor/roleplayersdice/render/*.java \
 *       src/main/java/com/glamardor/roleplayersdice/config/DiceShape.java tools/PerfCheck.java
 * java -cp build/tools-perf PerfCheck
 * </pre>
 */
public final class PerfCheck {

	private static final Vec3 LIGHT = new Vec3(-0.35f, 0.60f, 0.72f).normalized();
	private static final int BONE = 0xFFE9E2CE;
	private static final int ENGRAVING = 0xFF3A3327;
	private static final int EDGE = 0xFFFFF6DF;
	private static final float NUMBER_FILL = 0.94f;

	/** A gui the size of a 1080p window at scale 2, which is what most people play at. */
	private static final int WIDTH = 960;
	private static final int HEIGHT = 540;
	private static final float SIZE = 62.0f;

	/** Knobs, so a change can be weighed before it is made. */
	private static final float FACING_CUTOFF = property("cutoff", 0.10f);
	private static final float EDGE_WIDTH = property("edge", 1.4f);
	private static final boolean EDGES = property("edges", 1.0f) > 0.5f;
	private static final boolean GLOW = property("glow", 1.0f) > 0.5f;

	private static float property(String name, float fallback) {
		String value = System.getProperty("rpdice." + name);
		return value == null ? fallback : Float.parseFloat(value);
	}

	public static void main(String[] args) throws Exception {
		BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
		DrawContext context = new DrawContext(image);
		DrawContext.countOnly = true;
		Raster.clip(WIDTH, HEIGHT);

		for (DiceShape shape : DiceShape.values()) {
			measure(context, shape);
		}
	}

	private static void measure(DrawContext context, DiceShape shape) {
		Solid solid = Solid.of(shape);
		Random random = new Random(11);
		Quat[] poses = new Quat[60];
		for (int i = 0; i < poses.length; i++) {
			poses[i] = Quat.random(random);
		}

		// Timed with the game's bookkeeping switched off, or its cost lands on our clock.
		DrawContext.model = false;
		for (int i = 0; i < 4; i++) {
			for (Quat pose : poses) {
				frame(context, shape, solid, pose);
			}
		}

		double glowMs = time(context, poses, pose -> Raster.glow(context, WIDTH * 0.5f,
				HEIGHT * 0.5f, SIZE * 2.1f, 0xF2C13D, 0.9f));
		double bodyMs = time(context, poses, pose -> body(context, solid, pose));
		double numberMs = time(context, poses, pose -> numbers(context, shape, solid, pose));
		long start = System.nanoTime();
		for (Quat pose : poses) {
			frame(context, shape, solid, pose);
		}
		double wholeMs = (System.nanoTime() - start) / 1.0e6 / poses.length;

		DrawContext.model = true;
		long fills = 0;
		long comparisons = 0;
		for (Quat pose : poses) {
			DrawContext.reset();
			frame(context, shape, solid, pose);
			fills += DrawContext.fills;
			comparisons += DrawContext.comparisons;
		}

		System.out.printf("%-4s %5.2f ms  %5d rects  %7d comparisons"
						+ "   (glow %.2f, body %.2f, numbers %.2f, merge %.2f ms)%n",
				shape, wholeMs, fills / poses.length, comparisons / poses.length,
				glowMs, bodyMs, numberMs, wholeMs - glowMs - bodyMs - numberMs);
	}

	private interface Stage {
		void draw(Quat pose);
	}

	/** Times one stage on its own, with the buffer opened and flushed around it. */
	private static double time(DrawContext context, Quat[] poses, Stage stage) {
		long total = 0L;
		for (Quat pose : poses) {
			open();
			long start = System.nanoTime();
			stage.draw(pose);
			total += System.nanoTime() - start;
			Raster.flush(context);
		}
		return total / 1.0e6 / poses.length;
	}

	private static void frame(DrawContext context, DiceShape shape, Solid solid, Quat pose) {
		context.fill(0, 0, WIDTH, HEIGHT, 0x66000000);
		open();
		try {
			if (GLOW) {
				Raster.glow(context, WIDTH * 0.5f, HEIGHT * 0.5f, SIZE * 2.1f, 0xF2C13D, 0.9f);
			}
			body(context, solid, pose);
			numbers(context, shape, solid, pose);
		} finally {
			Raster.flush(context);
		}
	}

	/** The same box the overlay opens: everything the die can reach, and nothing else. */
	private static void open() {
		int reach = Math.round(SIZE * 2.2f) + 3;
		Raster.begin(Math.round(WIDTH * 0.5f) - reach, Math.round(HEIGHT * 0.5f) - reach,
				reach * 2, reach * 2);
	}

	private static void body(DrawContext context, Solid solid, Quat orientation) {
		float cx = WIDTH * 0.5f;
		float cy = HEIGHT * 0.5f;
		float[] xs = new float[8];
		float[] ys = new float[8];
		for (int f = 0; f < solid.faceCount(); f++) {
			Vec3 normal = orientation.rotate(solid.normal(f));
			if (normal.z() <= 0.015f) {
				continue;
			}
			int[] face = solid.face(f);
			for (int i = 0; i < face.length; i++) {
				Vec3 point = orientation.rotate(solid.vertex(face[i]));
				xs[i] = projectX(cx, point, SIZE);
				ys[i] = projectY(cy, point, SIZE);
			}
			float light = 0.42f + 0.58f * Math.max(0.0f, normal.dot(LIGHT));
			float rim = (1.0f - normal.z()) * (1.0f - normal.z()) * 0.35f;
			Raster.polygon(context, xs, ys, face.length,
					Raster.shade(BONE, Math.min(1.35f, light + rim)));
			if (!EDGES) {
				continue;
			}
			int edge = Raster.withAlpha(EDGE, 0.20f + 0.55f * normal.z());
			for (int i = 0; i < face.length; i++) {
				int j = (i + 1) % face.length;
				Raster.line(context, xs[i], ys[i], xs[j], ys[j], EDGE_WIDTH, edge);
			}
		}
	}

	private static void numbers(DrawContext context, DiceShape shape, Solid solid, Quat orientation) {
		float cx = WIDTH * 0.5f;
		float cy = HEIGHT * 0.5f;
		float height = numberHeight(solid);
		for (int f = 0; f < solid.faceCount(); f++) {
			Vec3 normal = orientation.rotate(solid.normal(f));
			if (normal.z() < FACING_CUTOFF) {
				continue;
			}
			int value = f + 1;
			String text = String.valueOf(value);
			boolean pips = Pips.carries(shape, true, value);
			float glyph = pips ? solid.inradius(f) : height;
			Vec3 center = orientation.rotate(solid.center(f));
			Vec3 right = orientation.rotate(solid.right(f)).times(glyph);
			Vec3 up = orientation.rotate(solid.up(f)).times(glyph);
			Digits.Surface surface = (u, v, out) -> {
				Vec3 point = new Vec3(
						center.x() + right.x() * u + up.x() * v,
						center.y() + right.y() * u + up.y() * v,
						center.z() + right.z() * u + up.z() * v);
				out[0] = projectX(cx, point, SIZE);
				out[1] = projectY(cy, point, SIZE);
			};
			float facing = Math.min(1.0f, (normal.z() - FACING_CUTOFF) / 0.28f);
			int color = Raster.withAlpha(ENGRAVING, facing * 0.95f);
			if (pips) {
				Pips.draw(context, value, surface, 1.0f, color);
				continue;
			}
			Digits.draw(context, text, surface, 0.135f, color);
			if (Digits.needsUnderline(text)) {
				Digits.underline(context, text, surface, 0.135f, color);
			}
		}
	}

	private static float numberHeight(Solid solid) {
		float widest = 0.0f;
		boolean underlined = false;
		for (int f = 0; f < solid.faceCount(); f++) {
			String text = String.valueOf(f + 1);
			widest = Math.max(widest, Digits.width(text));
			underlined |= Digits.needsUnderline(text);
		}
		float height = 2.0f * solid.inradius(0) * NUMBER_FILL
				/ (float) Math.sqrt(1.0f + widest * widest);
		return underlined ? height * 0.86f : height;
	}

	private static float projectX(float cx, Vec3 point, float size) {
		return cx + point.x() * size / (1.0f - point.z() * 0.20f);
	}

	private static float projectY(float cy, Vec3 point, float size) {
		return cy - point.y() * size / (1.0f - point.z() * 0.20f);
	}
}
