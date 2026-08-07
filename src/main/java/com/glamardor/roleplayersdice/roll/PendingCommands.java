package com.glamardor.roleplayersdice.roll;

import com.glamardor.roleplayersdice.config.DiceConfig;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Remembers the roll commands this client has sent, so their answers can be recognised.
 *
 * <p>This is the whole of how the mod knows a line of chat is yours. Nothing is asked of the
 * server, no packet is added, and the command itself is neither intercepted nor rewritten: it goes
 * out exactly as typed, and a note of it is kept here for a few seconds.
 *
 * <p>The note carries the size of the die, which is what makes the match reliable on a busy server
 * where three other people rolled in the same second – theirs are out of different numbers.
 */
public final class PendingCommands {

	/** {@code 20}, {@code d20}, {@code 2d6}, {@code к20} – the ways a die gets written down. */
	private static final Pattern DIE = Pattern.compile("^(\\d*)[dдк](\\d+)$",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	private static final Deque<Sent> SENT = new ArrayDeque<>();

	/** A roll command that has gone to the server and not yet been answered. */
	public record Sent(int max, String flavor, long at) {
	}

	private PendingCommands() {
	}

	/**
	 * Notes a command on its way out.
	 *
	 * @param command the text after the slash, as the game sends it
	 */
	public static void note(String command) {
		DiceConfig config = DiceConfig.get();
		if (!config.enabled || !config.isRollCommand(command)) {
			return;
		}
		String rest = command.trim();
		int space = rest.indexOf(' ');
		rest = space < 0 ? "" : rest.substring(space + 1).trim();

		int max = -1;
		StringBuilder flavor = new StringBuilder();
		for (String word : rest.split("\\s+")) {
			if (word.isEmpty()) {
				continue;
			}
			if (max < 0) {
				int parsed = readDie(word);
				if (parsed > 0) {
					max = parsed;
					continue;
				}
			}
			if (!flavor.isEmpty()) {
				flavor.append(' ');
			}
			flavor.append(word);
		}

		synchronized (SENT) {
			forget(config);
			SENT.addLast(new Sent(max, flavor.toString(), System.currentTimeMillis()));
		}
	}

	/**
	 * Claims the note that this result answers, if there is one.
	 *
	 * @return the command that asked for this roll, or {@code null} when nothing matches – which
	 *         means somebody else rolled it
	 */
	@Nullable
	public static Sent claim(int max) {
		DiceConfig config = DiceConfig.get();
		synchronized (SENT) {
			forget(config);
			// Oldest first: on a double roll the first answer belongs to the first command.
			for (java.util.Iterator<Sent> iterator = SENT.iterator(); iterator.hasNext(); ) {
				Sent sent = iterator.next();
				if (matches(sent, max, config)) {
					iterator.remove();
					return sent;
				}
			}
		}
		return null;
	}

	private static boolean matches(Sent sent, int max, DiceConfig config) {
		if (sent.max() < 0) {
			// The command named no die – "/dice" on its own, with the server picking – so the size
			// in the answer cannot be checked against anything and any answer will do.
			return true;
		}
		return !config.requireMaxMatch || sent.max() == max;
	}

	/** Drops notes too old to be answered; called under the lock, before anything reads the queue. */
	private static void forget(DiceConfig config) {
		long cutoff = System.currentTimeMillis() - config.matchWindowMs;
		while (!SENT.isEmpty() && SENT.peekFirst().at() < cutoff) {
			SENT.removeFirst();
		}
	}

	/** Wipes the slate on disconnect, so a stale note cannot claim the first roll on the next server. */
	public static void clear() {
		synchronized (SENT) {
			SENT.clear();
		}
	}

	/** @return the size of the die {@code word} describes, or -1 if it describes none */
	private static int readDie(String word) {
		String token = word.toLowerCase(Locale.ROOT);
		try {
			int plain = Integer.parseInt(token);
			return plain > 0 ? plain : -1;
		} catch (NumberFormatException ignored) {
			// Not a bare number, so try the d-notation below.
		}
		Matcher matcher = DIE.matcher(token);
		if (!matcher.matches()) {
			return -1;
		}
		try {
			int count = matcher.group(1).isEmpty() ? 1 : Integer.parseInt(matcher.group(1));
			int faces = Integer.parseInt(matcher.group(2));
			// Several dice at once are printed by the server as one total out of their sum.
			return count > 0 && faces > 0 ? count * faces : -1;
		} catch (NumberFormatException ignored) {
			return -1;
		}
	}
}
