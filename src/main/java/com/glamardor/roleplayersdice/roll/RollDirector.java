package com.glamardor.roleplayersdice.roll;

import com.glamardor.roleplayersdice.RoleplayersDice;
import com.glamardor.roleplayersdice.config.DiceConfig;
import com.glamardor.roleplayersdice.render.DiceOverlay;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;

/**
 * Runs the rolls, one at a time, and gives the chat back what it was holding.
 *
 * <p>Two promises are kept here, and they are the ones that make hiding a chat line safe at all.
 * Every held message is printed exactly once, in the order it arrived, whatever happens to the
 * animation – clicked, skipped, timed out, interrupted by a disconnect. And nothing waits forever:
 * a roll that cannot be shown is not queued, it is released on the spot.
 */
public final class RollDirector {

	/** A breath between one die leaving and the next arriving, so a double roll reads as two. */
	private static final long GAP_MS = 220L;

	private static final Deque<DiceRoll> QUEUE = new ArrayDeque<>();
	private static final Random DEMO = new Random();

	@Nullable
	private static RollShow current;
	private static long nextAllowedAt;
	private static long lastClickAt;
	private static boolean mouseHooked;

	private RollDirector() {
	}

	public static long now() {
		return System.nanoTime() / 1_000_000L;
	}

	@Nullable
	public static RollShow current() {
		return current;
	}

	public static boolean isShowing() {
		return current != null && !current.isDone();
	}

	/** @return true when the queue is too long to add to; the caller then leaves the line alone */
	public static boolean isFull() {
		return QUEUE.size() >= DiceConfig.get().maxQueued;
	}

	public static void enqueue(DiceRoll roll) {
		QUEUE.addLast(roll);
		advance(now());
	}

	/** Called every client tick, and again before every frame, so phases never lag behind. */
	public static void advance(long now) {
		if (current != null) {
			current.update(now);
			if (current.isDone()) {
				release(current.roll());
				current = null;
				nextAllowedAt = now + GAP_MS;
			}
		}
		if (current == null && !QUEUE.isEmpty() && now >= nextAllowedAt) {
			if (!canShow()) {
				// No world to draw over: print what is queued rather than sit on it.
				flush();
				return;
			}
			current = new RollShow(QUEUE.pollFirst(), DiceConfig.get(), now);
			Sounds.appear();
		}
	}

	/**
	 * Passes a click to the die.
	 *
	 * @return true when the die used it, and the game should not also swing whatever is in hand
	 */
	public static boolean click() {
		if (current == null || current.isDone()) {
			return false;
		}
		long now = now();
		lastClickAt = now;
		boolean used = current.click(now);
		advance(now);
		// Even a click the die had no use for is swallowed while it is on screen, if asked: the
		// player is looking at a die, not at the world behind it.
		return used || DiceConfig.get().blockClicks;
	}

	/**
	 * The left button going down or coming up.
	 *
	 * <p>Down on a waiting die takes hold of it rather than throwing it: the mouse comes off the
	 * camera, the pointer appears, and the die follows. Up throws it the way the hand was going – or,
	 * if the hand did not go anywhere, throws it exactly as a plain click always did.
	 *
	 * <p>Safe to call more than once for the same press. Both the mouse hook and the attack key watch
	 * the button, because neither works on every version in the range, and this sorts out the overlap.
	 *
	 * @return true when the die took the press and the world should not also get it
	 */
	public static boolean pointer(boolean down) {
		long now = now();
		if (!down) {
			if (DiceGrab.active() && current != null) {
				DiceGrab.end(now, current);
				advance(now);
			} else {
				DiceGrab.cancel();
			}
			return false;
		}
		if (current == null || current.isDone()) {
			return false;
		}
		lastClickAt = now;
		if (current.isWaiting() && DiceConfig.get().dragToThrow) {
			if (!DiceGrab.active()) {
				DiceGrab.begin(now);
			}
			return true;
		}
		// Not a die waiting to be thrown: the press is an ordinary click, hurrying the spin along or
		// dismissing the result.
		boolean used = current.click(now);
		advance(now);
		return used || DiceConfig.get().blockClicks;
	}

	/** Drags whatever is held along behind the pointer. Called once a frame, from the overlay. */
	public static void dragged(long now) {
		if (DiceGrab.active() && current != null && current.isWaiting()) {
			DiceGrab.follow(now, current);
		} else if (DiceGrab.active()) {
			DiceGrab.cancel();
		}
	}

