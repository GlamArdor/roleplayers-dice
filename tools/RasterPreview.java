import com.glamardor.roleplayersdice.config.DiceShape;
import com.glamardor.roleplayersdice.render.Digits;
import com.glamardor.roleplayersdice.render.Pips;
import com.glamardor.roleplayersdice.render.Quat;
import com.glamardor.roleplayersdice.render.Raster;
import com.glamardor.roleplayersdice.render.Solid;
import com.glamardor.roleplayersdice.render.Vec3;
import net.minecraft.client.gui.DrawContext;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;

/**
 * Draws the die exactly as the mod draws it in game - through the same rasteriser, into an image.
 *
 * <p>The point is to look at the result: whether the edges are smooth, whether the numbers read,
 * and above all whether each number sits in the plane of its own face, leaning with it, rather than
 * lying flat over the top of the whole die.
 */
public final class RasterPreview {

	private static final Vec3 LIGHT = new Vec3(-0.35f, 0.60f, 0.72f).normalized();
	private static final int BONE = 0xFFE9E2CE;
	private static final int OTHERS = 0xFFAFC4E4;
	private static final int ENGRAVING = 0xFF3A3327;
	private static final int EDGE = 0xFFFFF6DF;
	private static final float FACING_CUTOFF = 0.10f;
	private static final float NUMBER_FILL = 0.94f;

	public static void main(String[] args) throws Exception {
		int width = 1200;
		int height = 700;
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		DrawContext context = new DrawContext(image);
		Raster.clip(width, height);
		context.fill(0, 0, width, height, 0xFF141319);

		// Top row: every solid, mid-tumble, the way it is seen for most of a throw.
		DiceShape[] shapes = {DiceShape.D4, DiceShape.D6, DiceShape.D8, DiceShape.D12, DiceShape.D20};
		Random random = new Random(7);
		for (int i = 0; i < shapes.length; i++) {
			die(context, shapes[i], 130 + i * 235, 150, 88, Quat.random(random), BONE, 0xFFF2C13D, 0.0f, -1);
		}

		// Middle: the same d20 at four angles, which is where a number written flat used to spill
		// over the edge of its face.
		Solid d20 = Solid.of(DiceShape.D20);
		for (int i = 0; i < 4; i++) {
			Quat tilt = Quat.axisAngle(new Vec3(1.0f, 0.4f, 0.15f), 0.22f * (i + 1))
					.times(Quat.between(d20.normal(0), new Vec3(0.0f, 0.0f, 1.0f)));
			die(context, DiceShape.D20, 150 + i * 200, 400, 78, tilt, BONE, 0xFFF2C13D, 0.0f, -1);
		}

		// Somebody else's die, landed, in its own colour, with the winning number on it - and turned
		// the way the mod turns it, so the number stands upright rather than at whatever angle the
		// face happens to carry it.
		Quat facing = Quat.between(d20.normal(0), new Vec3(0.0f, 0.0f, 1.0f));
		Vec3 upright = facing.rotate(d20.up(0));
		float turn = (float) (Math.PI / 2.0 - Math.atan2(upright.y(), upright.x()));
		Quat landed = Quat.axisAngle(new Vec3(0.0f, 0.0f, 1.0f), turn).times(facing);
		die(context, DiceShape.D20, 1010, 400, 92, landed, OTHERS, 0xFF6FC66F, 1.0f, 0);

		// The digits themselves, flat, at two sizes.
		Digits.drawCentered(context, "0123456789", 600, 610, 46, 0xFFE9E2CE);
		Digits.drawCenteredOutlined(context, "-4/8", 1050, 610, 40, 0xFF3A3327, 0xFFF2C13D);

		File out = new File("build/tools/raster.png");
		out.getParentFile().mkdirs();
		ImageIO.write(image, "PNG", out);
		System.out.println("wrote " + out.getPath());
	}

