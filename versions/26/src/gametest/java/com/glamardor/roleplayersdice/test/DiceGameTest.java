package com.glamardor.roleplayersdice.test;

import com.glamardor.roleplayersdice.config.DiceConfig;
import com.glamardor.roleplayersdice.gui.ConfigScreenFactory;
import com.glamardor.roleplayersdice.gui.FallbackConfigScreen;
import com.glamardor.roleplayersdice.render.DiceOverlay;
import com.glamardor.roleplayersdice.roll.DiceGrab;
import com.glamardor.roleplayersdice.roll.RollDirector;
import com.glamardor.roleplayersdice.roll.RollOutcome;
import com.glamardor.roleplayersdice.roll.RollShow;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.sounds.SoundSource;

/**
 * Plays the mod the way a player would: sends /dice, waits for the die, clicks it, watches it land,
 * and checks that the held chat line comes back. Then the ways out (escape, damage), somebody
 * else's roll, a drag throw, the demo and both settings screens. Writes roleplayersdice-test.log
 * in the run folder and screenshots next to it.
 */
public final class DiceGameTest implements FabricClientGameTest {
	private final List<String> lines = new ArrayList<>();
	private int failures;

	@Override
	public void runTest(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0));
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			server.runCommand("time set noon");
			server.runCommand("weather clear");
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("gamemode survival @a");
			sp.getConnection().waitForChunksRender();
			ctx.waitTicks(20);
			ctx.runOnClient(mc -> {
				DiceConfig c = DiceConfig.get();
				c.enabled = true;
				c.autoRoll = false;
				c.animateOthers = false;
				c.dragToThrow = true;
				c.hideOriginalMessage = true;
			});

			check("key category has a name",
					ctx.computeOnClient(mc -> net.minecraft.locale.Language.getInstance().has("key.category.roleplayersdice.main")));

			ownRoll(ctx);
			clean(ctx);
			escape(ctx);
			clean(ctx);
			damage(ctx, server);
			clean(ctx);
			others(ctx, server);
			clean(ctx);
			drag(ctx);
			clean(ctx);
			demo(ctx);
			clean(ctx);
			settings(ctx);
			// Written before the world closes too: with a whole modpack loaded, leaving the world is
			// the part most likely to hang, and the results should not hang with it.
			write();
		} catch (RuntimeException e) {
			fail("crashed: " + e);
			StringBuilder trace = new StringBuilder();
			for (StackTraceElement el : e.getStackTrace()) {
				trace.append("\n        at ").append(el);
			}
			lines.add(trace.toString());
		}
		finish();
	}

	// ── The plain roll ───────────────────────────────────────────────────────

	private void ownRoll(ClientGameTestContext ctx) {
		lines.add("== own roll, thrown with a click");
		DiceTestServer.next = 13;
		int before = chatSize(ctx);
		ctx.runOnClient(mc -> mc.player.connection.sendCommand("dice 20 Скрытность в тенях"));
		check("die appears for own /dice", until(ctx, mc -> RollDirector.isShowing(), 3000));
		check("server line held out of chat", chatSize(ctx) == before);
		RollShow show = ctx.computeOnClient(mc -> RollDirector.current());
		if (show == null) {
			fail("no show to look at");
			return;
		}
		check("roll read as 13 of 20", show.roll().roll() == 13 && show.roll().max() == 20);
		check("recognised as own", show.roll().own());
		check("flavor taken from the command: '" + show.roll().flavor() + "'",
				show.roll().flavor().equals("Скрытность в тенях"));
		check("roller is the player: '" + show.roll().roller() + "'",
				show.roll().roller().equals(ctx.computeOnClient(mc -> mc.player.getName().getString())));
		check("outcome success (13/20)", show.outcome() == RollOutcome.SUCCESS);
		check("waiting for the click", show.isWaiting());
		waitMs(ctx, 900);
		check("overlay has drawn", DiceOverlay.hasDrawn());
		ctx.takeScreenshot("dice_01_waiting");

		float yaw = ctx.computeOnClient(mc -> mc.player.getYRot());
		ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		ctx.waitTicks(2);
		check("mouse hook live (click went through the MouseHandler mixin)", RollDirector.mouseHooked());
		check("click threw the die", !show.isWaiting());
		check("the click did not swing at the world",
				ctx.computeOnClient(mc -> mc.player.getAttackStrengthScale(0f) >= 1f));
		waitMs(ctx, 600);
		ctx.takeScreenshot("dice_02_spinning");
		check("die settles", until(ctx, mc -> show.isSettled(RollDirector.now()), 6000));
		check("landed face shows 13: " + show.faceValue(show.targetFace()), show.faceValue(show.targetFace()) == 13);
		check("faces carry no repeated numbers", distinctFaces(show));
		waitMs(ctx, 700);
		ctx.takeScreenshot("dice_03_result");
		check("camera did not turn", Math.abs(ctx.computeOnClient(mc -> mc.player.getYRot()) - yaw) < 0.01f);
		check("show ends", until(ctx, mc -> !RollDirector.isShowing(), 8000));
		check("held line printed afterwards", lastChat(ctx).contains("[13 из 20]"));
		check("line printed once", chatSize(ctx) == before + 1);
	}

	// ── Ways out ─────────────────────────────────────────────────────────────

	private void escape(ClientGameTestContext ctx) {
		lines.add("== escape dismisses");
		DiceTestServer.next = 1;
		int before = chatSize(ctx);
		ctx.runOnClient(mc -> mc.player.connection.sendCommand("dice d20 Прыжок"));
		check("die appears", until(ctx, mc -> RollDirector.isShowing(), 3000));
		check("outcome critical failure (1/20)", RollDirector.current() != null
				&& RollDirector.current().outcome() == RollOutcome.CRITICAL_FAILURE);
		waitMs(ctx, 300);
		ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
		ctx.waitTicks(2);
		check("die gone after escape", !ctx.computeOnClient(mc -> RollDirector.isShowing()));
		check("pause menu did not open on that press", ctx.computeOnClient(mc -> mc.gui.screen() == null));
		check("line printed", chatSize(ctx) == before + 1 && lastChat(ctx).contains("[1 из 20]"));
		ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
		ctx.waitTicks(2);
		check("second escape opens the menu as usual", ctx.computeOnClient(mc -> mc.gui.screen() != null));
		ctx.setScreen(() -> null);
		ctx.waitTicks(2);
	}

	private void damage(ClientGameTestContext ctx, TestServerContext server) {
		lines.add("== damage dismisses");
		DiceTestServer.next = 20;
		int before = chatSize(ctx);
		ctx.runOnClient(mc -> mc.player.connection.sendCommand("dice 20 Атака"));
		check("die appears", until(ctx, mc -> RollDirector.isShowing(), 3000));
		check("outcome critical success (20/20)", RollDirector.current() != null
				&& RollDirector.current().outcome() == RollOutcome.CRITICAL_SUCCESS);
		waitMs(ctx, 300);
		server.runCommand("damage @p 2 minecraft:generic");
		check("die gone after damage", until(ctx, mc -> !RollDirector.isShowing(), 2000));
		check("line printed", chatSize(ctx) == before + 1 && lastChat(ctx).contains("[20 из 20]"));
		server.runCommand("effect give @a minecraft:instant_health 1 5");
	}

	// ── Somebody else ────────────────────────────────────────────────────────

	private void others(ClientGameTestContext ctx, TestServerContext server) {
		lines.add("== other players' rolls");
		int before = chatSize(ctx);
		server.runCommand("tellraw @a \"Кастиэль Убеждение [7 из 20]\"");
		ctx.waitTicks(5);
		check("not animated by default, goes straight to chat",
				!ctx.computeOnClient(mc -> RollDirector.isShowing()) && lastChat(ctx).contains("[7 из 20]"));
		ctx.runOnClient(mc -> DiceConfig.get().animateOthers = true);
		before = chatSize(ctx);
		server.runCommand("tellraw @a \"Кастиэль Убеждение [17 из 20]\"");
		check("animated when turned on", until(ctx, mc -> RollDirector.isShowing(), 2000));
		RollShow show = ctx.computeOnClient(mc -> RollDirector.current());
		if (show != null) {
			check("not own", !show.roll().own());
			check("compact", show.compact());
			check("roller '" + show.roll().roller() + "'", show.roll().roller().equals("Кастиэль Убеждение")
					|| show.roll().roller().equals("Кастиэль"));
			check("throws itself", until(ctx, mc -> show.isSettled(RollDirector.now()), 6000));
			check("other die lands on 17", show.faceValue(show.targetFace()) == 17);
			waitMs(ctx, 600);
			ctx.takeScreenshot("dice_04_other");
		}
		check("other show ends", until(ctx, mc -> !RollDirector.isShowing(), 8000));
		check("line printed", chatSize(ctx) == before + 1 && lastChat(ctx).contains("[17 из 20]"));
		ctx.runOnClient(mc -> DiceConfig.get().animateOthers = false);
	}

	// ── Drag ─────────────────────────────────────────────────────────────────

	private void drag(ClientGameTestContext ctx) {
		lines.add("== drag throw");
		DiceTestServer.next = 4;
		ctx.runOnClient(mc -> mc.player.connection.sendCommand("dice 6 Ловкость"));
		check("d6 appears", until(ctx, mc -> RollDirector.isShowing(), 3000));
		RollShow show = ctx.computeOnClient(mc -> RollDirector.current());
		if (show == null) {
			return;
		}
		waitMs(ctx, 400);
		float yaw = ctx.computeOnClient(mc -> mc.player.getYRot());
		float pitch = ctx.computeOnClient(mc -> mc.player.getXRot());
		ctx.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		ctx.waitTicks(1);
		check("die picked up", DiceGrab.active());
		boolean grabbed = ctx.computeOnClient(mc -> mc.mouseHandler.isMouseGrabbed());
		lines.add("     mouse grabbed by the game: " + grabbed);
		for (int i = 0; i < 8; i++) {
			ctx.getInput().moveCursor(-30, -12);
			ctx.waitTick();
		}
		ctx.takeScreenshot("dice_05_dragging");
		check("die followed the pointer (" + DiceGrab.pointerX() + ", " + DiceGrab.pointerY() + ")",
				Math.abs(DiceGrab.pointerX()) > 5 || Math.abs(DiceGrab.pointerY()) > 5);
		check("camera held still while dragging",
				Math.abs(ctx.computeOnClient(mc -> mc.player.getYRot()) - yaw) < 0.01f
						&& Math.abs(ctx.computeOnClient(mc -> mc.player.getXRot()) - pitch) < 0.01f);
		for (int i = 0; i < 3; i++) {
			ctx.getInput().moveCursor(-60, -20);
			ctx.waitTick();
		}
		ctx.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		ctx.waitTicks(1);
		check("released die is thrown", !show.isWaiting());
		waitMs(ctx, 500);
		ctx.takeScreenshot("dice_06_thrown");
		check("settles", until(ctx, mc -> show.isSettled(RollDirector.now()), 6000));
		check("d6 lands on 4", show.faceValue(show.targetFace()) == 4);
		waitMs(ctx, 900);
		ctx.takeScreenshot("dice_07_d6_result");
		check("ends", until(ctx, mc -> !RollDirector.isShowing(), 8000));
	}

	// ── Commands and settings ────────────────────────────────────────────────

	private void demo(ClientGameTestContext ctx) {
		lines.add("== /rpdice demo");
		ctx.runOnClient(mc -> mc.player.connection.sendCommand("rpdice demo"));
		check("demo die appears", until(ctx, mc -> RollDirector.isShowing(), 2000));
		ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		check("demo ends", until(ctx, mc -> !RollDirector.isShowing(), 10000));
		ctx.runOnClient(mc -> mc.player.connection.sendCommand("rpdice off"));
		ctx.waitTicks(2);
		check("/rpdice off disables", !ctx.computeOnClient(mc -> DiceConfig.get().enabled));
		int before = chatSize(ctx);
		ctx.runOnClient(mc -> mc.player.connection.sendCommand("dice 20 Выключено"));
		ctx.waitTicks(10);
		check("disabled: no die, line passes", !RollDirector.isShowing() && chatSize(ctx) >= before + 1);
		ctx.runOnClient(mc -> mc.player.connection.sendCommand("rpdice on"));
		ctx.waitTicks(2);
		check("/rpdice on enables", ctx.computeOnClient(mc -> DiceConfig.get().enabled));
	}

	private void settings(ClientGameTestContext ctx) {
		lines.add("== settings");
		ctx.runOnClient(mc -> mc.player.connection.sendCommand("rpdice"));
		check("/rpdice opens a screen", until(ctx, mc -> mc.gui.screen() != null, 2000));
		lines.add("     screen: " + ctx.computeOnClient(mc -> mc.gui.screen().getClass().getName()));
		waitMs(ctx, 400);
		ctx.takeScreenshot("dice_08_settings_cloth");
		ctx.setScreen(() -> null);
		ctx.waitTicks(2);
		ctx.setScreen(() -> new FallbackConfigScreen(null));
		ctx.waitTicks(5);
		ctx.takeScreenshot("dice_09_settings_builtin");
		ctx.getInput().typeChars("звук");
		ctx.waitTicks(5);
		ctx.takeScreenshot("dice_10_settings_search");
		ctx.setScreen(() -> null);
		ctx.waitTicks(2);
		check("factory still builds", ctx.computeOnClient(mc -> ConfigScreenFactory.create(null) != null));
	}

	// ── Helpers ──────────────────────────────────────────────────────────────

	/** One section's leftover die must not become the next section's failure. */
	private void clean(ClientGameTestContext ctx) {
		if (ctx.computeOnClient(mc -> RollDirector.isShowing())) {
			lines.add("     (a die was left over from the section above; flushed)");
			ctx.runOnClient(mc -> RollDirector.flush());
		}
		ctx.waitTicks(2);
	}

	private static boolean distinctFaces(RollShow show) {
		java.util.Set<Integer> seen = new java.util.HashSet<>();
		for (int i = 0; i < show.solid().faceCount(); i++) {
			if (!seen.add(show.faceValue(i))) {
				return false;
			}
		}
		return true;
	}

	private static void waitMs(ClientGameTestContext ctx, long ms) {
		long end = System.currentTimeMillis() + ms;
		while (System.currentTimeMillis() < end) {
			ctx.waitTick();
		}
	}

	private static boolean until(ClientGameTestContext ctx, Predicate<Minecraft> p, long ms) {
		long end = System.currentTimeMillis() + ms;
		while (System.currentTimeMillis() < end) {
			if (ctx.computeOnClient(p::test)) {
				return true;
			}
			ctx.waitTick();
		}
		return ctx.computeOnClient(p::test);
	}

	@SuppressWarnings("unchecked")
	private static List<GuiMessage> chat(Minecraft mc) {
		try {
			Field f = ChatComponent.class.getDeclaredField("allMessages");
			f.setAccessible(true);
			return (List<GuiMessage>) f.get(mc.gui.hud.getChat());
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	private static int chatSize(ClientGameTestContext ctx) {
		return ctx.computeOnClient(mc -> chat(mc).size());
	}

	/** Newest first in the list. */
	private static String lastChat(ClientGameTestContext ctx) {
		return ctx.computeOnClient(mc -> {
			List<GuiMessage> all = chat(mc);
			return all.isEmpty() ? "" : all.get(0).content().getString();
		});
	}

	private void check(String what, boolean ok) {
		lines.add((ok ? "ok   " : "FAIL ") + what);
		if (!ok) {
			failures++;
		}
	}

	private void fail(String what) {
		check(what, false);
	}

	private void write() {
		List<String> out = new ArrayList<>(lines);
		out.add(failures == 0 ? "PASSED" : failures + " FAILED");
		try {
			Files.write(Path.of("roleplayersdice-test.log"), out);
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	private void finish() {
		write();
		if (failures > 0) {
			throw new AssertionError(failures + " checks failed, see roleplayersdice-test.log");
		}
	}
}
