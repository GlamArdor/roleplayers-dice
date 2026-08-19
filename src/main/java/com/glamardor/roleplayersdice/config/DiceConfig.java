package com.glamardor.roleplayersdice.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.glamardor.roleplayersdice.roll.RollOutcome;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Plain settings holder, kept as JSON in the game's config directory.
 *
 * <p>Free of Cloth Config and Mod Menu types on purpose: both are optional, and the mod has to run
 * with neither installed.
 */
public class DiceConfig {

	// ── General ──────────────────────────────────────────────────────────────

	/** Master switch. Off means the chat line simply arrives, as it did before the mod. */
	public boolean enabled = true;

	/**
	 * Throws the die without waiting to be told to.
	 *
	 * <p>Off by default, because the click is half of what makes the moment: the number is already
	 * decided when the die appears, and pressing the button is what makes it feel like it is not.
	 */
	public boolean autoRoll = false;

	/** With {@link #autoRoll} on, how long the die hangs there before it goes. */
	public int autoRollDelayMs = 600;

	/**
	 * How long a die waits for a click before throwing itself anyway.
	 *
	 * <p>There is no setting for "wait forever" and there should not be: the chat line is being held
	 * back until the animation ends, and a player who alt-tabbed must still get their result.
	 */
	public int clickTimeoutMs = 12000;

	/** Second click cuts the spin short and shows the number now. */
	public boolean skipOnClick = true;

	/**
	 * Escape calls the whole thing off: the die goes at once and the chat line arrives immediately.
	 *
	 * <p>The game menu does not open on that press, which is the point – the key you already reach
	 * for to get out of something gets you out of this.
	 */
	public boolean dismissOnEscape = true;

	/**
	 * Being hit takes the die off the screen instantly.
	 *
	 * <p>A die is a modal object in front of your face, and somebody who has just been jumped needs
	 * to see the person doing it, not a d20.
	 */
	public boolean dismissOnDamage = true;

	/**
	 * Swallows the click that throws the die, so it does not also swing the sword in your hand.
	 *
	 * <p>Only ever the clicks the die itself uses, and only while one is on screen.
	 */
	public boolean blockClicks = true;

	/**
	 * Holds the server's line back until the die has landed, then prints it.
	 *
	 * <p>Turning this off leaves the chat exactly as the server sent it and plays the animation
	 * alongside – for anyone who finds a rewritten chat log more confusing than a spoiled result.
	 */
	public boolean hideOriginalMessage = true;

	/** Animate other people's rolls too, not only your own. */
	public boolean animateOthers = false;

	/** How many rolls may queue up behind the one on screen before the rest are let straight through. */
	public int maxQueued = 3;

	// ── Detection ────────────────────────────────────────────────────────────

	/**
	 * The commands that mean "I am rolling".
	 *
	 * <p>Nothing is registered client side and nothing is intercepted on the way out: the command
	 * goes to the server untouched, exactly as typed, and the mod only notes that it went. Any
	 * server-side syntax, any completion, any permission check keeps working.
	 */
	public List<String> commandNames = new ArrayList<>(List.of("dice", "roll", "кубик", "бросок"));

	/**
	 * How the printed result is recognised, as a regular expression with two capture groups: the
	 * number rolled and the size of the die.
	 *
	 * <p>The default reads {@code [13 из 20]}, {@code [13 of 20]}, {@code [13 out of 20]} and
	 * {@code [13/20]}, which is the shape every roleplay plugin seems to have converged on.
	 * {@code out of} comes before {@code of} in the alternation on purpose: the choices are tried in
	 * the order they are written, and {@code of} on its own would fail on {@code 13 out of 20} – the
	 * separator has to begin where the number left off, and there it begins with {@code out}.
	 */
	public String resultPattern = "\\[\\s*(-?\\d+)\\s*(?:из|out\\s+of|of|/)\\s*(-?\\d+)\\s*]";

	/** How long after the command a line may still be its answer. */
	public int matchWindowMs = 6000;

	/**
	 * Requires the die size in the line to match the one that was asked for.
	 *
	 * <p>This is what keeps somebody else's roll, arriving in the same second on a busy square, from
	 * being animated as yours.
	 */
	public boolean requireMaxMatch = true;

	// ── Reading the number ───────────────────────────────────────────────────

	/** At or above this share of the die, the roll succeeded. */
	public int successFromPercent = 50;

	/** At or above this share of the die, the roll is a triumph. 100 means only the top face. */
	public int criticalSuccessFromPercent = 100;

	/** At or below this number, the roll is a fumble. Zero switches fumbles off. */
	public int criticalFailureUpTo = 1;

	// ── The die ──────────────────────────────────────────────────────────────

	public DiceShape shape = DiceShape.AUTO;

	/** Size of the die on screen, as a percentage of the default. */
	public int diceSizePercent = 100;

