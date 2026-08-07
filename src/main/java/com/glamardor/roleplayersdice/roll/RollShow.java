package com.glamardor.roleplayersdice.roll;

import com.glamardor.roleplayersdice.config.DiceConfig;
import com.glamardor.roleplayersdice.config.DiceShape;
import com.glamardor.roleplayersdice.render.Digits;
import com.glamardor.roleplayersdice.render.Quat;
import com.glamardor.roleplayersdice.render.Solid;
import com.glamardor.roleplayersdice.render.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * One roll being played out: what the die is doing at this instant, and when it stops doing it.
 *
 * <p>Everything here is a function of the clock rather than a counter ticked forward, so the die
 * turns at the same speed whatever the frame rate, and a frame that arrives late shows where the
 * die would have been rather than where it was.
 */
public final class RollShow {

	/** How the throw is spent: tumbling freely, then guided onto the face that has to come up. */
	private static final float SETTLE_FROM = 0.62f;

	/** How much of the circle inside a face a number is allowed to fill. */
	private static final float NUMBER_FILL = 0.94f;

	/**
	 * The fidgeting of a die nobody has thrown yet: a hop every so often, and a shiver throughout.
	 *
	 * <p>A die that only drifts reads as a picture of a die. One that hops reads as a thing sitting
	 * there waiting to be picked up, and — the point of it — as a thing asking to be clicked. The
	 * first hop is held back until the die has finished arriving, or the arrival and the hop happen
	 * at once and neither is legible.
	 */
	private static final float HOP_EVERY = 1.75f;
	private static final float HOP_TIME = 0.32f;
	private static final float HOP_HEIGHT = 8.0f;
	private static final float FIRST_HOP = 0.5f;

	/** How long the die goes on shivering after coming down. */
	private static final float RATTLE_TIME = 0.42f;

	/**
	 * How far a die in hand tips over, in radians for every pixel it has fallen behind the pointer.
	 *
	 * <p>Two rotations, because one of them alone only half reads. The tip turns the die about the line
	 * at right angles to the drag, so the leading side goes away from the camera and the trailing side
	 * comes into view — that is the one that works in every direction, up and down included. The bank
	 * is the tower-of-Pisa lean, and only sideways movement has one; without it a die hauled across the
	 * screen turns like a door instead of leaning like something heavy.
	 */
	private static final float LEAN_TIP = 0.0062f;
	private static final float LEAN_BANK = 0.0042f;

	/** However long a die may be held before it is thrown anyway, chat line and all. */
	private static final long HELD_LIMIT_MS = 30000L;

	/**
	 * Where a thrown die comes to rest, and when it gives the middle of the screen back.
	 *
	 * <p>It lands where it was thrown. Pulling it back to the middle in mid-air — which is what this
	 * did first — undoes the throw: aim away from the centre and the die swims back like something on
	 * elastic, and the direction the hand chose turns out to have meant nothing. So it travels out,
	 * settles before it lands, and stays put long enough for the number to be read. Only then does it
	 * walk back to the middle, unhurried, as a separate movement that reads as tidying up rather than
	 * as a magnet.
	 *
	 * <p>There was briefly a second way — the die simply stayed where it landed — and it was dropped.
	 * Everything that has to be read then has to be read out there too, and every one of the rules
	 * that made that work turned into a cage around where the die was allowed to go.
	 */
	private static final float SETTLE_TRAVEL = 0.7f;
	private static final long STILL_MS = 380L;
	private static final long RETURN_MS = 420L;

	/** However much longer the walk home takes when the die was thrown right across the screen. */
	private static final long RETURN_FAR_MS = 340L;

	public enum Phase {
		/** On screen, turning gently, waiting to be thrown. */
		WAITING,
		/** In the air. */
		SPINNING,
		/** Landed, showing the number. */
		LANDED,
		/** Fading out. */
		FADING,
		/** Over: the chat line can be let through. */
		DONE
	}

	private final DiceRoll roll;
	private final RollOutcome outcome;
	private final DiceShape shape;
	private final Solid solid;
	private final int[] faceValues;
	private final int targetFace;

