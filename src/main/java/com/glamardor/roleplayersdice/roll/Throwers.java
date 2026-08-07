package com.glamardor.roleplayersdice.roll;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.UUID;

/**
 * Works out who threw a die, as a uuid.
 *
 * <p>Wanted for one thing only: the colour. A uuid is what decides it, and it is what makes the die
 * somebody throws the same colour as the subtitles they speak in — Voice Subtitles gets that uuid
 * handed to it by the voice packet, exact and always. A chat line is not so generous, so this asks
 * twice.
 *
 * <ol>
 * <li>The show_entity hover roleplay plugins hang on the name they print. It carries a uuid outright
 *     and is beyond argument when it is there.</li>
 * <li>Failing that, the name itself, looked up in the player list. On a roleplay server the tab list
 *     shows the character's name, which is exactly the name the line was printed with, so the two
 *     match far more often than not — and a name is all the server gave us.</li>
 * </ol>
 *
 * <p>Both may come up empty — an old version, a server that decorates nothing, a name the tab list
 * spells differently — and then the die is drawn in the plain colours. A wrong colour would be worse
 * than none: the whole point is that a colour means a person.
 */
final class Throwers {

	private Throwers() {
	}

	/** @return your own uuid, since your own roll needs nothing looked up */
	@Nullable
	static UUID self() {
		MinecraftClient client = MinecraftClient.getInstance();
		return client.player == null ? null : client.player.getUuid();
	}

	/** @return whoever the line is about, or {@code null} when it cannot be said with confidence */
	@Nullable
	static UUID of(Text message, String name) {
		UUID tagged = HoverNames.uuid(message);
		if (tagged != null) {
			return tagged;
		}
		return byName(name);
	}

	@Nullable
	private static UUID byName(String name) {
		if (name == null || name.isBlank()) {
			return null;
		}
		ClientPlayNetworkHandler handler = MinecraftClient.getInstance().getNetworkHandler();
		if (handler == null) {
			return null;
		}
		String wanted = name.trim().toLowerCase(Locale.ROOT);
		UUID found = null;
		for (PlayerListEntry entry : handler.getPlayerList()) {
			if (matches(entry, wanted)) {
				if (found != null) {
					// Two people the list calls the same thing. Better no colour than the wrong one.
					return null;
				}
				found = entry.getProfile().getId();
			}
		}
		return found;
	}

	private static boolean matches(PlayerListEntry entry, String wanted) {
		Text display = entry.getDisplayName();
		if (display != null && display.getString().trim().toLowerCase(Locale.ROOT).equals(wanted)) {
			return true;
		}
		String account = entry.getProfile().getName();
		return account != null && account.trim().toLowerCase(Locale.ROOT).equals(wanted);
	}
}
