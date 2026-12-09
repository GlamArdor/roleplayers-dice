package com.glamardor.roleplayersdice.roll;

import com.glamardor.roleplayersdice.RoleplayersDice;
import com.glamardor.roleplayersdice.config.DiceConfig;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.sounds.BlockSoundCollection;

/**
 * The noises the die makes.
 *
 * <p>All of them are sounds the game already ships, played flat at the listener rather than
 * anywhere in the world: nothing is added to the resource pack, so there is nothing to download and
 * nothing that can be missing.
 */
public final class Sounds {

	private Sounds() {
	}

	/** The die appearing: a small, dry click, so it registers without announcing itself. */
	public static void appear() {
		play(SoundEvents.UI_BUTTON_CLICK.value(), 0.6f, 1.4f);
	}

	/** The throw. Two notes a beat apart read as a tumble rather than a button press. */
	public static void thrown() {
		play(hit(SoundEvents.BONE_BLOCK), 0.9f, 1.5f);
	}

	/**
	 * One knock of the die against the table, while it is rolling.
	 *
	 * <p>A rolling die is not a hum, it is a run of knocks that thins out as the die loses speed, so
	 * that is what this is: the spin plays a lot of these, close together at first and further apart
	 * as it slows. Built out of the same knock the game uses for bone blocks, which is dry and small
	 * and sounds like something with corners.
	 *
	 * @param bony false for the occasional harder knock, so the run does not become a metronome
	 */
	public static void tumble(boolean bony, float volume, float pitch) {
		play(bony ? hit(SoundEvents.BONE_BLOCK) : hit(SoundEvents.STONE), volume, pitch);
	}

	/**
	 * The die coming down, before anybody knows what it says.
	 *
	 * <p>Its own event, and a plain one: a die landing is a knock, and the chime or the anvil that
	 * says how it went belongs with the words that say the same thing. Where the die stays put those
	 * two moments are the same moment and this is not used at all.
	 */
	public static void impact() {
		play(hit(SoundEvents.BONE_BLOCK), 0.75f, 0.95f);
		play(hit(SoundEvents.STONE), 0.35f, 0.85f);
	}

	public static void landed(RollOutcome outcome) {
		switch (outcome) {
			case CRITICAL_SUCCESS -> {
				play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 1.2f);
				play(SoundEvents.PLAYER_LEVELUP, 0.5f, 1.6f);
			}
			case SUCCESS -> play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1.0f);
			case FAILURE -> play(hit(SoundEvents.STONE), 1.0f, 0.8f);
			case CRITICAL_FAILURE -> {
				play(SoundEvents.ANVIL_LAND, 0.5f, 0.6f);
				play(hit(SoundEvents.STONE), 1.0f, 0.6f);
			}
		}
	}

	/**
	 * Played through the player rather than through the sound manager.
	 *
	 * <p>Not the obvious route, and chosen for the range: {@code SoundManager.play} returns a handle
	 * as of 1.21.6 and returned nothing before it, so a jar compiled against either side cannot call
	 * the other. The player's own method has kept the same signature throughout.
	 */
	/** Since 26.4 a block's sounds come as one set; the hit is always registered for full sets. */
	private static SoundEvent hit(BlockSoundCollection<Optional<Holder<SoundEvent>>> sounds) {
		return sounds.hitSound().orElseThrow().value();
	}

	private static void play(SoundEvent sound, float volume, float pitch) {
		DiceConfig config = DiceConfig.get();
		if (!config.sounds || config.soundVolumePercent <= 0) {
			return;
		}
		try {
			Minecraft client = Minecraft.getInstance();
			if (client.player != null) {
				client.player.playSound(sound, volume * config.volume(), pitch);
			}
		} catch (Throwable error) {
			// A missing sound must never be the reason a roll does not get shown.
			RoleplayersDice.LOGGER.warn("could not play a dice sound", error);
		}
	}
}