	private final Quat start;
	private final Quat target;

	/** The pose the throw sets off from: whatever the die happened to be in when it was let go. */
	private Quat spinFrom;

	/** Both settled when the die is thrown, because a flick decides which way and how hard. */
	private Vec3 spinAxis;
	private float turns;
	private final long createdAt;
	private final float numberHeight;

	private final int fadeInMs;
	private final int holdMs;
	private final int fadeOutMs;

	private Phase phase = Phase.WAITING;
	private long thrownAt;
	private long landedAt;
	private long fadeFrom;
	private int spinMs;
	private boolean landedSoundPlayed;
	private boolean resultSoundPlayed;
	private long nextTumble;

	/** Where the die is being held, where it was let go from, and where it was thrown towards. */
	private boolean held;
	private float heldX;
	private float heldY;
	private float heldLeanX;
	private float heldLeanY;
	private float launchX;
	private float launchY;
	private float restX;
	private float restY;
	private long heldFor;
	private long lastHeldAt;

	/** Kept apart from the one that laid out the faces, so a knock never changes what is on them. */
	private final Random noise;

	public RollShow(DiceRoll roll, DiceConfig config, long now) {
		this.roll = roll;
		this.outcome = RollOutcome.of(roll.roll(), roll.max(), config);
		this.shape = config.shape.resolve(roll.max());
		this.solid = Solid.of(shape);
		this.createdAt = now;
		this.fadeInMs = config.fadeInMs;
		this.spinMs = config.spinMs;
		this.holdMs = config.holdMs;
		this.fadeOutMs = config.fadeOutMs;

		// Seeded from the result, so a die redrawn mid-animation never jumps: the same roll always
		// carries the same numbers on the same faces.
		Random random = new Random(hash(roll, now));
		this.noise = new Random(hash(roll, now) * 31L + 17L);
		this.faceValues = layOutFaces(random);
		this.targetFace = random.nextInt(solid.faceCount());
		putWinnerOnTarget();
		this.numberHeight = measureNumbers();

		this.start = Quat.random(random);
		this.spinFrom = this.start;
		this.spinAxis = new Vec3(
				random.nextFloat() * 2.0f - 1.0f,
				random.nextFloat() * 1.4f + 0.4f,
				random.nextFloat() * 2.0f - 1.0f).normalized();
		this.turns = 3.0f + random.nextFloat() * 2.0f;
		// Where it has to end up: the winning face square on to the camera, and turned so that the
		// number written on it stands upright.
		//
		// Not a random angle, which is what this was at first and what a real die would do. A die
		// that lands with its number on its side is a die whose result has to be worked out rather
		// than read, and the whole animation exists to be read in the half second it is up.
		Quat facing = Quat.between(solid.normal(targetFace), new Vec3(0.0f, 0.0f, 1.0f));
		Vec3 upright = facing.rotate(solid.up(targetFace));
		float turn = (float) (Math.PI / 2.0 - Math.atan2(upright.y(), upright.x()));
		this.target = Quat.axisAngle(new Vec3(0.0f, 0.0f, 1.0f), turn).times(facing);
	}

	private static long hash(DiceRoll roll, long now) {
		return ((long) roll.roll() * 73856093L) ^ ((long) roll.max() * 19349663L) ^ (now * 83492791L);
	}

