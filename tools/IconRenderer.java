import com.glamardor.roleplayersdice.config.DiceShape;
import com.glamardor.roleplayersdice.render.Digits;
import com.glamardor.roleplayersdice.render.Quat;
import com.glamardor.roleplayersdice.render.Raster;
import com.glamardor.roleplayersdice.render.Solid;
import com.glamardor.roleplayersdice.render.Vec3;
import net.minecraft.client.gui.DrawContext;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Draws the mod icon, through the mod's own rasteriser and its own geometry.
 *
 * <p>Build-time only, run by hand. Everything here is the code the game runs: the same solid, the
 * same lighting, and above all the same engraving, with each numeral laid into the plane of the
 * face it belongs to. An icon drawn any other way is a picture of the mod rather than the mod, and
 * the first version of this one showed exactly that — numbers floating flat across faces they had
 * nothing to do with.
 *
 * <pre>
 * javac -encoding UTF-8 -d build/tools-raster tools/stub/net/minecraft/client/gui/DrawContext.java \
 *       src/main/java/com/glamardor/roleplayersdice/render/*.java \
 *       src/main/java/com/glamardor/roleplayersdice/config/DiceShape.java tools/IconRenderer.java
 * java -cp build/tools-raster IconRenderer
 * </pre>
 */
public final class IconRenderer {

	private static final Vec3 LIGHT = new Vec3(-0.35f, 0.60f, 0.72f).normalized();
	private static final int BONE = 0xFFE9E2CE;
	private static final int GOLD = 0xFFF2C13D;
	private static final int ENGRAVING = 0xFF3A3327;
	private static final int EDGE = 0xFFFFF6DF;
	private static final float FACING_CUTOFF = 0.10f;
	private static final float NUMBER_FILL = 0.94f;

	/** The face that faces us, and what it says. */
	private static final int WINNING_FACE = 0;
	private static final int WINNING_VALUE = 20;

	public static void main(String[] args) throws Exception {
		int size = 256;
		BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		DrawContext context = new DrawContext(image);
		Raster.clip(size, size);
		context.fill(0, 0, size, size, 0xFF1D1B26);

		Solid solid = Solid.of(DiceShape.D20);
		// Square on to the winning face and turned so its number stands upright — the pose the mod
		// lands a die in, and the only one in which an icon reads at sixteen pixels.
		Quat facing = Quat.between(solid.normal(WINNING_FACE), new Vec3(0.0f, 0.0f, 1.0f));
		Vec3 upright = facing.rotate(solid.up(WINNING_FACE));
		float turn = (float) (Math.PI / 2.0 - Math.atan2(upright.y(), upright.x()));
		Quat orientation = Quat.axisAngle(new Vec3(0.0f, 0.0f, 1.0f), turn).times(facing);

		float centerX = size / 2.0f;
		float centerY = size / 2.0f + 2.0f;
		Raster.glow(context, centerX, centerY, 150.0f, GOLD, 1.3f);
		die(context, solid, centerX, centerY, 98.0f, orientation);

		File out = new File("src/main/resources/assets/roleplayersdice/icon.png");
		out.getParentFile().mkdirs();
		ImageIO.write(image, "PNG", out);
		System.out.println("wrote " + out.getPath());
	}

	private static void die(DrawContext context, Solid solid, float cx, float cy, float size,
			Quat orientation) {
		int body = Raster.mix(BONE, Raster.mix(GOLD, 0xFFFFFFFF, 0.5f), 0.5f);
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
				Raster.line(context, xs[i], ys[i], xs[j], ys[j], 2.0f, edge);
			}
		}

		float height = numberHeight(solid);
		for (int f = 0; f < solid.faceCount(); f++) {
			Vec3 normal = orientation.rotate(solid.normal(f));
			if (normal.z() < FACING_CUTOFF) {
				continue;
			}
			String text = String.valueOf(valueOf(f));
			Vec3 center = orientation.rotate(solid.center(f));
			Vec3 right = orientation.rotate(solid.right(f)).times(height);
			Vec3 up = orientation.rotate(solid.up(f)).times(height);
			Digits.Surface surface = (u, v, out) -> {
				Vec3 point = new Vec3(
						center.x() + right.x() * u + up.x() * v,
						center.y() + right.y() * u + up.y() * v,
						center.z() + right.z() * u + up.z() * v);
				out[0] = projectX(cx, point, size);
				out[1] = projectY(cy, point, size);
			};
			boolean winner = f == WINNING_FACE;
			float facing = Math.min(1.0f, (normal.z() - FACING_CUTOFF) / 0.28f);
			int color = winner ? ENGRAVING : Raster.withAlpha(ENGRAVING, facing * 0.9f);
			if (winner) {
				Digits.draw(context, text, surface, 0.30f, Raster.withAlpha(0xFFFFF3D0, 0.85f));
			}
			Digits.draw(context, text, surface, winner ? 0.145f : 0.135f, color);
			if (Digits.needsUnderline(text)) {
				if (winner) {
					Digits.underline(context, text, surface, 0.30f, Raster.withAlpha(0xFFFFF3D0, 0.85f));
				}
				Digits.underline(context, text, surface, winner ? 0.145f : 0.135f, color);
			}
		}
	}

	/** 1 to 20 over the faces, with the twenty moved onto the one facing us. */
	private static int valueOf(int face) {
		if (face == WINNING_FACE) {
			return WINNING_VALUE;
		}
		return face + 1 == WINNING_VALUE ? WINNING_FACE + 1 : face + 1;
	}

	/** The one height every numeral is drawn at, as the mod works it out. */
	private static float numberHeight(Solid solid) {
		float widest = 0.0f;
		boolean underlined = false;
		for (int f = 0; f < solid.faceCount(); f++) {
			String text = String.valueOf(valueOf(f));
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