	/**
	 * Where the die sits, as a nudge from the middle of the screen, in gui pixels.
	 *
	 * <p>Wide enough on both axes to put it in a corner if that is where it is wanted – a die in the
	 * middle of the screen is in the way of the world on a server where people are also talking, and
	 * whose corner is free depends on which other mods are on screen.
	 */
	public int offsetX = 0;

	public int offsetY = -12;

	/** Rolling numbers on the faces while it spins, the way a real die is readable in the air. */
	public boolean showFaceNumbers = true;

	/** A six sided die carries pips rather than numerals, the way an ordinary die does. */
	public boolean pipsOnD6 = true;

	/** Draws the edges of the solid on top of its faces. */
	public boolean showEdges = true;

	/**
	 * The halo around the die.
	 *
	 * <p>Also the cheapest thing to give up. It is a soft gradient a hundred pixels across, and a
	 * gradient is the most expensive shape there is to say in rectangles: turning it off takes about
	 * a third of the frame's rectangles with it, and turning off the edges as well takes half.
	 */
	public boolean showGlow = true;

	/** Tints the die itself with the colour of the result once it has landed. */
	public boolean colorDiceByOutcome = true;

	/**
	 * Dice take their colour from who threw them, worked out from that player's uuid.
	 *
	 * <p>The same colour, by the same arithmetic, that Voice Subtitles gives that person's speech, so
	 * the two mods agree about who is who. Asked separately for your own dice and for everybody
	 * else's, because those are not the same question: other people's colours are how you tell them
	 * apart, and your own is simply what your dice look like. Either way it falls back to the plain
	 * two colours below when the server says nothing about whose roll it is.
	 */
	public boolean colorOwnByPlayer = true;

	public boolean colorOthersByPlayer = true;

	/** Somebody else's roll is shown small, against the right edge, and throws itself. */
	public boolean compactOthers = true;

	/** How big that small die is, against the ordinary one. */
	public int compactSizePercent = 55;

	/**
	 * Holding the button takes the die in hand instead of throwing it.
	 *
	 * <p>The view stops turning, a pointer appears, the die follows it, and letting go throws it the
	 * way the hand was going. A plain tap still throws it as it always did. Off, the button only ever
	 * throws.
	 */
	public boolean dragToThrow = true;

	/** How far the die travels for a given movement of the mouse, against the default. */
	public int dragSensitivityPercent = 100;

	/**
	 * A die waiting to be thrown hops and shivers instead of merely drifting.
	 *
	 * <p>It is impatience, and it is doing a job: the die is waiting for a click, and something that
	 * moves asks to be clicked in a way something that hangs there does not. It grows a little more
	 * restless the longer it is ignored, and stops the moment the die is thrown.
	 */
	public boolean fidget = true;

	// ── Timing ───────────────────────────────────────────────────────────────

	public int fadeInMs = 300;

	/** How long the die is in the air, from the throw to the landing. */
	public int spinMs = 1700;

	/** How long the result stays up once it has landed. */
	public int holdMs = 2200;

	public int fadeOutMs = 500;

	// ── Presentation ─────────────────────────────────────────────────────────

	/** How dark the world goes behind the die, as a percentage. Zero leaves it alone. */
	public int backgroundDim = 45;

	/** The flash of colour at the moment the number appears. */
	public boolean showFlash = true;

	/** The four words: fumble, failure, success, triumph. */
	public boolean showOutcomeText = true;

	/** The number underneath, as the server wrote it: 13 из 20. */
	public boolean showRollText = true;

	/** What the roll was for, taken from the command: сила удара. */
	public boolean showFlavor = true;

	/** Who threw it, as the server named them, in front of what it was for. */
	public boolean showRoller = true;

	/** The "left click to roll" line under a die that is waiting. */
	public boolean showHint = true;

	/**
	 * How wide the line above the die may get, as a percentage of the screen.
	 *
	 * <p>Whatever the roll was for is typed by a person, and a person will type a paragraph. Written
	 * as one line it ran off both edges of the screen and took the name with it; kept inside a box
	 * this wide it wraps, and the words stay where they can be read.
	 */
	public int textWidthPercent = 55;

	/**
	 * How many rows that line may take before the rest is cut off with an ellipsis.
	 *
	 * <p>There has to be a limit: the die sits in the middle of the screen and the heading grows
	 * upwards from it, so a long enough paragraph would climb straight out of the top.
	 */
	public int textMaxRows = 3;

	/**
	 * Size of the numbers engraved on the die, as a percentage.
	 *
	 * <p>Only the numbers: they are drawn as line work and can be any size at all, while the four
	 * words underneath are the game's own text and come out at the size the game draws text.
	 */
	public int numberScalePercent = 100;

	// ── Colours ──────────────────────────────────────────────────────────────