	/**
	 * Puts numbers on the faces.
	 *
	 * <p>A die whose faces read 1 to 20 is a die; a die whose faces are twenty random numbers is a
	 * prop. So when the range fits the solid, it gets the real thing — every number once, shuffled,
	 * the way an actual d20 has them in no particular order. When it does not fit — a roll out of
	 * a hundred, or out of ten thousand — the faces get plausible numbers from the same range,
	 * because the alternative is twenty faces that all say the same thing.
	 */
	private int[] layOutFaces(Random random) {
		int faces = solid.faceCount();
		int max = Math.max(1, roll.max());
		List<Integer> pool = new ArrayList<>(faces);
		if (max >= faces) {
			// Every face a different number, as on a real die. Drawn without replacement rather than
			// at random: a d20 showing two elevens is a d20 nobody believes, and a hundred-sided roll
			// shown on a twenty-sided body has ninety-nine other numbers to choose from.
			java.util.Set<Integer> taken = new java.util.HashSet<>();
			while (pool.size() < faces) {
				int value = 1 + random.nextInt(max);
				if (taken.add(value)) {
					pool.add(value);
				}
			}
		} else {
			// Fewer numbers than faces, so some must repeat — a roll out of three on a twenty sided
			// body. Repeat them as evenly as the die allows rather than at random, or one number ends
			// up on half the faces and the die looks broken instead of merely odd.
			for (int i = 0; i < faces; i++) {
				pool.add(1 + i % max);
			}
		}
		java.util.Collections.shuffle(pool, random);
		int[] values = new int[faces];
		for (int i = 0; i < faces; i++) {
			values[i] = pool.get(i);
		}
		return values;
	}

	/**
	 * Moves the number that was rolled onto the face that will come up.
	 *
	 * <p>By swapping, not by writing over. Writing over was the first way and it was wrong twice at
	 * once: the number that used to be on that face vanished from the die, and the number rolled
	 * appeared on it a second time — so a d20 could quite easily land on a seventeen while carrying
	 * another seventeen two faces along, which is exactly the sort of thing that gets noticed.
	 */
	private void putWinnerOnTarget() {
		int rolled = roll.roll();
		for (int face = 0; face < faceValues.length; face++) {
			if (faceValues[face] == rolled) {
				faceValues[face] = faceValues[targetFace];
				faceValues[targetFace] = rolled;
				return;
			}
		}
		// The number rolled is not on the die at all, which happens when the die has fewer faces than
		// the roll had outcomes. Then there is nothing to swap with and one value gives up its place.
		faceValues[targetFace] = rolled;
	}

	// ── State ────────────────────────────────────────────────────────────────

	public DiceRoll roll() {
		return roll;
	}

	public RollOutcome outcome() {
		return outcome;
	}

	public DiceShape shape() {
		return shape;
	}

	public Solid solid() {
		return solid;
	}

	public int faceValue(int face) {
		return faceValues[face];
	}

	public int targetFace() {
		return targetFace;
	}

	/**
	 * How tall every number on this die is drawn, in model units.
	 *
	 * <p>One height for the whole die, worked out from the widest number it carries, because that is
	 * what a real die looks like: the numerals are one size, and a two-digit number is wider than a
	 * one-digit number rather than shorter. Sizing each face on its own — which is what this did at
	 * first — made a 6 visibly smaller than a 1, since the 6 has to leave room for the bar under it.
	 */
	public float numberHeight() {
		return numberHeight;
	}

	/**
	 * Fitted against the largest circle a face will hold: a box whose diagonal is that circle sits
	 * inside any regular face, whatever its shape and however the number is turned within it, so one
	 * line of arithmetic covers a triangle, a square and a pentagon alike.
	 */
	private float measureNumbers() {
		float widest = 0.0f;
		boolean underlined = false;
		for (int value : faceValues) {
			String text = String.valueOf(value);
			widest = Math.max(widest, Digits.width(text));
			underlined |= Digits.needsUnderline(text);
		}
		float diagonal = (float) Math.sqrt(1.0f + widest * widest);
		float height = 2.0f * solid.inradius(0) * NUMBER_FILL / diagonal;
		// The bar under a 6 or a 9 hangs below the glyph box, so if this die has one, every numeral
		// on it gives up the same room — otherwise they would not match.
		return underlined ? height * 0.86f : height;
	}

	public Phase phase() {
		return phase;
	}

	public boolean isWaiting() {
		return phase == Phase.WAITING;
	}

	/**
	 * Whether this roll is somebody else's, shown small and out of the way.
	 *
	 * <p>A stranger's roll taking over the middle of the screen and dimming the world is rude in the
	 * middle of a scene somebody else is playing out — and it is not even yours to throw. Small, in
	 * the corner, thrown by itself, with the world left alone: enough to see that it happened and
	 * what came up.
	 */
	public boolean compact() {
		return !roll.own() && !roll.demo() && DiceConfig.get().compactOthers;
	}

