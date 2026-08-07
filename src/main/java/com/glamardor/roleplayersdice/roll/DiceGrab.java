package com.glamardor.roleplayersdice.roll;

import com.glamardor.roleplayersdice.config.DiceConfig;

/**
 * The die in hand: held under the pointer, dragged, and let go.
 *
 * <p>Throwing by snapping the view was the first attempt and it was wrong on both counts. There was
 * nothing to feel – the die simply went, while the hand was still moving – and everyone else on the
 * server watched a player jerk their head at nothing. Holding the button instead takes the mouse off
 * the camera entirely: the view is frozen, the pointer appears, and the die comes along behind it.
 * Let go and it goes where the hand was going, as hard as the hand was going.
 *
 * <p>The die deliberately lags the pointer rather than sticking to it. That gap is the whole feeling
 * of weight: drag slowly and the die keeps up, drag fast and it trails, which is what tells the hand
 * it is dragging something rather than moving a picture.
 *
 * <p>The same gap is also what tips the die over. Trailing on its own only ever proved that a picture
 * was being moved slightly late; a solid thing being hauled about leans into where it is going, and
 * stopping it dead makes it rock back. So the gap is put through a spring and handed to the die as a
 * tilt, which costs nothing to work out and is the difference between dragging a die and dragging a
 * drawing of one.
 */
public final class DiceGrab {

	/** Pixels of drag per unit of look. The game turns 0.15 degrees per unit, so this is a hand-feel. */
	private static final float REACH = 0.35f;

	/** How quickly the die catches up with the pointer, as the time to close most of the gap. */
	private static final float FOLLOW_MS = 55.0f;

	/** Below these, letting go is a tap and the die is simply thrown. */
	private static final float TAP_TRAVEL = 7.0f;
	private static final long TAP_TIME = 240L;

	/** How much of the room available a throw at full strength aims for. */
	private static final float HEAVE = 0.34f;

	/** However far behind the pointer the die falls, it leans no further over than this much of it. */
	private static final float LEAN_LIMIT = 46.0f;

	/**
	 * The spring the tilt hangs on: stiff enough to answer the hand at once, and left a little short of
	 * critically damped on purpose, so a hand that stops dead leaves the die rocking for a moment.
	 */
	private static final float LEAN_STIFFNESS = 340.0f;
	private static final float LEAN_DAMPING = 26.0f;

	/** The spring is stepped no coarser than this, in seconds, so a long frame cannot blow it up. */
	private static final float LEAN_STEP = 0.008f;

	private static boolean holding;
	private static long startedAt;
	private static long movedAt;
	private static long framedAt;
	private static float rawX;
	private static float rawY;
	private static float dieX;
	private static float dieY;
	private static float speedX;
	private static float speedY;
	private static float travelled;

	/** How far over the die is leaning, in pixels of lag, and how fast that is changing. */
	private static float leanX;
	private static float leanY;
	private static float leanSpeedX;
	private static float leanSpeedY;

	/** Where the die sits when it is not being thrown, how big it is, and how big the screen is. */
	private static float anchorX = 200.0f;
	private static float anchorY = 120.0f;
	private static float radius = 62.0f;
	private static float screenWidth = 400.0f;
	private static float screenHeight = 240.0f;

	private DiceGrab() {
	}

	public static boolean active() {
		return holding;
	}

	/**
	 * Told once a frame where the die actually is and how much screen there actually is.
	 *
	 * <p>Everything here is worked out from those four numbers rather than from the middle of the
	 * window, and that is not a nicety. The die does not live in the middle – it is nudged by its own
	 * offsets, and at a large gui scale it is half the height of the screen all by itself. Measuring
	 * from the middle gave a box that was too high by however far the die had been nudged: it hung
	 * off the top of the screen and stopped dead well short of the bottom.
	 */
	public static void frame(float restX, float restY, float dieRadius, int width, int height) {
		anchorX = restX;
		anchorY = restY;
		radius = Math.max(8.0f, dieRadius);
		screenWidth = Math.max(1, width);
		screenHeight = Math.max(1, height);
	}

	/**
	 * Where the pointer is, as an offset from where the die sits at rest.
	 *
	 * <p>The pointer answers to the mouse and to nothing else. It goes anywhere on the screen, moves
	 * exactly as far as the hand moves, and knows nothing about where a die is allowed to be. It was
	 * briefly held inside the die's own limits and that was a mistake worth writing down: the hand
	 * kept moving while the pointer stood still, so every movement past the edge came out smeared and
	 * read as the game stuttering. What a die may do is the die's problem.
	 */
	public static float pointerX() {
		return rawX;
	}

	public static float pointerY() {
		return rawY;
	}

	/** Takes hold of a waiting die. Everything is measured from where it already is. */
	static void begin(long now) {
		holding = true;
		startedAt = now;
		movedAt = now;
		framedAt = now;
		rawX = 0.0f;
		rawY = 0.0f;
		dieX = 0.0f;
		dieY = 0.0f;
		speedX = 0.0f;
		speedY = 0.0f;
		travelled = 0.0f;
		leanX = 0.0f;
		leanY = 0.0f;
		leanSpeedX = 0.0f;
		leanSpeedY = 0.0f;
	}

