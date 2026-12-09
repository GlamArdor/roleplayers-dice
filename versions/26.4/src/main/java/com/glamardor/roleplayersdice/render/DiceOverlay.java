package com.glamardor.roleplayersdice.render;

import com.glamardor.roleplayersdice.RoleplayersDice;
import com.glamardor.roleplayersdice.config.DiceConfig;
import com.glamardor.roleplayersdice.roll.DiceGrab;
import com.glamardor.roleplayersdice.roll.DiceRoll;
import com.glamardor.roleplayersdice.roll.RollDirector;
import com.glamardor.roleplayersdice.roll.PlayerColors;
import com.glamardor.roleplayersdice.roll.RollOutcome;
import com.glamardor.roleplayersdice.roll.RollShow;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The die on screen.
 *
 * <p>Drawn entirely out of filled rectangles by way of {@link Raster}, for the reason given there:
 * one jar, every version from 1.20.5 to 1.21.8, no texture and no matrix anywhere in it.
 *
 * <p>The lighting is deliberately simple – one fixed light, a rim term, and a colour that bleeds in
 * as the die lands – because the die is in motion for most of the time it is visible and anything
 * more subtle would not survive being seen for a fifth of a second at a time.
 */
public final class DiceOverlay {

	/** Half the width of a die at 100%, in gui pixels. */
	private static final float BASE_SIZE = 62.0f;

	/** Where the light comes from. Slightly left, above, and towards the viewer. */
	private static final Vec3 LIGHT = new Vec3(-0.35f, 0.60f, 0.72f).normalized();

	/** How square on a face has to be before a number is written on it. */
	private static final float FACING_CUTOFF = 0.10f;

	/** How much of the circle inside a face a number is allowed to fill. */
	private static final float NUMBER_FILL = 0.94f;

	/** What a heading that did not fit ends with. */
	private static final String ELLIPSIS = "…";

	/** Unrolled bone, before the result colours it. */
	private static final int BONE = 0xFFE9E2CE;
	private static final int ENGRAVING = 0xFF3A3327;
	private static final int EDGE = 0xFFFFF6DF;
	private static final int SHADOW_TEXT = 0xFF120F0A;

	/** Distance between two rows of a wrapped heading, in gui pixels. */
	private static final int ROW_HEIGHT = 10;

	/** How close to the top of the screen a row of the heading may come. */
	private static final int TOP_MARGIN = 2;

	private static boolean drawn;

	private DiceOverlay() {
	}

	/**
	 * Whether the HUD hook has ever fired.
	 *
	 * <p>Watched because both of the hooks that call this are optional – one for each shape the HUD
	 * method has had – and a version where neither applies would otherwise fail silently, with the
	 * chat line held back and no die to release it.
	 */
	public static boolean hasDrawn() {
		return drawn;
	}

	/** Called once per frame, from the HUD. Advances the animation and draws whatever it is up to. */
	public static void render(GuiGraphicsExtractor context) {
		drawn = true;
		try {
			draw(context);
		} catch (Throwable error) {
			// Whatever went wrong on screen, the chat line still has to come back, so the roll is
			// abandoned rather than left half drawn forever.
			Raster.discard();
			RoleplayersDice.LOGGER.error("the dice overlay failed and was dropped", error);
			RollDirector.flush();
		}
	}

	private static void draw(GuiGraphicsExtractor context) {
		long now = RollDirector.now();
		RollDirector.advance(now);
		RollShow show = RollDirector.current();
		if (show == null) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return;
		}
		float alpha = show.alpha(now);
		if (alpha <= 0.02f) {
			return;
		}

		// A stratum of our own, over everything the HUD has put down. Without it the hearts and the
		// hotbar are drawn on top of the verdict: within one stratum the game sorts by layer, and the
		// sprites it laid first win over text that lands in the same layer.
		context.nextStratum();

		DiceConfig config = DiceConfig.get();
		int width = client.getWindow().getGuiScaledWidth();
		int height = client.getWindow().getGuiScaledHeight();
		Raster.clip(width, height);