	public boolean isDone() {
		return phase == Phase.DONE;
	}

	public boolean hasLanded() {
		return phase == Phase.LANDED || phase == Phase.FADING || phase == Phase.DONE;
	}

	/** Moves the animation to where the clock says it should be. */
	public void update(long now) {
		DiceConfig config = DiceConfig.get();
		switch (phase) {
			case WAITING -> {
				long waited = now - createdAt;
				// A preview has nobody to click it: it is being watched from inside a menu, where
				// the click belongs to the widget under the cursor. Neither has somebody else's roll
				// shown small in the corner — it is not yours to throw, so it throws itself.
				boolean itself = config.autoRoll || roll.demo() || compact();
				long delay = compact() ? 300L : Math.max(400, config.autoRollDelayMs);
				if (held) {
					// The clock stops while the die is in hand. A die that fell out of somebody's grip
					// because their patience ran out is absurd — they are holding it, that is not
					// waiting. It cannot be held for ever, though: the chat line is still being kept
					// back, so a hand that never lets go is given the same answer as one that never
					// clicked, just much later.
					heldFor += now - lastHeldAt;
					lastHeldAt = now;
					if (heldFor >= HELD_LIMIT_MS) {
						throwNow(now);
					}
				} else if (itself && waited >= delay) {
					throwNow(now);
				} else if (waited - heldFor >= config.clickTimeoutMs) {
					// Nobody clicked. The chat line is being held back, so it goes anyway.
					throwNow(now);
				}
			}
			case SPINNING -> {
				if (now - thrownAt >= spinMs) {
					phase = Phase.LANDED;
					landedAt = thrownAt + spinMs;
					if (!landedSoundPlayed) {
						landedSoundPlayed = true;
						// A knock now; the verdict's own sound waits for the verdict.
						Sounds.impact();
					}
				} else {
					tumble(now);
				}
			}
			case LANDED -> {
				// Everything that says how the roll went happens at once, where the die comes to rest:
				// the colour, the flash and the sound alongside the words. Announced on landing and
				// written half a second later, they were plainly two halves of one moment that had
				// come apart.
				if (!resultSoundPlayed && now >= settledAt()) {
					resultSoundPlayed = true;
					Sounds.landed(outcome);
				}
				// Counted from the moment it stops moving rather than from the moment it lands: with
				// the walk back to the middle in front of it, the verdict would otherwise be up for a
				// second and gone.
				long settled = landedAt + settleDelay();
				if (now - settled >= holdMs) {
					phase = Phase.FADING;
					fadeFrom = settled + holdMs;
				}
			}
			case FADING -> {
				if (now - fadeFrom >= fadeOutMs) {
					phase = Phase.DONE;
				}
			}
			case DONE -> {
			}
		}
	}

	/**
	 * Where the hand has dragged the die to, as an offset from where it sits at rest, and how far it is
	 * leaning over as it goes — in pixels of lag, turned into an angle by {@link #lean()}.
	 */
	public void hold(float x, float y, float leanX, float leanY) {
		if (!held) {
			lastHeldAt = RollDirector.now();
		}
		this.heldX = x;
		this.heldY = y;
		this.heldLeanX = leanX;
		this.heldLeanY = leanY;
		this.held = true;
	}

	public boolean isHeld() {
		return held && phase == Phase.WAITING;
	}