	/**
	 * The mouse moved while the die was held.
	 *
	 * @return true when the view should not turn – which is whenever a die is in hand
	 */
	public static boolean steer(double lookX, double lookY) {
		if (!holding) {
			return false;
		}
		float scale = REACH * (DiceConfig.get().dragSensitivityPercent / 100.0f);
		float dx = (float) lookX * scale;
		float dy = (float) lookY * scale;
		rawX += dx;
		rawY += dy;
		travelled += Math.abs(dx) + Math.abs(dy);
		// The pointer may go to any edge of the screen and no further, which is what a pointer does.
		rawX = Math.max(-anchorX, Math.min(screenWidth - anchorX, rawX));
		rawY = Math.max(-anchorY, Math.min(screenHeight - anchorY, rawY));

		long now = RollDirector.now();
		long since = Math.max(1L, now - movedAt);
		movedAt = now;
		// Smoothed, because a single frame's movement is mostly noise and the throw is decided by
		// what the hand was doing over the last moment rather than in the last millisecond.
		float weight = Math.min(1.0f, since / 90.0f);
		speedX += (dx / since - speedX) * weight;
		speedY += (dy / since - speedY) * weight;
		return true;
	}

	/** Pulls the die along behind the pointer. Called once a frame while one is held. */
	static void follow(long now, RollShow show) {
		if (!holding) {
			return;
		}
		long since = Math.max(1L, now - movedAt);
		if (since > 120L) {
			// The hand stopped. Let the throw die away, or a pause before letting go still throws hard.
			speedX *= 0.7f;
			speedY *= 0.7f;
			movedAt = now;
		}
		// Worked out from the time this frame actually took rather than from a frame that lasts a
		// sixtieth of a second, which none of them do: otherwise the same drag has a different weight
		// at 300 frames a second than at 60, and the die feels heavier the worse the computer is.
		float seconds = Math.min(0.1f, Math.max(0.0f, (now - framedAt) / 1000.0f));
		framedAt = now;
		float catchUp = 1.0f - (float) Math.exp(-seconds * 1000.0f / FOLLOW_MS);
		dieX += (restX(rawX) - dieX) * catchUp;
		dieY += (restY(rawY) - dieY) * catchUp;
		tilt(seconds);
		show.hold(dieX, dieY, leanX, leanY);
	}

	/**
	 * Leans the die into the drag.
	 *
	 * <p>What it leans by is the gap it has already fallen behind the pointer, which is the same thing
	 * that gives it its weight and needs no measuring of its own: a hand moving fast leaves a long gap
	 * and the die goes right over, a hand creeping along leaves none and it stays upright. Put through
	 * a spring rather than used as it stands, so that letting the die catch up does not simply
	 * straighten it – it comes back past upright and settles, which is the part that reads as mass.
	 */
	private static void tilt(float seconds) {
		float wantX = restX(rawX) - dieX;
		float wantY = restY(rawY) - dieY;
		float far = (float) Math.sqrt(wantX * wantX + wantY * wantY);
		if (far > LEAN_LIMIT) {
			// A flung hand can leave the die a long way behind, and past a point further over stops
			// looking like weight and starts looking like the die is falling out of the picture.
			wantX *= LEAN_LIMIT / far;
			wantY *= LEAN_LIMIT / far;
		}
		for (float left = seconds; left > 0.0f; left -= LEAN_STEP) {
			float step = Math.min(LEAN_STEP, left);
			leanSpeedX += ((wantX - leanX) * LEAN_STIFFNESS - leanSpeedX * LEAN_DAMPING) * step;
			leanSpeedY += ((wantY - leanY) * LEAN_STIFFNESS - leanSpeedY * LEAN_DAMPING) * step;
			leanX += leanSpeedX * step;
			leanY += leanSpeedY * step;
		}
	}

	/**
	 * Lets go.
	 *
	 * <p>A tap – barely moved, barely held – is not a throw at all; it is the ordinary click, and the
	 * die goes as it always did. Anything more is a throw, and how hard the hand was moving at the
	 * moment of release becomes how far the die goes over.
	 */
	static void end(long now, RollShow show) {
		if (!holding) {
			return;
		}
		holding = false;
		float speed = (float) Math.sqrt(speedX * speedX + speedY * speedY);
		if (travelled < TAP_TRAVEL && now - startedAt < TAP_TIME) {
			show.click(now);
			return;
		}
		if (speed < 0.05f) {
			// Dragged somewhere and put down. Give it a gentle turn rather than nothing at all, and
			// leave it where it was put.
			show.heave(now, 0.0f, 0.0f, 0.45f, restX(rawX), restY(rawY));
			return;
		}
		float strength = Math.max(0.4f, Math.min(2.6f, speed / 1.1f));
		float dirX = speedX / speed;
		float dirY = speedY / speed;
		// Measured against the room there is rather than in fixed pixels, so a throw covers the same
		// share of whatever space the die has been given.
		float share = HEAVE * strength;
		// Added to where the pointer actually is, and only then held inside the screen: a throw can
		// carry the die further out but never back towards the middle.
		show.heave(now, dirX, dirY, strength,
				restX(rawX + dirX * spanX() * share),
				restY(rawY + dirY * spanY() * share));
	}

	static void cancel() {
		holding = false;
	}

	/**
	 * How far the die itself may go: to every edge of the screen, and not over one.
	 *
	 * <p>The only rule left, and it is worked out on both sides separately because the die is not in
	 * the middle of anything. There were cleverer rules – a box narrow enough for the verdict to be
	 * centred under the die wherever it stopped, a soft squeeze towards that box – and both amounted
	 * to a cage the player could feel and had not asked for. If a verdict ends up near the edge of
	 * the screen, it is printed near the edge of the screen.
	 */
	static float restX(float value) {
		return Math.max(radius - anchorX, Math.min(screenWidth - radius - anchorX, value));
	}

	static float restY(float value) {
		return Math.max(radius - anchorY, Math.min(screenHeight - radius - anchorY, value));
	}

	/** How much room there is either side, for working out how far a throw should carry. */
	static float spanX() {
		return Math.max(30.0f, screenWidth * 0.5f - radius);
	}

	static float spanY() {
		return Math.max(20.0f, screenHeight * 0.5f - radius);
	}

}