		// Two centres: where the die would sit still, and where it actually is this instant. The words
		// belong to the first – a heading that hops along with the die is a heading nobody can read,
		// and the fidgeting is the die's alone.
		boolean compact = show.compact();
		float restSize = BASE_SIZE * (config.diceSizePercent / 100.0f)
				* (compact ? config.compactSizePercent / 100.0f : 1.0f);
		// Somebody else's roll goes to the right of the screen, out of the way of the chat on one side
		// and of whatever is being played out in the middle – but not against the edge itself. The
		// words under a die are wider than the die is, and a name pressed into the corner cannot be
		// centred under anything.
		float restX = compact
				? Math.max(width * 0.62f, width - Math.max(restSize * 1.7f, 150.0f) - 12.0f)
				: width * 0.5f + config.offsetX;
		float restY = height * 0.5f + config.offsetY;
		// Where the die is and how much room it has, before anything asks to be dragged: the answer
		// depends on both, and the drag happens once a frame rather than once a tick because the hand
		// moves at frame rate.
		DiceGrab.frame(restX, restY, restSize, width, height);
		RollDirector.dragged(now);

		float centerX = restX + show.sway(now);
		float centerY = restY + show.bob(now);
		// And the same for how big it is: the words sit at the die's resting size, not at whatever it
		// has swollen to this frame, or they creep up and down with every breath it takes.
		float size = restSize * show.scale(now);
		int outcomeColor = config.colorOf(show.outcome());

		if (!compact) {
			// The small die leaves the world alone entirely: dimming the screen for a roll that is not
			// yours, in the middle of somebody else's scene, is the rudest thing this mod could do.
			dim(context, width, height, config, alpha);
			flash(context, width, height, show, now, config, outcomeColor, alpha);
		}

		float landed = resultProgress(show, now);
		float glowStrength = alpha * (0.35f + 0.65f * landed) * (show.outcome().isCritical() ? 1.5f : 1.0f);
		// Before it lands the glow is the die's own colour, so a stranger's throw announces itself
		// as one from the moment it appears rather than only once the number is up.
		int haze = Raster.shade(bodyColor(show.roll(), config), 0.85f);

		// Everything the die is made of goes into one buffer and comes out as one picture. Drawn
		// straight to the screen it costs the gui renderer some fifteen thousand rectangles a frame
		// – glow rings, then faces, then edges over them, then every stroke of every numeral, each
		// paid for whether or not anything ends up seeing it – and that is what dropped the frame
		// rate into single figures on a die that is only two hundred pixels across.
		// Only as much of the screen as the die can actually reach. Without the glow that is a much
		// smaller box, and the whole box is scanned pixel by pixel when the picture is cut up.
		int reach = Math.round(size * (config.showGlow ? 2.2f : 1.6f)) + 3;
		Raster.begin(Math.round(centerX) - reach, Math.round(centerY) - reach, reach * 2, reach * 2);
		try {
			if (config.showGlow) {
				Raster.glow(context, centerX, centerY, size * 2.1f,
						landed > 0.0f ? outcomeColor : haze, glowStrength * 0.9f);
			}
			waitRing(context, show, now, centerX, centerY, size, alpha);
			drawDie(context, show, now, centerX, centerY, size, outcomeColor, landed, alpha, config);
		} finally {
			Raster.flush(context);
		}