	private static void die(DrawContext context, DiceShape shape, float cx, float cy, float size,
			Quat orientation, int bare, int outcomeColor, float landed, int winner) {
		// Through the buffer, as the overlay draws it, so the picture shows what the game shows -
		// including how coarsely the finished frame is graded before it is turned into rectangles.
		DrawContext.reset();
		int reach = Math.round(size * 2.2f) + 3;
		Raster.begin(Math.round(cx) - reach, Math.round(cy) - reach, reach * 2, reach * 2);
		try {
			paint(context, shape, cx, cy, size, orientation, bare, outcomeColor, landed, winner);
		} finally {
			Raster.flush(context);
		}
	}

	private static void paint(DrawContext context, DiceShape shape, float cx, float cy, float size,
			Quat orientation, int bare, int outcomeColor, float landed, int winner) {
		Solid solid = Solid.of(shape);
		int body = Raster.mix(bare, Raster.mix(outcomeColor, 0xFFFFFFFF, 0.45f), landed * 0.85f);
		Raster.glow(context, cx, cy, size * 2.1f,
				landed > 0 ? outcomeColor : Raster.shade(bare, 0.85f), 0.9f);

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
				xs[i] = projectX(cx, point, size);
				ys[i] = projectY(cy, point, size);
			}
			float light = 0.42f + 0.58f * Math.max(0.0f, normal.dot(LIGHT));
			float rim = (1.0f - normal.z()) * (1.0f - normal.z()) * 0.35f;
			Raster.polygon(context, xs, ys, face.length,
					Raster.shade(body, Math.min(1.35f, light + rim)));
			int edge = Raster.withAlpha(EDGE, 0.20f + 0.55f * normal.z());
			for (int i = 0; i < face.length; i++) {
				int j = (i + 1) % face.length;
				Raster.line(context, xs[i], ys[i], xs[j], ys[j], 1.4f, edge);
			}
		}

		for (int f = 0; f < solid.faceCount(); f++) {
			Vec3 normal = orientation.rotate(solid.normal(f));
			if (normal.z() < FACING_CUTOFF) {
				continue;
			}
			int value = f + 1;
			String text = String.valueOf(value);
			boolean pips = Pips.carries(shape, true, value);
			// One height for the whole die, from the widest number on it, exactly as the mod does.
			float glyph = pips ? solid.inradius(f) : numberHeight(solid);
			Vec3 center = orientation.rotate(solid.center(f));
			Vec3 right = orientation.rotate(solid.right(f)).times(glyph);
			Vec3 up = orientation.rotate(solid.up(f)).times(glyph);
			Digits.Surface surface = (u, v, out) -> {
				Vec3 point = new Vec3(
						center.x() + right.x() * u + up.x() * v,
						center.y() + right.y() * u + up.y() * v,
						center.z() + right.z() * u + up.z() * v);
				out[0] = projectX(cx, point, size);
				out[1] = projectY(cy, point, size);
			};
			float facing = Math.min(1.0f, (normal.z() - FACING_CUTOFF) / 0.28f);
			int color = f == winner ? ENGRAVING : Raster.withAlpha(ENGRAVING, facing * 0.95f);
			int halo = Raster.withAlpha(Raster.mix(outcomeColor, 0xFFFFFFFF, 0.45f), 0.75f);
			if (pips) {
				if (f == winner) {
					Pips.draw(context, value, surface, 1.45f, halo);
				}
				Pips.draw(context, value, surface, 1.0f, color);
				continue;
			}
			if (f == winner) {
				Digits.draw(context, text, surface, 0.30f, halo);
			}
			Digits.draw(context, text, surface, 0.135f, color);
			if (Digits.needsUnderline(text)) {
				if (f == winner) {
					Digits.underline(context, text, surface, 0.30f, halo);
				}
				Digits.underline(context, text, surface, 0.135f, color);
			}
		}
	}

	/** The one height every numeral on this die is drawn at, from the widest number it carries. */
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