	/**
	 * Whether the mouse hook is live on this version.
	 *
	 * <p>Asked because the two routes to the button cannot both be trusted at once. Where the hook
	 * applies it swallows the press, which means the attack key never registers as held – so the key
	 * looks released the whole time a die is being dragged, and watching it would drop the die a
	 * twentieth of a second after picking it up. Where the hook does not apply, the key is all there
	 * is.
	 */
	public static boolean mouseHooked() {
		return mouseHooked;
	}

	public static void noticeMouse() {
		mouseHooked = true;
	}

	/** True while a click would be taken by the die rather than by the world. */
	public static boolean wantsClicks() {
		return isShowing() && DiceConfig.get().blockClicks;
	}

	/**
	 * The same click, noticed through the attack key instead of the mouse.
	 *
	 * <p>The way in on versions where the mouse hook cannot apply. It cannot swallow the click –
	 * by the time a key binding has registered, the swing is already on its way – but it does mean
	 * the die is still thrown by clicking rather than only by running out of patience.
	 *
	 * <p>Ignored when the mouse hook has just handled the same press, which is what keeps one click
	 * from counting twice on versions where both routes are live.
	 */
	public static void clickFromKeyBinding() {
		long now = now();
		if (now - lastClickAt < 80L) {
			return;
		}
		pointer(true);
	}

	private static boolean canShow() {
		MinecraftClient client = MinecraftClient.getInstance();
		// No hook means no die: the overlay is drawn from the HUD, and if that hook never applied
		// there would be nothing on screen to release the chat line.
		return client.world != null && client.player != null && DiceOverlay.hasDrawn();
	}

	/**
	 * Calls the whole thing off: the die goes now and every line it was holding is printed at once.
	 *
	 * <p>For escape and for taking damage. Both mean the same thing – whatever is happening is more
	 * urgent than an animation – so both end it the same way, with the result in the chat where it
	 * would have been anyway.
	 *
	 * @return true when there was something to dismiss
	 */
	public static boolean dismiss() {
		if (!isShowing() && QUEUE.isEmpty()) {
			return false;
		}
		flush();
		nextAllowedAt = now() + GAP_MS;
		return true;
	}

	/** Prints everything still held, in order, and forgets the animation. Used on disconnect. */
	public static void flush() {
		if (current != null) {
			release(current.roll());
			current = null;
		}
		while (!QUEUE.isEmpty()) {
			release(QUEUE.pollFirst());
		}
	}

	/** What the server calls this player, which on a roleplay server is their character's name. */
	public static String playerName() {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.player == null) {
			return "";
		}
		return client.player.getDisplayName() != null
				? client.player.getDisplayName().getString()
				: client.player.getName().getString();
	}

	private static void release(DiceRoll roll) {
		Text message = roll.message();
		if (message == null) {
			return;
		}
		try {
			MinecraftClient client = MinecraftClient.getInstance();
			client.inGameHud.getChatHud().addMessage(message);
		} catch (Throwable error) {
			// Holding a line back and then failing to print it is the one unforgivable failure
			// here, so it is loud in the log rather than silent.
			RoleplayersDice.LOGGER.error("could not print a held chat line", error);
		}
	}

	/**
	 * Somebody else's roll, invented, so that what other people's rolls look like can be seen
	 * without waiting for other people to roll.
	 *
	 * <p>The uuid is made from the name, which is not that player's real one and is not meant to be:
	 * it is stable, so the same name always comes back the same colour, and different names come back
	 * different, which is the thing being looked at.
	 */
	public static void rehearse(int rolled, int max, String name) {
		current = null;
		QUEUE.clear();
		nextAllowedAt = 0L;
		java.util.UUID pretend = java.util.UUID.nameUUIDFromBytes(
				name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
		enqueue(DiceRoll.rehearsal(rolled, max, name,
				Text.translatable("roleplayersdice.demo.flavor").getString(), pretend));
	}

	/**
	 * Throws a die that answers to nothing, for the settings screen.
	 *
	 * <p>Nothing is held back and nothing is printed afterwards – it exists so the sliders can be
	 * set against the thing they describe instead of against a memory of it.
	 */
	public static void demo() {
		DiceConfig config = DiceConfig.get();
		int max = switch (config.shape) {
			case AUTO, D20 -> 20;
			case D4 -> 4;
			case D6 -> 6;
			case D8 -> 8;
			case D12 -> 12;
		};
		int rolled = 1 + DEMO.nextInt(max);
		// A demo that always came up middling would never show the two colours worth seeing.
		if (DEMO.nextInt(3) == 0) {
			rolled = DEMO.nextBoolean() ? max : 1;
		}
		current = null;
		QUEUE.clear();
		nextAllowedAt = 0L;
		enqueue(DiceRoll.preview(rolled, max, playerName(),
				Text.translatable("roleplayersdice.demo.flavor").getString(), Throwers.self()));
	}
}