		if (show.isHeld()) {
			pointer(context, restX + DiceGrab.pointerX(), restY + DiceGrab.pointerY(), alpha);
		}
		drawText(context, client, show, now, restX, restY, restSize, outcomeColor, alpha, config);
	}

	// ── Background ───────────────────────────────────────────────────────────

	private static void dim(GuiGraphicsExtractor context, int width, int height, DiceConfig config, float alpha) {
		if (config.backgroundDim <= 0) {
			return;
		}
		int value = Math.round(config.backgroundDim * 2.55f * alpha);
		if (value > 0) {
			context.fill(0, 0, width, height, (Math.min(255, value) << 24));
		}
	}

	/** The moment of the landing, as a wash of the result's colour that is gone in a quarter second. */
	private static void flash(GuiGraphicsExtractor context, int width, int height, RollShow show, long now,
			DiceConfig config, int outcomeColor, float alpha) {
		if (!config.showFlash) {
			return;
		}
		if (!show.isSettled(now)) {
			return;
		}
		long since = now - show.settledAt();
		if (since > 260L) {
			return;
		}
		float t = 1.0f - since / 260.0f;
		float strength = t * t * (show.outcome().isCritical() ? 0.30f : 0.16f) * alpha;
		int value = Math.round(strength * 255.0f);
		if (value > 0) {
			context.fill(0, 0, width, height, (value << 24) | (outcomeColor & 0xFFFFFF));
		}
	}

	/**
	 * The ring that fills up while a die waits to be thrown.
	 *
	 * <p>Only shown once the wait is half over, and never in automatic mode: a countdown that starts
	 * the instant the die appears turns a moment of anticipation into a deadline.
	 */
	private static void waitRing(GuiGraphicsExtractor context, RollShow show, long now, float centerX,
			float centerY, float size, float alpha) {
		float progress = show.waitProgress(now);
		if (progress < 0.5f) {
			return;
		}
		float shown = (progress - 0.5f) / 0.5f;
		float radius = size * 1.45f;
		int segments = 48;
		int lit = Math.round(segments * shown);
		for (int i = 0; i < lit; i++) {
			double from = -Math.PI / 2 + 2.0 * Math.PI * i / segments;
			double to = -Math.PI / 2 + 2.0 * Math.PI * (i + 0.75) / segments;
			Raster.line(context,
					centerX + (float) Math.cos(from) * radius, centerY + (float) Math.sin(from) * radius,
					centerX + (float) Math.cos(to) * radius, centerY + (float) Math.sin(to) * radius,
					2.0f, Raster.withAlpha(0x66FFFFFF, alpha));
		}
	}

	// ── The die itself ───────────────────────────────────────────────────────

	private static void drawDie(GuiGraphicsExtractor context, RollShow show, long now, float centerX,
			float centerY, float size, int outcomeColor, float landed, float alpha, DiceConfig config) {
		Solid solid = show.solid();
		Quat orientation = show.orientation(now);

		int faces = solid.faceCount();
		int bare = bodyColor(show.roll(), config);
		int body = config.colorDiceByOutcome
				? Raster.mix(bare, lighten(outcomeColor), landed * 0.85f)
				: bare;

		// Painter's algorithm, though for a convex solid with backfaces dropped it only matters for
		// the numbers: the faces themselves cannot overlap. Sorted by hand, because twenty boxed
		// integers and a comparator per frame is more work than the sort itself.
		int[] order = new int[faces];
		float[] depth = new float[faces];
		Vec3[] normals = new Vec3[faces];
		for (int i = 0; i < faces; i++) {
			order[i] = i;
			normals[i] = orientation.rotate(solid.normal(i));
			depth[i] = normals[i].z();
		}
		for (int i = 1; i < faces; i++) {
			int face = order[i];
			int j = i - 1;
			while (j >= 0 && depth[order[j]] > depth[face]) {
				order[j + 1] = order[j];
				j--;
			}
			order[j + 1] = face;
		}

		float[] xs = new float[8];
		float[] ys = new float[8];
		for (int index : order) {
			Vec3 normal = normals[index];
			if (normal.z() <= 0.015f) {
				continue;
			}
			int[] face = solid.face(index);
			for (int i = 0; i < face.length; i++) {
				Vec3 point = orientation.rotate(solid.vertex(face[i]));
				xs[i] = project(centerX, point.x(), point.z(), size, true);
				ys[i] = project(centerY, point.y(), point.z(), size, false);
			}

			float light = 0.42f + 0.58f * Math.max(0.0f, normal.dot(LIGHT));
			// A little extra where the face turns away, which is what makes it read as rounded
			// rather than as a flat plate of colour.
			float rim = (1.0f - normal.z()) * (1.0f - normal.z()) * 0.35f;
			int shaded = Raster.shade(body, Math.min(1.35f, light + rim));
			Raster.polygon(context, xs, ys, face.length, Raster.withAlpha(shaded, alpha));

			if (config.showEdges) {
				int edge = Raster.withAlpha(EDGE, alpha * (0.20f + 0.55f * normal.z()));
				for (int i = 0; i < face.length; i++) {
					int j = (i + 1) % face.length;
					Raster.line(context, xs[i], ys[i], xs[j], ys[j], 1.4f, edge);
				}
			}
		}

		if (config.showFaceNumbers) {
			drawFaceNumbers(context, show, orientation, normals, centerX, centerY, size, alpha,
					outcomeColor, landed, config.numberScale(), config.pipsOnD6);
		}
	}

	/**
	 * The numbers on the faces, engraved into the faces themselves.
	 *
	 * <p>Each number is drawn in its face's own plane: the glyphs are handed a surface built from the
	 * face's centre and its two in-plane axes, turned with the die, so a number leans, foreshortens
	 * and slides away round the edge exactly as the face it is written on does.
	 *
	 * <p>That also settles the size question for good. A number laid into the plane cannot leave the
	 * face any more than the face can leave itself, so it is fitted once, in model space, against the
	 * largest circle the face will hold – and never spills onto a neighbour at any angle.
	 */
	private static void drawFaceNumbers(GuiGraphicsExtractor context, RollShow show, Quat orientation,
			Vec3[] normals, float centerX, float centerY, float size, float alpha, int outcomeColor,
			float landed, float numberScale, boolean pipsEnabled) {
		Solid solid = show.solid();
		for (int index = 0; index < solid.faceCount(); index++) {
			Vec3 normal = normals[index];
			// Edge on there is nothing left to write on, and the strokes degenerate.
			if (normal.z() < FACING_CUTOFF) {
				continue;
			}
			boolean winner = index == show.targetFace() && show.hasLanded();
			int value = show.faceValue(index);
			String text = String.valueOf(value);
			boolean pips = Pips.carries(show.shape(), pipsEnabled, value);
			// One height for every face of the die, worked out once from the widest number on it, so
			// the numerals match each other the way they do on a real die.
			float height = pips ? solid.inradius(index) : show.numberHeight() * numberScale;

			Vec3 center = orientation.rotate(solid.center(index));
			Vec3 right = orientation.rotate(solid.right(index)).times(height);
			Vec3 up = orientation.rotate(solid.up(index)).times(height);
			Digits.Surface face = (u, v, out) -> {
				float x = center.x() + right.x() * u + up.x() * v;
				float y = center.y() + right.y() * u + up.y() * v;
				float z = center.z() + right.z() * u + up.z() * v;
				out[0] = project(centerX, x, z, size, true);
				out[1] = project(centerY, y, z, size, false);
			};

			// Faded in as the face turns towards the viewer, so nothing pops into existence.
			float facing = Math.min(1.0f, (normal.z() - FACING_CUTOFF) / 0.28f);
			int engraved = winner
					? Raster.withAlpha(Raster.mix(ENGRAVING, 0xFF1A1712, landed), alpha)
					: Raster.withAlpha(ENGRAVING, alpha * facing * 0.95f);
			int halo = Raster.withAlpha(lighten(outcomeColor), alpha * 0.75f * landed);

			if (pips) {
				if (winner) {
					Pips.draw(context, value, face, 1.45f, halo);
				}
				Pips.draw(context, value, face, 1.0f, engraved);
				continue;
			}
			if (winner) {
				Digits.draw(context, text, face, 0.30f, halo);
			}
			Digits.draw(context, text, face, winner ? 0.145f : 0.135f, engraved);
			if (Digits.needsUnderline(text)) {
				if (winner) {
					Digits.underline(context, text, face, 0.30f, halo);
				}
				Digits.underline(context, text, face, winner ? 0.145f : 0.135f, engraved);
			}
		}
	}

	/**
	 * What colour this die is before the result touches it.
	 *
	 * <p>By player when the line said who threw it: the same colour, from the same uuid, by the same
	 * arithmetic as Voice Subtitles gives that person's speech. Somebody who talks in pale green
	 * throws pale green dice, and on a square with a dozen people rolling that is worth more than any
	 * heading. Failing that – a server that tags nothing, or a version too old to carry the tag – the
	 * plain two colours, yours and theirs.
	 */
	private static int bodyColor(DiceRoll roll, DiceConfig config) {
		if (byPlayer(roll, config)) {
			return PlayerColors.of(roll.player());
		}
		return config.bodyColorOf(roll.own());
	}

	/** Whether this particular die takes its colour from who threw it. Asked separately for each. */
	private static boolean byPlayer(DiceRoll roll, DiceConfig config) {
		if (roll.player() == null) {
			return false;
		}
		return roll.own() ? config.colorOwnByPlayer : config.colorOthersByPlayer;
	}

	/** Orthographic with a touch of perspective, which is all a die this size needs. */
	private static float project(float center, float value, float z, float size, boolean horizontal) {
		float perspective = 1.0f / (1.0f - z * 0.20f);
		return horizontal
				? center + value * size * perspective
				: center - value * size * perspective;
	}

	/**
	 * The pointer, while a die is in hand.
	 *
	 * <p>Drawn because there is nothing else to see: the game's own cursor is captured and hidden
	 * while playing, and a drag with no pointer is a die that appears to wander. It leads the die
	 * rather than sitting under it – the gap between the two is the drag, and watching the die chase
	 * it is what makes the throw feel like a throw.
	 */
	private static void pointer(GuiGraphicsExtractor context, float x, float y, float alpha) {
		int ring = Raster.withAlpha(0xFFFFF3D0, alpha * 0.75f);
		int core = Raster.withAlpha(0xFFFFFFFF, alpha * 0.9f);
		int segments = 16;
		float radius = 6.0f;
		for (int i = 0; i < segments; i++) {
			double from = 2.0 * Math.PI * i / segments;
			double to = 2.0 * Math.PI * (i + 0.62) / segments;
			Raster.line(context,
					x + (float) Math.cos(from) * radius, y + (float) Math.sin(from) * radius,
					x + (float) Math.cos(to) * radius, y + (float) Math.sin(to) * radius,
					1.6f, ring);
		}
		Raster.disc(context, x, y, 1.6f, core);
	}

	// ── Words ────────────────────────────────────────────────────────────────

	private static void drawText(GuiGraphicsExtractor context, Minecraft client, RollShow show, long now,
			float centerX, float centerY, float size, int outcomeColor, float alpha, DiceConfig config) {
		Font font = client.font;
		DiceRoll roll = show.roll();
		// The heading keeps its place through all of it. It says whose roll this is and what for, and
		// that is as true while the die is being dragged about as it is while the die is in the air;
		// following the die would only mean the name wanders while the reader is trying to read it.
		int middle = Math.round(centerX);

		Component heading = heading(roll, config);
		if (heading != null) {
			// Somebody else's throw is titled in the colour their die is, so the name and the thing
			// on screen agree about whose roll this is.
			int color = byPlayer(roll, config)
					? Raster.mix(PlayerColors.of(roll.player()), 0xFFFFFFFF, 0.25f)
					: (roll.own() ? 0xFFE7DCC4 : Raster.mix(config.bodyColorOf(false), 0xFFFFFFFF, 0.35f));
			int screen = client.getWindow().getGuiScaledWidth();
			int room = Math.max(80, Math.round(screen * config.textWidthPercent / 100.0f));
			// The bottom row keeps the place the single line used to have, and the rest of them grow
			// upwards from it: the gap between the words and the die is what the eye reads them by,
			// and it should not depend on how much somebody typed.
			int bottomRow = Math.round(centerY - size * 1.35f - 22.0f);
			// How far the whole block may come down when the ceiling is what it runs into: onto the
			// top of the die itself, which is worth some four more rows and reads perfectly well –
			// the words carry their own dark halo, and a die is a flat pale shape behind them. Only
			// ever as a last resort, though: the gap above the die is where the heading belongs.
			int lowest = Math.round(centerY - size * 0.35f);
			// Whatever the space cannot hold even then is cut, since a row drawn above the top edge
			// is a row nobody reads.
			int capacity = (lowest - TOP_MARGIN) / ROW_HEIGHT + 1;
			int allowed = Math.max(1, Math.min(config.textMaxRows, capacity));
			List<FormattedCharSequence> rows = wrapped(font, heading, room, allowed);
			int top = bottomRow - (rows.size() - 1) * ROW_HEIGHT;
			if (top < TOP_MARGIN) {
				int slide = Math.min(TOP_MARGIN - top, Math.max(0, lowest - bottomRow));
				top = Math.max(TOP_MARGIN, bottomRow + slide - (rows.size() - 1) * ROW_HEIGHT);
			}
			int y = top;
			for (FormattedCharSequence row : rows) {
				outlined(context, font, row, middle, y, Raster.withAlpha(color, alpha * 0.95f), alpha);
				y += ROW_HEIGHT;
			}
		}

		if (show.isWaiting()) {
			if (config.showHint && !show.compact()) {
				int y = Math.round(centerY + size * 1.35f + 14.0f);
				float pulse = 0.65f + 0.35f * (float) Math.sin(now / 380.0);
				// Both ways of throwing it, while there are two. Nobody discovers a button they can
				// hold by holding every button they are given.
				Component hint = Component.translatable(config.dragToThrow
						? "roleplayersdice.hud.hint.drag"
						: "roleplayersdice.hud.hint");
				outlined(context, font, hint, middle, y,
						Raster.withAlpha(0xFFFFFFFF, alpha * pulse), alpha);
			}
			return;
		}

		// The verdict waits for the die to have finished moving – landed, and walked back to the
		// middle if that is what it does. Announcing the result and then sliding it across the screen
		// underneath itself is the one thing worse than announcing it late.
		if (!show.isSettled(now)) {
			return;
		}
		float appear = RollShow.smoothstep(show.settleProgress(now));
		// Wherever it came to rest. With the walk back that is the middle again; without it, beside
		// the die, which is where it belongs.
		int spot = Math.round(centerX + show.travelX(now));
		int under = Math.round(centerY + show.travelY(now));

		if (config.showOutcomeText) {
			int y = Math.round(under + size * 1.35f + 12.0f - 6.0f * (1.0f - appear));
			Component word = Component.translatable(show.outcome().translationKey());
			int textWidth = font.width(word);
			// A rule either side, so four words of ordinary-sized text still land like a verdict.
			int rule = Math.round(textWidth * 0.5f + 12.0f);
			int ruleColor = Raster.withAlpha(outcomeColor, alpha * appear * 0.75f);
			// Only on a die that has room for them. Beside a small one near the edge of the screen
			// they are the first thing to run off it.
			if (!show.compact()) {
				Raster.line(context, middle - rule - 26.0f, y + 4.0f, middle - rule, y + 4.0f, 1.0f, ruleColor);
				Raster.line(context, middle + rule, y + 4.0f, middle + rule + 26.0f, y + 4.0f, 1.0f, ruleColor);
			}
			outlined(context, font, word, middle, y, Raster.withAlpha(outcomeColor, alpha * appear), alpha);
		}

		if (config.showRollText) {
			int y = Math.round(centerY + size * 1.35f + 26.0f);
			Component line = Component.translatable("roleplayersdice.hud.out_of", roll.roll(), roll.max());
			outlined(context, font, line, middle, y,
					Raster.withAlpha(0xFFD8D0BE, alpha * appear * 0.9f), alpha);
		}
	}

	/**
	 * The line above the die: who is rolling and what for.
	 *
	 * <p>Written {@code Name: what for} when both are known, and as whichever one there is otherwise
	 * – a server that prints no name still gets a heading, and a roll with no stated reason still
	 * says whose it is.
	 */
	@Nullable
	private static Component heading(DiceRoll roll, DiceConfig config) {
		boolean name = config.showRoller && roll.hasRoller();
		boolean about = config.showFlavor && roll.hasFlavor();
		if (name && about) {
			return Component.translatable("roleplayersdice.hud.heading", roll.roller(), roll.flavor());
		}
		if (name) {
			return Component.literal(roll.roller());
		}
		return about ? Component.literal(roll.flavor()) : null;
	}

	/**
	 * The heading broken into rows that fit, with what will not fit cut off.
	 *
	 * <p>Trimmed before it is wrapped rather than after: cutting rows off the bottom of a wrapped
	 * block leaves a sentence that simply stops, while trimming the text first ends it with the
	 * ellipsis that says there was more. The room to trim to is only an estimate – wrapping loses a
	 * little of every row at the word it breaks on – so the row count is still capped afterwards.
	 */
	private static List<FormattedCharSequence> wrapped(Font font, Component heading, int room, int maxRows) {
		Component text = heading;
		String plain = heading.getString();
		int budget = room * maxRows;
		if (font.width(plain) > budget) {
			text = Component.literal(font.plainSubstrByWidth(plain, Math.max(1, budget - font.width(ELLIPSIS)))
					+ ELLIPSIS);
		}
		List<FormattedCharSequence> rows = Labels.wrap(font, text, room);
		return rows.size() > maxRows ? rows.subList(0, maxRows) : rows;
	}

	/**
	 * Centred text with a dark halo, readable over a bright die and over a bright world alike.
	 *
	 * <p>Four offsets rather than the eight of a full ring. Each one is a line of text redrawn – every
	 * letter of it built and turned into vertices again – and on a font whose strokes are upright and
	 * a pixel wide, the four corners of the ring land on top of what the other four already covered.
	 * Halving the text of every frame for nothing anyone can point at is worth doing.
	 */
	private static void outlined(GuiGraphicsExtractor context, Font font, Component text, int centerX,
			int y, int color, float alpha) {
		int x = centred(font.width(text), centerX);
		int halo = Raster.withAlpha(SHADOW_TEXT, alpha * 0.8f);
		Labels.draw(context, font, text, x - 1, y, halo, false);
		Labels.draw(context, font, text, x + 1, y, halo, false);
		Labels.draw(context, font, text, x, y - 1, halo, false);
		Labels.draw(context, font, text, x, y + 1, halo, false);
		Labels.draw(context, font, text, x, y, color, false);
	}

	/** The same, for one row of a wrapped line. Each row is centred on its own, as a title is. */
	private static void outlined(GuiGraphicsExtractor context, Font font, FormattedCharSequence row, int centerX,
			int y, int color, float alpha) {
		int x = centred(font.width(row), centerX);
		int halo = Raster.withAlpha(SHADOW_TEXT, alpha * 0.8f);
		Labels.draw(context, font, row, x - 1, y, halo, false);
		Labels.draw(context, font, row, x + 1, y, halo, false);
		Labels.draw(context, font, row, x, y - 1, halo, false);
		Labels.draw(context, font, row, x, y + 1, halo, false);
		Labels.draw(context, font, row, x, y, color, false);
	}

	/**
	 * Where a line of that width starts if it is to sit under the die and stay on the screen.
	 *
	 * <p>The small die sits against the right edge, and its heading is as long as whatever the
	 * server chose to call the person throwing it.
	 */
	private static int centred(int width, int centerX) {
		int screen = Minecraft.getInstance().getWindow().getGuiScaledWidth();
		return Math.max(2, Math.min(centerX - width / 2, screen - width - 2));
	}

	// ── Odds and ends ────────────────────────────────────────────────────────

	/**
	 * How far into the result, 0 until the die has come to rest and 1 a quarter second after.
	 *
	 * <p>Not the landing. The colour of the outcome, the halo, the flash and the verdict are one
	 * announcement, and a die that lands away from the middle makes that announcement when it gets
	 * there. It carries the number home in its own plain colour and turns the colour of the result
	 * on arrival, alongside the word for it. Where the die stays where it lands the two moments are
	 * the same moment and nothing about this shows.
	 */
	private static float resultProgress(RollShow show, long now) {
		if (!show.isSettled(now)) {
			return 0.0f;
		}
		return Math.min(1.0f, (now - show.settledAt()) / 260.0f);
	}

	/** The outcome colour, pulled towards white so a die tinted with it still looks like a die. */
	private static int lighten(int argb) {
		return Raster.mix(argb, 0xFFFFFFFF, 0.45f);
	}
}
