package com.glamardor.roleplayersdice.render;

import com.glamardor.roleplayersdice.RoleplayersDice;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.lang.reflect.Method;
import java.util.List;

/**
 * Writes a line of the game's own text, on any version in the range.
 *
 * <p>Reflection, for one narrow and unavoidable reason: {@code DrawContext.drawText} returned the
 * width it had drawn until 1.21.6 and returns nothing after it. Nothing else about the call
 * changed – same arguments, same order, same behaviour – but a return type is part of a method's
 * signature in bytecode, so a jar compiled against either side cannot call the other. Looking the
 * method up by its arguments instead sidesteps the whole thing.
 *
 * <p>Found once and cached, so this costs an invoke per line of text and nothing else. If it cannot
 * be found at all the mod simply draws no words – the die, the numbers and the chat line all still
 * work, since none of them go through the game's text renderer.
 */
public final class Labels {

	private static final Method DRAW_TEXT = findDrawText(Text.class);
	/** The same method for an already laid-out row, which is what wrapping hands back. */
	private static final Method DRAW_ROW = findDrawText(OrderedText.class);

	private Labels() {
	}

	private static Method findDrawText(Class<?> kind) {
		for (Method method : DrawContext.class.getMethods()) {
			Class<?>[] parameters = method.getParameterTypes();
			if (parameters.length == 6
					&& parameters[0] == TextRenderer.class
					&& parameters[1] == kind
					&& parameters[2] == int.class
					&& parameters[3] == int.class
					&& parameters[4] == int.class
					&& parameters[5] == boolean.class) {
				method.setAccessible(true);
				return method;
			}
		}
		RoleplayersDice.LOGGER.warn("no way to draw text on this version; the die will be wordless");
		return null;
	}

	public static void draw(DrawContext context, TextRenderer font, Text text, int x, int y,
			int color, boolean shadow) {
		draw(DRAW_TEXT, context, font, text, x, y, color, shadow);
	}

	public static void draw(DrawContext context, TextRenderer font, OrderedText row, int x, int y,
			int color, boolean shadow) {
		draw(DRAW_ROW, context, font, row, x, y, color, shadow);
	}

	private static void draw(Method method, DrawContext context, TextRenderer font, Object text,
			int x, int y, int color, boolean shadow) {
		if (method == null) {
			return;
		}
		try {
			method.invoke(context, font, text, x, y, color, shadow);
		} catch (Throwable error) {
			RoleplayersDice.LOGGER.warn("could not draw a line of text", error);
		}
	}

	/**
	 * Breaks a line of text into rows no wider than {@code width}.
	 *
	 * <p>The game's own wrapping, so it breaks where a reader would expect it to and still cuts a
	 * word that is wider than the whole box – which is exactly what a name typed by somebody having
	 * fun with the keyboard is. Never returns nothing: empty text still owes the caller one row, or
	 * the line above the die would silently vanish instead of being empty.
	 */
	public static List<OrderedText> wrap(TextRenderer font, Text text, int width) {
		List<OrderedText> rows = font.wrapLines(text, Math.max(1, width));
		return rows.isEmpty() ? List.of(text.asOrderedText()) : rows;
	}
}