	/**
	 * Let go of, and thrown.
	 *
	 * <p>The axis is at right angles to the drag, in the plane of the screen — pull sideways and the
	 * die rolls over sideways, pull up and it goes over the top — with a little of the viewing axis
	 * mixed in so it corkscrews rather than turning like a wheel. How fast the hand was going becomes
	 * how many times it goes over, and where the hand let go becomes where it starts from: the die
	 * carries on that way for a moment before it comes back to the middle, the way a thrown thing
	 * does. That last part is the whole difference between throwing something and pressing a button.
	 */
	public void heave(long now, float dirX, float dirY, float strength, float restX, float restY) {
		if (phase != Phase.WAITING) {
			return;
		}
		if (dirX != 0.0f || dirY != 0.0f) {
			this.spinAxis = new Vec3(dirY, dirX, 0.28f).normalized();
		}
		this.turns = 2.0f + 2.6f * strength;
		this.launchX = heldX;
		this.launchY = heldY;
		this.restX = restX;
		this.restY = restY;
		// Still held at this point, deliberately: the throw sets off from the pose the die was being
		// carried in, lean and all, and letting go before that would straighten it up first.
		throwNow(now);
	}

	/** @return true when this click was used for something */
	public boolean click(long now) {
		if (phase == Phase.WAITING) {
			throwNow(now);
			return true;
		}
		if (phase == Phase.SPINNING && DiceConfig.get().skipOnClick) {
			// Cut the throw short rather than ending it: a die that stops dead has not landed, and
			// the settle needs a moment to bring the winning face round.
			long elapsed = now - thrownAt;
			spinMs = (int) Math.min(spinMs, elapsed + 260L);
			return true;
		}
		if (phase == Phase.LANDED && DiceConfig.get().skipOnClick) {
			phase = Phase.FADING;
			fadeFrom = now;
			return true;
		}
		return false;
	}

	private void throwNow(long now) {
		// Where the tumble picks up from. Every throw used to start from the pose the die was dealt at
		// the beginning, which after a few seconds of drifting is most of a turn away from where the die
		// visibly is — so the first frame of every throw was a jump. Cheap to keep, and it means a die
		// let go mid-lean carries that lean into the first turn instead of snapping upright.
		spinFrom = orientation(now);
		held = false;
		phase = Phase.SPINNING;
		thrownAt = now;
		Sounds.thrown();
		nextTumble = now + 110L;
	}

	/**
	 * The sound of the thing rolling.
	 *
	 * <p>Knock after knock rather than one long noise, because that is what a die does: it comes down
	 * on a corner, then a face, then a corner, and the gaps between grow as it runs out of speed. The
	 * gap is stretched by the square of how far through the throw it is, which is close enough to how
	 * the tumble itself eases off that the ear does not notice the two are worked out separately.
	 *
	 * <p>It stops before the end. The landing has a sound of its own and the two on top of each other
	 * is a mess rather than an impact.
	 */
	private void tumble(long now) {
		if (now < nextTumble) {
			return;
		}
		float t = spinProgress(now);
		if (t > 0.88f) {
			return;
		}
		boolean bony = noise.nextInt(4) != 0;
		float volume = (bony ? 0.34f : 0.22f) * (1.0f - 0.45f * t);
		float pitch = (bony ? 1.55f : 1.30f) + (noise.nextFloat() - 0.5f) * 0.30f;
		Sounds.tumble(bony, volume, pitch);
		nextTumble = now + Math.round(52.0f + 165.0f * t * t);
	}

	/** Ends the animation immediately, e.g. when the world goes away underneath it. */
	public void cancel() {
		phase = Phase.DONE;
	}

	// ── What to draw ─────────────────────────────────────────────────────────

	/** Overall opacity: fades in on arrival, out at the end. */
	public float alpha(long now) {
		if (phase == Phase.DONE) {
			return 0.0f;
		}
		if (phase == Phase.FADING) {
			float t = fadeOutMs <= 0 ? 1.0f : clamp01((now - fadeFrom) / (float) fadeOutMs);
			return 1.0f - t * t;
		}
		if (fadeInMs <= 0) {
			return 1.0f;
		}
		return clamp01((now - createdAt) / (float) fadeInMs);
	}

	/** How far through the throw, 0 before it and 1 after it. */
	public float spinProgress(long now) {
		return switch (phase) {
			case WAITING -> 0.0f;
			case SPINNING -> clamp01((now - thrownAt) / (float) Math.max(1, spinMs));
			default -> 1.0f;
		};
	}

