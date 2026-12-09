package com.glamardor.roleplayersdice.roll;

import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

/**
 * Reads the name of whoever a chat line is about, out of the decoration the server already sends.
 *
 * <p>Roleplay plugins habitually attach a show_entity hover to the name they print – the tooltip
 * you get pointing at somebody's message – and that hover is, by its own definition, an entity type
 * and a uuid. So the thrower can be identified without asking the server for anything.
 *
 * <p>Kept apart from the rest of the chat handling for one reason: this is the only place in the
 * mod that touches a class Mojang reshaped inside the supported range. Before 1.21.5 that hover was
 * a different type entirely, and naming it here means the failure is a single
 * {@link NoClassDefFoundError} the first time a hover is examined, caught once and never risked
 * again – instead of an exception per message with a stack trace to match.
 */
final class HoverNames {

	private static boolean available = true;

	private HoverNames() {
	}

	/** @return the first tagged player's name, or {@code null} if the line carries none */
	@Nullable
	static String find(Component message) {
		if (!available) {
			return null;
		}
		try {
			return search(message);
		} catch (Throwable error) {
			// A version whose hovers are shaped differently. Names still come out of the line itself.
			available = false;
			return null;
		}
	}

	/**
	 * @return the first tagged player's uuid, or {@code null} if the line carries none
	 *
	 * <p>Asked for separately from the name because the two fail apart: a hover carries a uuid whether
	 * or not that player is in the client's list, and the uuid alone is enough to colour their die.
	 */
	@Nullable
	static UUID uuid(Component message) {
		if (!available) {
			return null;
		}
		try {
			return searchUuid(message);
		} catch (Throwable error) {
			available = false;
			return null;
		}
	}

	@Nullable
	private static UUID searchUuid(Component node) {
		if (node.getStyle().getHoverEvent() instanceof HoverEvent.ShowEntity show) {
			return show.entity().uuid;
		}
		for (Component child : node.getSiblings()) {
			UUID found = searchUuid(child);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	@Nullable
	private static String search(Component node) {
		if (node.getStyle().getHoverEvent() instanceof HoverEvent.ShowEntity show) {
			String name = nameOf(show.entity().uuid);
			if (name != null) {
				return name;
			}
		}
		// First, not best: the server tags the name it prints at the front of the line, so the author
		// comes before anybody the message happens to mention.
		for (Component child : node.getSiblings()) {
			String found = search(child);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	/** How the player list shows this player, which on a roleplay server is the character's name. */
	@Nullable
	private static String nameOf(UUID uuid) {
		ClientPacketListener handler = Minecraft.getInstance().getConnection();
		if (handler == null) {
			return null;
		}
		PlayerInfo entry = handler.getPlayerInfo(uuid);
		if (entry == null) {
			return null;
		}
		Component display = entry.getTabListDisplayName();
		return display != null ? display.getString() : entry.getProfile().name();
	}
}