	/**
	 * The colour of the die itself, before a result tints it.
	 *
	 * <p>Two of them, because on a busy square it matters at a glance whose throw is on screen: your
	 * own dice are bone, everybody else's are a cold blue-grey.
	 */
	public String ownDiceColor = "#E9E2CE";

	public String othersDiceColor = "#AFC4E4";

	/** Use the four colours below instead of the built-in ones. */
	public boolean customColors = false;

	public String criticalFailureColor = hex(RollOutcome.CRITICAL_FAILURE.defaultColor());
	public String failureColor = hex(RollOutcome.FAILURE.defaultColor());
	public String successColor = hex(RollOutcome.SUCCESS.defaultColor());
	public String criticalSuccessColor = hex(RollOutcome.CRITICAL_SUCCESS.defaultColor());

	// ── Sound ────────────────────────────────────────────────────────────────

	public boolean sounds = true;

	public int soundVolumePercent = 70;

	// ── Bookkeeping ──────────────────────────────────────────────────────────

	/**
	 * Deliberately starts at zero rather than at the current version: Gson runs the field
	 * initialisers and then overwrites only what the file actually contains, so a default of
	 * "current" would mark every old file as already migrated.
	 */
	public int configVersion = 0;

	private static final int CURRENT_VERSION = 2;

	/** The pattern shipped as the default before {@code out of} was added to it. */
	private static final String PATTERN_V1 = "\\[\\s*(-?\\d+)\\s*(?:из|of|/)\\s*(-?\\d+)\\s*]";

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path PATH =
			FabricLoader.getInstance().getConfigDir().resolve("roleplayers_dice.json");

	private static DiceConfig instance;

	/** The compiled form of {@link #resultPattern}, rebuilt whenever the string changes. */
	private transient Pattern compiled;
	private transient String compiledFrom;

	public static DiceConfig get() {
		if (instance == null) {
			load();
		}
		return instance;
	}

	public static void load() {
		DiceConfig loaded = null;
		try {
			if (Files.exists(PATH)) {
				try (Reader reader = Files.newBufferedReader(PATH)) {
					loaded = GSON.fromJson(reader, DiceConfig.class);
				}
			}
		} catch (Exception ignored) {
			loaded = null;
		}
		instance = loaded != null ? loaded : new DiceConfig();
		instance.sanitize();
		save();
	}

	public static void save() {
		if (instance == null) {
			instance = new DiceConfig();
		}
		instance.sanitize();
		try {
			Files.createDirectories(PATH.getParent());
			try (Writer writer = Files.newBufferedWriter(PATH)) {
				GSON.toJson(instance, writer);
			}
		} catch (Exception ignored) {
		}
	}

	/** Fills in anything a hand-edited or older file left null or out of range. */
	private void sanitize() {
		if (configVersion < CURRENT_VERSION) {
			// A file still carrying the old default gets the new one. Only the untouched default is
			// replaced: a pattern somebody wrote for their own server is theirs, and a version bump is
			// no reason to throw it away.
			if (configVersion < 2 && PATTERN_V1.equals(resultPattern)) {
				resultPattern = new DiceConfig().resultPattern;
			}
			configVersion = CURRENT_VERSION;
		}
		if (shape == null) shape = DiceShape.AUTO;
		if (commandNames == null) commandNames = new ArrayList<>(List.of("dice", "roll"));
		if (resultPattern == null || resultPattern.isBlank()) {
			resultPattern = new DiceConfig().resultPattern;
		}
		if (ownDiceColor == null) ownDiceColor = new DiceConfig().ownDiceColor;
		if (othersDiceColor == null) othersDiceColor = new DiceConfig().othersDiceColor;
		if (criticalFailureColor == null) criticalFailureColor = hex(RollOutcome.CRITICAL_FAILURE.defaultColor());
		if (failureColor == null) failureColor = hex(RollOutcome.FAILURE.defaultColor());
		if (successColor == null) successColor = hex(RollOutcome.SUCCESS.defaultColor());
		if (criticalSuccessColor == null) criticalSuccessColor = hex(RollOutcome.CRITICAL_SUCCESS.defaultColor());

		autoRollDelayMs = clamp(autoRollDelayMs, 0, 5000);
		clickTimeoutMs = clamp(clickTimeoutMs, 1000, 60000);
		maxQueued = clamp(maxQueued, 1, 20);
		matchWindowMs = clamp(matchWindowMs, 500, 30000);
		successFromPercent = clamp(successFromPercent, 0, 100);
		criticalSuccessFromPercent = clamp(criticalSuccessFromPercent, 1, 100);
		criticalFailureUpTo = clamp(criticalFailureUpTo, 0, 1000);
		diceSizePercent = clamp(diceSizePercent, 40, 300);
		offsetY = clamp(offsetY, -200, 200);
		fadeInMs = clamp(fadeInMs, 0, 3000);
		spinMs = clamp(spinMs, 300, 10000);
		holdMs = clamp(holdMs, 200, 15000);
		fadeOutMs = clamp(fadeOutMs, 0, 3000);
		backgroundDim = clamp(backgroundDim, 0, 100);
		numberScalePercent = clamp(numberScalePercent, 50, 250);
		textWidthPercent = clamp(textWidthPercent, 20, 100);
		textMaxRows = clamp(textMaxRows, 1, 8);
		soundVolumePercent = clamp(soundVolumePercent, 0, 200);
	}

