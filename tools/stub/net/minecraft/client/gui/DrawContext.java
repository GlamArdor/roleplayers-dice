package net.minecraft.client.gui;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * A stand-in for the game's drawing context, with the one method the rasteriser uses.
 *
 * <p>Build-time only, and never on the classpath of the mod itself: it exists so the die and the
 * digits can be drawn into an image and looked at without starting Minecraft. What it proves is
 * worth the trick — every pixel the mod puts on screen goes through {@code fill}, so an image drawn
 * this way is what the game will show.
 *
 * <p>It also carries a model of what the game does with each rectangle on 1.21.6 and later, taken
 * from the bytecode of {@code GuiRenderState}. Every element added is tested against the ones
 * already in its layer until one of them intersects it, so a picture built out of rectangles that
 * do not overlap costs the square of their number. That is not a detail — it is the difference
 * between the animation running and the animation dropping the game to nine frames a second — and
 * it cannot be seen from the rectangle count alone, so it is counted here.
 */
public class DrawContext {

	/** How many rectangles have been asked for. The number the game pays for, so it is counted. */
	public static long fills;

	/** How many rectangles the game would compare against each other to place them all. */
	public static long comparisons;

	/** Set while measuring, to time the rasteriser without the cost of writing pixels. */
	public static boolean countOnly;

	/** Whether the game's layer bookkeeping is modelled; off while timing the rasteriser itself. */
	public static boolean model = true;

	private static final List<Layer> ROOTS = new ArrayList<>();
	private static Layer currentLayer;
	private static int[] currentLayerBounds;

	private final BufferedImage image;

	public DrawContext(BufferedImage image) {
		this.image = image;
	}

	/** Starts a fresh frame's worth of gui state. */
	public static void reset() {
		ROOTS.clear();
		currentLayer = new Layer(null);
		ROOTS.add(currentLayer);
		currentLayerBounds = null;
		fills = 0;
		comparisons = 0;
	}

	public void fill(int x1, int y1, int x2, int y2, int argb) {
		fills++;
		if (model) {
			place(new int[]{Math.min(x1, x2), Math.min(y1, y2), Math.max(x1, x2), Math.max(y1, y2)});
		}
		int alpha = argb >>> 24;
		if (alpha == 0 || countOnly) {
			return;
		}
		int left = Math.max(0, Math.min(x1, x2));
		int right = Math.min(image.getWidth(), Math.max(x1, x2));
		int top = Math.max(0, Math.min(y1, y2));
		int bottom = Math.min(image.getHeight(), Math.max(y1, y2));
		for (int y = top; y < bottom; y++) {
			for (int x = left; x < right; x++) {
				image.setRGB(x, y, blend(image.getRGB(x, y), argb));
			}
		}
	}

	// ── The game's own bookkeeping, as it stands in 1.21.8 ────────────────────

	private static void place(int[] bounds) {
		if (currentLayer == null) {
			reset();
		}
		if (currentLayerBounds != null && contains(currentLayerBounds, bounds)) {
			goUp();
		} else {
			findLayerIntersecting(bounds);
		}
		currentLayerBounds = bounds;
		currentLayer.elements.add(bounds);
	}

	private static void findLayerIntersecting(int[] bounds) {
		Layer layer = ROOTS.get(ROOTS.size() - 1);
		while (layer.up != null) {
			layer = layer.up;
			comparisons++;
		}
		boolean intersected = false;
		while (!intersected) {
			intersected = anyIntersect(bounds, layer.elements);
			if (layer.parent == null || intersected) {
				break;
			}
			layer = layer.parent;
			comparisons++;
		}
		currentLayer = layer;
		if (intersected) {
			goUp();
		}
	}

	private static boolean anyIntersect(int[] bounds, List<int[]> elements) {
		for (int[] other : elements) {
			comparisons++;
			if (intersects(bounds, other)) {
				return true;
			}
		}
		return false;
	}

	private static void goUp() {
		if (currentLayer.up == null) {
			currentLayer.up = new Layer(currentLayer);
		}
		currentLayer = currentLayer.up;
	}

	private static boolean intersects(int[] a, int[] b) {
		return a[0] < b[2] && a[2] > b[0] && a[1] < b[3] && a[3] > b[1];
	}

	private static boolean contains(int[] outer, int[] inner) {
		return outer[0] <= inner[0] && outer[2] >= inner[2]
				&& outer[1] <= inner[1] && outer[3] >= inner[3];
	}

	private static final class Layer {
		final List<int[]> elements = new ArrayList<>();
		final Layer parent;
		Layer up;

		Layer(Layer parent) {
			this.parent = parent;
		}
	}

	/** Source-over, the same blend the game's gui layer does. */
	private static int blend(int under, int over) {
		float alpha = (over >>> 24) / 255.0f;
		int r = Math.round(((over >> 16) & 0xFF) * alpha + ((under >> 16) & 0xFF) * (1.0f - alpha));
		int g = Math.round(((over >> 8) & 0xFF) * alpha + ((under >> 8) & 0xFF) * (1.0f - alpha));
		int b = Math.round((over & 0xFF) * alpha + (under & 0xFF) * (1.0f - alpha));
		return 0xFF000000 | (r << 16) | (g << 8) | b;
	}
}
