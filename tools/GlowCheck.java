import com.glamardor.roleplayersdice.render.Raster;
import net.minecraft.client.gui.DrawContext;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * The glow, old against new, on the background that shows banding worst.
 *
 * <p>The glow was rebuilt for speed – a stack of sixteen discs redrawn over each other became one
 * pass with a stepped falloff – and the one thing that could have been lost in the trade is
 * smoothness. Left is what the mod used to draw, right is what it draws now, and the count under
 * each is what the gui renderer is asked for.
 *
 * <pre>
 * java -cp build/tools-raster GlowCheck
 * </pre>
 */
public final class GlowCheck {

	private static final int GOLD = 0xF2C13D;

	public static void main(String[] args) throws Exception {
		int width = 700;
		int height = 380;
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		DrawContext context = new DrawContext(image);
		Raster.clip(width, height);
		context.fill(0, 0, width, height, 0xFF141319);

		DrawContext.fills = 0;
		Raster.glow(context, 175.0f, 190.0f, 130.0f, GOLD, 0.9f);
		long before = DrawContext.fills;

		DrawContext.fills = 0;
		Raster.begin(175 + 350 - 140, 190 - 140, 280, 280);
		Raster.glow(context, 175.0f + 350.0f, 190.0f, 130.0f, GOLD, 0.9f);
		Raster.flush(context);
		long after = DrawContext.fills;

		File out = new File("build/tools/glow.png");
		out.getParentFile().mkdirs();
		ImageIO.write(image, "PNG", out);
		System.out.println("wrote " + out.getPath() + "  discs " + before + " rects, stepped "
				+ after + " rects");
	}
}