	/**
	 * The pattern that finds a result in a line of chat.
	 *
	 * <p>A pattern typed by hand can be nonsense, and a nonsense pattern must not take the chat with
	 * it, so a failed compile falls back to the default one.
	 */
	public Pattern pattern() {
		if (compiled != null && resultPattern.equals(compiledFrom)) {
			return compiled;
		}
		compiledFrom = resultPattern;
		try {
			compiled = Pattern.compile(resultPattern, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
		} catch (PatternSyntaxException error) {
			compiled = Pattern.compile(new DiceConfig().resultPattern,
					Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
		}
		return compiled;
	}

	/** @return true when {@code command} – the text after the slash – is one of ours. */
	public boolean isRollCommand(String command) {
		String name = command.trim();
		int space = name.indexOf(' ');
		if (space >= 0) {
			name = name.substring(0, space);
		}
		// Servers vary on whether the roll lives under a namespace; both spellings count.
		int colon = name.lastIndexOf(':');
		if (colon >= 0) {
			name = name.substring(colon + 1);
		}
		String lower = name.toLowerCase(Locale.ROOT);
		for (String candidate : commandNames) {
			if (candidate != null && lower.equals(candidate.trim().toLowerCase(Locale.ROOT))) {
				return true;
			}
		}
		return false;
	}

	/** The body colour of a die, which is how whose throw it is reads before a word is drawn. */
	public int bodyColorOf(boolean own) {
		return own
				? parseColor(ownDiceColor, 0xFFE9E2CE)
				: parseColor(othersDiceColor, 0xFFAFC4E4);
	}

	public int colorOf(RollOutcome outcome) {
		if (!customColors) {
			return outcome.defaultColor();
		}
		return parseColor(switch (outcome) {
			case CRITICAL_FAILURE -> criticalFailureColor;
			case FAILURE -> failureColor;
			case SUCCESS -> successColor;
			case CRITICAL_SUCCESS -> criticalSuccessColor;
		}, outcome.defaultColor());
	}

	public void setColorOf(RollOutcome outcome, int argb) {
		String value = hex(argb);
		switch (outcome) {
			case CRITICAL_FAILURE -> criticalFailureColor = value;
			case FAILURE -> failureColor = value;
			case SUCCESS -> successColor = value;
			case CRITICAL_SUCCESS -> criticalSuccessColor = value;
		}
	}

	/** Kept as text in the file so it can be read and edited by hand; opaque whatever was written. */
	public static int parseColor(String value, int fallback) {
		if (value == null) {
			return fallback;
		}
		String digits = value.trim();
		if (digits.startsWith("#")) {
			digits = digits.substring(1);
		} else if (digits.startsWith("0x") || digits.startsWith("0X")) {
			digits = digits.substring(2);
		}
		try {
			long parsed = Long.parseLong(digits, 16);
			return 0xFF000000 | (int) (parsed & 0xFFFFFF);
		} catch (NumberFormatException error) {
			return fallback;
		}
	}

	public static String hex(int argb) {
		return String.format("#%06X", argb & 0xFFFFFF);
	}

	public float volume() {
		return soundVolumePercent / 100.0f;
	}

	public float numberScale() {
		return numberScalePercent / 100.0f;
	}

	private static int clamp(int value, int min, int max) {
		return value < min ? min : Math.min(value, max);
	}

	/** Puts every setting back to its default, in place. */
	public void resetToDefaults() {
		copyInto(new DiceConfig(), this);
		save();
	}

	/** Copies every public field across, duplicating lists rather than sharing them. */
	public static void copyInto(DiceConfig from, DiceConfig to) {
		for (Field field : DiceConfig.class.getFields()) {
			if (Modifier.isStatic(field.getModifiers())) {
				continue;
			}
			try {
				Object value = field.get(from);
				if (value instanceof List<?> list) {
					value = new ArrayList<>(list);
				}
				field.set(to, value);
			} catch (IllegalAccessException ignored) {
			}
		}
	}

	/** @return a detached copy, for previewing edits that can still be discarded. */
	public DiceConfig copy() {
		DiceConfig copy = new DiceConfig();
		copyInto(this, copy);
		return copy;
	}
}