	/**
	 * When the die has finished moving for good.
	 *
	 * <p>Which is not when it lands. A die thrown to one side lands there, sits while its number is
	 * read, and only then walks back to the middle — and the verdict belongs after all of that. Words
	 * that appear and then slide across the screen underneath the thing they are about read as a
	 * mistake, which is exactly what they were.
	 */
	public long settledAt() {
		return landedAt + settleDelay();
	}

	public boolean isSettled(long now) {
		return hasLanded() && now >= settledAt();
	}

	/** How far into the verdict's arrival, for its fade and its little step up. */
	public float settleProgress(long now) {
		return clamp01((now - settledAt()) / 260.0f);
	}

	private long settleDelay() {
		return STILL_MS + returnMs();
	}

	/**
	 * How long the walk back to the middle takes.
	 *
	 * <p>Longer from further away, or a die flung into the corner crosses the whole screen at the
	 * same speed as one that barely moved, and arrives looking snatched rather than tidied.
	 */
	private long returnMs() {
		float away = (float) Math.sqrt(restX * restX + restY * restY);
		return RETURN_MS + Math.round(RETURN_FAR_MS * Math.min(1.0f, away / 320.0f));
	}

	/** Milliseconds since the die landed, or -1 while it is still in the air. */
	public long sinceLanded(long now) {
		return hasLanded() ? now - landedAt : -1L;
	}

	/** How far through the wait, for the ring that shows the click will not be waited for forever. */
	public float waitProgress(long now) {
		DiceConfig config = DiceConfig.get();
		if (phase != Phase.WAITING || config.clickTimeoutMs <= 0 || held) {
			return 0.0f;
		}
		return clamp01((now - createdAt - heldFor) / (float) config.clickTimeoutMs);
	}

	/**
	 * Where the die is pointing at this instant.
	 *
	 * <p>Three things in one curve. Waiting, it drifts, so it reads as an object rather than a
	 * picture. Thrown, it tumbles about a random axis, fast at first and easing off. And through the
	 * last third of the throw that tumble is folded into the orientation it has to end at, so it
	 * arrives there without ever appearing to be steered.
	 */
	public Quat orientation(long now) {
		if (phase == Phase.WAITING) {
			float seconds = (now - createdAt) / 1000.0f;
			Quat drift = Quat.axisAngle(new Vec3(0.15f, 1.0f, 0.1f), seconds * 0.55f);
			Quat nod = Quat.axisAngle(new Vec3(1.0f, 0.0f, 0.0f),
					(float) Math.sin(seconds * 1.3f) * 0.12f);
			if (held) {
				// In hand it leans instead of shivering, the same way it stops hopping: a die being
				// carried about is doing one thing, and the fidget is what it does when it is not.
				return lean().times(nod).times(drift).times(start);
			}
			if (!DiceConfig.get().fidget) {
				return nod.times(drift).times(start);
			}
			// The shiver, put on last so it happens in front of the camera rather than about the die's
			// own drifting axes: a shiver that turns with the die is a wobble, which is a different
			// thing and reads as the die being loose rather than eager.
			float shake = (0.010f + 0.055f * rattle(now)) * (0.7f + 0.6f * urgency(now));
			Quat rock = Quat.axisAngle(new Vec3(0.0f, 0.0f, 1.0f), shiverX(seconds) * shake);
			Quat tip = Quat.axisAngle(new Vec3(0.94f, 0.34f, 0.0f), shiverY(seconds) * shake);
			return rock.times(tip).times(nod).times(drift).times(start);
		}
		if (phase == Phase.SPINNING) {
			float t = spinProgress(now);
			// Cubic ease-out: most of the turning happens in the first half of the throw.
			float eased = 1.0f - (float) Math.pow(1.0f - t, 3.0);
			Quat tumbling = Quat.axisAngle(spinAxis, (float) (turns * 2.0 * Math.PI * eased)).times(spinFrom);
			if (t <= SETTLE_FROM) {
				return tumbling;
			}
			float settle = smoothstep((t - SETTLE_FROM) / (1.0f - SETTLE_FROM));
			return Quat.slerp(tumbling, target, settle);
		}
		return target;
	}

