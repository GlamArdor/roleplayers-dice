package com.glamardor.roleplayersdice.roll;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Reads the name of whoever a chat line is about, out of the decoration the server already sends.
 *
 * <p>Roleplay plugins habitually attach a show_entity hover to the name they print — the tooltip
 * you get pointing at somebody's message — and that hover is, by its own definition, an entity type
 * and a uuid. So the thrower can be identified without asking the server for anything.
 *
 * <p>Kept apart from the rest of the chat handling for one reason: this is the only place in the
 * mod that touches a class Mojang reshaped inside the supported range. Before 1.21.5 that hover was
 * a different type entirely, and naming it here means the failure is a single
 * {@link NoClassDefFoundError} the first time a hover is examined, caught once and never risked
 * again — instead of an exception per message with a stack trace to match.
 */
final class HoverNames {

	private static boolean available = true;

	private HoverNames() {
	}

	/** @return the first tagged player's name, or {@code null} if the line carries none */
	@Nullable
	static String find(Text message) {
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
	static UUID uuid(Text message) {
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
	private static UUID searchUuid(Text node) {
		if (node.getStyle().getHoverEvent() instanceof HoverEvent.ShowEntity show) {
			return show.entity().uuid;
		}
		for (Text child : node.getSiblings()) {
			UUID found = searchUuid(child);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	@Nullable
	private static String search(Text node) {
		if (node.getStyle().getHoverEvent() instanceof HoverEvent.ShowEntity show) {
			String name = nameOf(show.entity().uuid);
			if (name != null) {
				return name;
			}
		}
		// First, not best: the server tags the name it prints at the front of the line, so the author
		// comes before anybody the message happens to mention.
		for (Text child : node.getSiblings()) {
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
		ClientPlayNetworkHandler handler = MinecraftClient.getInstance().getNetworkHandler();
		if (handler == null) {
			return null;
		}
		PlayerListEntry entry = handler.getPlayerListEntry(uuid);
		if (entry == null) {
			return null;
		}
		Text display = entry.getDisplayName();
		return display != null ? display.getString() : entry.getProfile().getName();
	}
}
