package com.glamardor.roleplayersdice.roll;

import com.glamardor.roleplayersdice.RoleplayersDice;
import com.glamardor.roleplayersdice.config.DiceConfig;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.regex.Matcher;

/**
 * Catches the result before the chat sees it.
 *
 * <p>The server prints the number the instant it is rolled, which is the one thing that cannot
 * happen: a die that spends two seconds pretending not to know its answer is worth nothing if the
 * answer is already sitting in the chat window behind it. So the line is taken out of the chat as
 * it arrives, kept, and put back – unchanged, in its own colours, with its hover text and its
 * clickable bits intact – when the die has stopped turning.
 *
 * <p>Both kinds of message are watched, because a server can print a roll either way: signed player
 * chat when it goes through the chat channel, and a plain system line when a plugin formats it,
 * which is what a roleplay server almost always does.
 */
public final class ChatInterceptor {

	/** Enough of the line to say what the roll was for, when the command did not say. */
	private static final int FLAVOR_LIMIT = 48;

	private ChatInterceptor() {
	}

	public static void register() {
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			// The action bar is not the chat, and nothing is held back up there.
			return overlay || allow(message);
		});
		ClientReceiveMessageEvents.ALLOW_CHAT.register(
				(message, signedMessage, sender, params, receptionTimestamp) -> allow(message));
	}

	private static boolean allow(Component message) {
		try {
			return consider(message);
		} catch (Throwable error) {
			// A message from a server must never be able to take the chat down with it.
			RoleplayersDice.LOGGER.warn("could not read an incoming message", error);
			return true;
		}
	}

	private static boolean consider(Component message) {
		DiceConfig config = DiceConfig.get();
		if (!config.enabled) {
			return true;
		}
		String plain = message.getString();
		Matcher matcher = config.pattern().matcher(plain);
		if (!matcher.find() || matcher.groupCount() < 2) {
			return true;
		}
		int rolled = number(matcher.group(1));
		int max = number(matcher.group(2));
		if (max == Integer.MIN_VALUE || rolled == Integer.MIN_VALUE) {
			return true;
		}

		PendingCommands.Sent sent = PendingCommands.claim(max);
		boolean own = sent != null;
		if (!own && !config.animateOthers) {
			return true;
		}
		// Behind enough rolls already: the rest go through as ordinary chat rather than pile up
		// behind an animation nobody is going to sit through.
		if (RollDirector.isFull()) {
			return true;
		}

		String[] who = split(message, plain, matcher, own ? sent.flavor() : null);
		boolean hide = config.hideOriginalMessage;
		RollDirector.enqueue(DiceRoll.of(rolled, max, who[0], who[1], hide ? message : null, own,
				own ? Throwers.self() : Throwers.of(message, who[0])));
		return !hide;
	}

	/**
	 * Pulls the thrower's name and what they were rolling for out of the line.
	 *
	 * <p>Everything in front of the brackets is the server's own wording, usually the character's
	 * name followed by the skill, run together with nothing to separate them. Three ways of telling
	 * them apart, in order of how much they can be trusted:
	 *
	 * <ol>
	 * <li>Your own roll, where the command said what it was for. The line ends in exactly those
	 *     words, so what comes before them is the name, exactly as the server writes it.</li>
	 * <li>Somebody else's roll on a server that tags its messages. Roleplay plugins habitually
	 *     attach a show_entity hover to the name – the tooltip you get pointing at it – and that
	 *     hover carries a uuid, so the name can be read out of the player list and taken off the
	 *     front of the line, leaving the skill.</li>
	 * <li>Neither. Then the whole prefix is treated as the name, because a name with the skill stuck
	 *     to it still reads, and a skill printed as though it were somebody's name does not.</li>
	 * </ol>
	 *
	 * @return {@code {name, flavor}}, either of which may be empty
	 */
	private static String[] split(Component message, String plain, Matcher matcher,
			@Nullable String commandFlavor) {
		String before = plain.substring(0, matcher.start()).trim();
		// Drop a trailing colon or dash the server used to introduce the number.
		while (!before.isEmpty() && ":-–>".indexOf(before.charAt(before.length() - 1)) >= 0) {
			before = before.substring(0, before.length() - 1).trim();
		}

		if (commandFlavor != null && !commandFlavor.isBlank()) {
			String tail = commandFlavor.trim();
			if (before.regionMatches(true, before.length() - tail.length(), tail, 0, tail.length())) {
				return new String[]{trimName(before.substring(0, before.length() - tail.length())), tail};
			}
			return new String[]{trimName(before), tail};
		}

		String known = HoverNames.find(message);
		if (known != null && !known.isBlank()) {
			String needle = known.trim();
			int at = before.toLowerCase(Locale.ROOT).indexOf(needle.toLowerCase(Locale.ROOT));
			if (at >= 0) {
				String rest = (before.substring(0, at) + " "
						+ before.substring(at + needle.length())).trim();
				return new String[]{needle, clip(rest)};
			}
			return new String[]{needle, clip(before)};
		}
		return new String[]{trimName(before), ""};
	}

	private static String trimName(String name) {
		String trimmed = name.trim();
		while (!trimmed.isEmpty() && ":-–>,".indexOf(trimmed.charAt(trimmed.length() - 1)) >= 0) {
			trimmed = trimmed.substring(0, trimmed.length() - 1).trim();
		}
		return clip(trimmed);
	}

	private static String clip(String text) {
		return text.length() > FLAVOR_LIMIT ? text.substring(0, FLAVOR_LIMIT).trim() : text;
	}

	private static int number(String text) {
		try {
			return Integer.parseInt(text.trim());
		} catch (NumberFormatException error) {
			// A number too long for an int is not a roll anybody made.
			return Integer.MIN_VALUE;
		}
	}
}