	/**
	 * The tilt of a die being carried about, worked out from how far behind the hand it is.
	 *
	 * <p>Put on last, in front of everything else, so it is a lean as the camera sees it rather than a
	 * lean about the die's own drifting axes — the same reason the shiver goes there. Which way is
	 * which: the screen counts downwards and the die counts upwards, so a drag across the screen by
	 * (x, y) is a movement across the die by (x, -y), and the line it tips about — at right angles to
	 * that — comes out as (y, x). The throw chooses its axis the same way, which is why a die let go
	 * mid-lean carries straight on turning the way it was already going.
	 */
	private Quat lean() {
		float far = (float) Math.sqrt(heldLeanX * heldLeanX + heldLeanY * heldLeanY);
		if (far < 0.4f) {
			return Quat.IDENTITY;
		}
		Quat tip = Quat.axisAngle(new Vec3(heldLeanY, heldLeanX, 0.0f), far * LEAN_TIP);
		Quat bank = Quat.axisAngle(new Vec3(0.0f, 0.0f, 1.0f), -heldLeanX * LEAN_BANK);
		return bank.times(tip);
	}

	/**
	 * How big the die is drawn, as a multiple of the size it was configured at.
	 *
	 * <p>The shapes here are all impact: a small step back before the throw, a squash on landing
	 * that springs out, and a last swell as it fades so it reads as leaving rather than switching
	 * off.
	 */
	public float scale(long now) {
		float scale = 1.0f;
		if (phase == Phase.WAITING) {
			float seconds = (now - createdAt) / 1000.0f;
			scale = 0.94f + 0.03f * (float) Math.sin(seconds * 1.9f);
			if (DiceConfig.get().fidget) {
				// Bigger in the air, because up is also towards the viewer, and squashed for the
				// instant it comes down again.
				scale *= 1.0f + 0.055f * hop(now) - 0.05f * rattle(now);
			}
			// The arrival itself: swells past its size and settles back.
			if (fadeInMs > 0) {
				float t = clamp01((now - createdAt) / (float) fadeInMs);
				scale *= 0.7f + 0.35f * smoothstep(t) + 0.05f * (float) Math.sin(t * Math.PI);
			}
		} else if (phase == Phase.SPINNING) {
			float t = spinProgress(now);
			// Away from the camera as it is thrown, back towards it as it slows.
			scale = 1.0f - 0.18f * (float) Math.sin(t * Math.PI) + 0.1f * t * t;
		} else if (phase == Phase.LANDED || phase == Phase.FADING) {
			long since = Math.max(0L, now - landedAt);
			if (since < 260L) {
				float t = since / 260.0f;
				// Overshoot and spring back, damped: the landing.
				scale = 1.16f - 0.16f * smoothstep(t) + 0.05f * (float) Math.sin(t * Math.PI * 2.0) * (1.0f - t);
			} else {
				scale = 1.0f;
			}
			if (phase == Phase.FADING && fadeOutMs > 0) {
				float t = clamp01((now - fadeFrom) / (float) fadeOutMs);
				scale *= 1.0f + 0.18f * t;
			}
		}
		return scale;
	}

	/**
	 * How far the die is from where it would sit still, up the screen.
	 *
	 * <p>Three things added together: the slow breathing that says it is being held, the hop, and the
	 * shiver. Negative is up, because the hop is a hop.
	 */
	public float bob(long now) {
		if (phase != Phase.WAITING) {
			return travelY(now);
		}
		if (held) {
			// In hand it does not fidget. It is being held; that is what it is doing.
			return heldY;
		}
		float seconds = (now - createdAt) / 1000.0f;
		float breath = (float) Math.sin(seconds * 1.6f) * 2.4f;
		if (!DiceConfig.get().fidget) {
			return breath;
		}
		float urgency = urgency(now);
		float jump = -HOP_HEIGHT * (0.85f + 0.35f * urgency) * hop(now);
		float shiver = shiverY(seconds) * trembling(now);
		return breath + jump + shiver;
	}

