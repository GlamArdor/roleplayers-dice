package com.glamardor.roleplayersdice.render;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Writes a line of the game's own text.
 *
 * <p>The 1.20.5–1.21.11 jar has to find {@code drawText} by reflection there, because its return
 * type changed inside that range. 26.x is a jar of its own, so here it is a plain call.
 */
public final class Labels {

	private Labels() {
	}

	public static void draw(GuiGraphicsExtractor context, Font font, Component text, int x, int y,
			int color, boolean shadow) {
		context.text(font, text, x, y, color, shadow);
	}

	public static void draw(GuiGraphicsExtractor context, Font font, FormattedCharSequence row, int x, int y,
			int color, boolean shadow) {
		context.text(font, row, x, y, color, shadow);
	}

	/**
	 * Breaks a line of text into rows no wider than {@code width}.
	 *
	 * <p>The game's own wrapping, so it breaks where a reader would expect it to and still cuts a
	 * word that is wider than the whole box – which is exactly what a name typed by somebody having
	 * fun with the keyboard is. Never returns nothing: empty text still owes the caller one row, or
	 * the line above the die would silently vanish instead of being empty.
	 */
	public static List<FormattedCharSequence> wrap(Font font, Component text, int width) {
		List<FormattedCharSequence> rows = font.split(text, Math.max(1, width));
		return rows.isEmpty() ? List.of(text.getVisualOrderText()) : rows;
	}
}