	/** The same shiver, across the screen. Nothing else moves the die sideways. */
	public float sway(long now) {
		if (phase != Phase.WAITING) {
			return travelX(now);
		}
		if (held) {
			return heldX;
		}
		if (!DiceConfig.get().fidget) {
			return 0.0f;
		}
		float seconds = (now - createdAt) / 1000.0f;
		return shiverX(seconds) * trembling(now);
	}

	/**
	 * Where the throw has carried the die, across the screen.
	 *
	 * <p>Public because the words follow it. A verdict printed in the middle of the screen under a die
	 * that came to rest off to one side belongs to nothing; the heading and the verdict travel with
	 * the die, and come back with it.
	 */
	public float travelX(long now) {
		return travel(now, launchX, restX);
	}

	public float travelY(long now) {
		return travel(now, launchY, restY);
	}

	private float travel(long now, float from, float to) {
		if (phase == Phase.WAITING) {
			return 0.0f;
		}
		if (phase == Phase.SPINNING) {
			// Out to where it was thrown, easing off, and settled before it lands rather than at the
			// same moment: a die still travelling as the number comes up reads as a die that has not
			// finished.
			float t = Math.min(1.0f, spinProgress(now) / SETTLE_TRAVEL);
			float eased = 1.0f - (float) Math.pow(1.0f - t, 3.0);
			return from + (to - from) * eased;
		}
		long since = Math.max(0L, now - landedAt);
		if (since < STILL_MS) {
			return to;
		}
		return to * (1.0f - smoothstep(clamp01((since - STILL_MS) / (float) returnMs())));
	}

	/**
	 * How hard it is shivering, in pixels.
	 *
	 * <p>Always a little, so the die never looks switched off, and much more in the moment after it
	 * lands from a hop, which is what makes the hop land rather than merely stop. It also grows as
	 * the wait goes on: a die that has been ignored for ten seconds has every reason to be impatient,
	 * and the ring around it is already filling up by then.
	 */
	private float trembling(long now) {
		return (0.45f + 1.5f * rattle(now)) * (0.75f + 0.7f * urgency(now));
	}

	/** How far into the hop the die is: nothing on the ground, one at the top of the arc. */
	private float hop(long now) {
		float since = fidgeting(now);
		if (since < 0.0f) {
			return 0.0f;
		}
		float cycle = since % HOP_EVERY;
		if (cycle >= HOP_TIME) {
			return 0.0f;
		}
		float t = cycle / HOP_TIME;
		// A thrown thing: straight up, straight down, all of the time spent near the top.
		return 4.0f * t * (1.0f - t);
	}

	/** How much of the shiver from the last landing is left, from one down to nothing. */
	private float rattle(long now) {
		float since = fidgeting(now);
		if (since < 0.0f) {
			return 0.0f;
		}
		float landed = since % HOP_EVERY - HOP_TIME;
		if (landed < 0.0f || landed > RATTLE_TIME) {
			return 0.0f;
		}
		float left = 1.0f - landed / RATTLE_TIME;
		return left * left;
	}

	/** Seconds of fidgeting so far, negative while the die is still arriving. */
	private float fidgeting(long now) {
		return (now - createdAt) / 1000.0f - FIRST_HOP;
	}

	/** Nothing at first, all of it by six seconds of being ignored. */
	private float urgency(long now) {
		return clamp01((now - createdAt) / 6000.0f);
	}

	// Two frequencies each, deliberately not multiples of one another, so the shiver never falls into
	// a rhythm the eye can follow.
	private static float shiverX(float seconds) {
		return (float) (Math.sin(seconds * 23.7) * 0.62 + Math.sin(seconds * 15.1 + 2.1) * 0.38);
	}

	private static float shiverY(float seconds) {
		return (float) (Math.sin(seconds * 19.3 + 1.1) * 0.55 + Math.sin(seconds * 27.7) * 0.30);
	}

	private static float clamp01(float value) {
		return value < 0.0f ? 0.0f : Math.min(value, 1.0f);
	}

	public static float smoothstep(float t) {
		float x = clamp01(t);
		return x * x * (3.0f - 2.0f * x);
	}
}
