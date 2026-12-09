package com.glamardor.roleplayersdice.gui;

import com.glamardor.roleplayersdice.config.ConfigScreenMarker;
import com.glamardor.roleplayersdice.config.DiceConfig;
import com.glamardor.roleplayersdice.config.DiceShape;
import com.glamardor.roleplayersdice.roll.RollOutcome;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Cloth Config version of the settings screen.
 *
 * <p>Only ever reached by way of {@link ConfigScreenFactory}, which checks that Cloth is installed
 * first: naming these classes anywhere that runs unconditionally would break the mod for everybody
 * who does not have it.
 */
final class ClothConfigScreens {

	/** Widgets to read back into the config every tick, so the die follows the sliders. */
	private static final List<Runnable> LIVE = new ArrayList<>();

	private ClothConfigScreens() {
	}

	static Screen build(@Nullable Screen parent) {
		DiceConfig config = DiceConfig.get();
		DiceConfig defaults = new DiceConfig();
		LIVE.clear();

		ConfigBuilder builder = ConfigBuilder.create()
				.setParentScreen(parent)
				.setTitle(Component.translatable("roleplayersdice.config.title"))
				.setSavingRunnable(() -> {
					LivePreview.markSaved();
					DiceConfig.save();
				});

		// See the die while setting it up: a solid menu background would hide the very thing the
		// sliders are adjusting.
		builder.setTransparentBackground(true);
		// One long list with the categories down the side, rather than tabs. Tabbed, the search box
		// only looks inside the tab you are standing in, so finding a setting means knowing which
		// tab it lives in first – which is exactly what a search is for.
		builder.setGlobalized(true);
		builder.setGlobalizedExpanded(true);

		ConfigEntryBuilder entries = builder.entryBuilder();

		ConfigCategory general = category(builder, "general");
		general.addEntry(toggle(entries, "enabled", config.enabled, defaults.enabled,
				value -> config.enabled = value));
		general.addEntry(toggle(entries, "auto_roll", config.autoRoll, defaults.autoRoll,
				value -> config.autoRoll = value));
		general.addEntry(slider(entries, "auto_roll_delay", config.autoRollDelayMs,
				defaults.autoRollDelayMs, 0, 5000, value -> config.autoRollDelayMs = value,
				ClothConfigScreens::millis));
		general.addEntry(slider(entries, "click_timeout", config.clickTimeoutMs, defaults.clickTimeoutMs,
				1000, 60000, value -> config.clickTimeoutMs = value, ClothConfigScreens::seconds));
		general.addEntry(toggle(entries, "skip_on_click", config.skipOnClick, defaults.skipOnClick,
				value -> config.skipOnClick = value));
		general.addEntry(toggle(entries, "dismiss_on_escape", config.dismissOnEscape,
				defaults.dismissOnEscape, value -> config.dismissOnEscape = value));
		general.addEntry(toggle(entries, "dismiss_on_damage", config.dismissOnDamage,
				defaults.dismissOnDamage, value -> config.dismissOnDamage = value));
		general.addEntry(toggle(entries, "block_clicks", config.blockClicks, defaults.blockClicks,
				value -> config.blockClicks = value));
		general.addEntry(toggle(entries, "hide_original", config.hideOriginalMessage,
				defaults.hideOriginalMessage, value -> config.hideOriginalMessage = value));
		general.addEntry(toggle(entries, "animate_others", config.animateOthers, defaults.animateOthers,
				value -> config.animateOthers = value));
		general.addEntry(slider(entries, "max_queued", config.maxQueued, defaults.maxQueued, 1, 20,
				value -> config.maxQueued = value, value -> Component.literal(String.valueOf(value))));

		ConfigCategory detection = category(builder, "detection");
		var commands = entries.startStrField(option("commands"), String.join(", ", config.commandNames))
				.setDefaultValue(String.join(", ", defaults.commandNames))
				.setTooltip(tooltip("commands"))
				.setSaveConsumer(value -> config.commandNames = splitList(value))
				.build();
		detection.addEntry(commands);
		LIVE.add(() -> config.commandNames = splitList(commands.getValue()));
		var pattern = entries.startStrField(option("pattern"), config.resultPattern)
				.setDefaultValue(defaults.resultPattern)
				.setTooltip(tooltip("pattern"))
				.setSaveConsumer(value -> config.resultPattern = value)
				.build();
		detection.addEntry(pattern);
		LIVE.add(() -> config.resultPattern = pattern.getValue());
		detection.addEntry(slider(entries, "match_window", config.matchWindowMs, defaults.matchWindowMs,
				500, 30000, value -> config.matchWindowMs = value, ClothConfigScreens::seconds));
		detection.addEntry(toggle(entries, "require_max_match", config.requireMaxMatch,
				defaults.requireMaxMatch, value -> config.requireMaxMatch = value));

		ConfigCategory reading = category(builder, "reading");
		reading.addEntry(slider(entries, "success_from", config.successFromPercent,
				defaults.successFromPercent, 0, 100, value -> config.successFromPercent = value,
				ClothConfigScreens::percent));
		reading.addEntry(slider(entries, "critical_success_from", config.criticalSuccessFromPercent,
				defaults.criticalSuccessFromPercent, 1, 100,
				value -> config.criticalSuccessFromPercent = value, ClothConfigScreens::percent));
		reading.addEntry(slider(entries, "critical_failure_up_to", config.criticalFailureUpTo,
				defaults.criticalFailureUpTo, 0, 20, value -> config.criticalFailureUpTo = value,
				value -> Component.literal(String.valueOf(value))));

		ConfigCategory die = category(builder, "die");
		var shape = entries.startEnumSelector(option("shape"), DiceShape.class, config.shape)
				.setDefaultValue(defaults.shape)
				.setEnumNameProvider(value -> Component.translatable(((DiceShape) value).translationKey()))
				.setTooltip(tooltip("shape"))
				.setSaveConsumer(value -> config.shape = value)
				.build();
		die.addEntry(shape);
		LIVE.add(() -> config.shape = shape.getValue());
		die.addEntry(slider(entries, "size", config.diceSizePercent, defaults.diceSizePercent, 40, 300,
				value -> config.diceSizePercent = value, ClothConfigScreens::percent));
		die.addEntry(slider(entries, "offset_x", config.offsetX, defaults.offsetX, -600, 600,
				value -> config.offsetX = value, ClothConfigScreens::pixels));
		die.addEntry(slider(entries, "offset_y", config.offsetY, defaults.offsetY, -400, 400,
				value -> config.offsetY = value, ClothConfigScreens::pixels));
		die.addEntry(slider(entries, "number_scale", config.numberScalePercent,
				defaults.numberScalePercent, 50, 250, value -> config.numberScalePercent = value,
				ClothConfigScreens::percent));
		die.addEntry(toggle(entries, "face_numbers", config.showFaceNumbers, defaults.showFaceNumbers,
				value -> config.showFaceNumbers = value));
		die.addEntry(toggle(entries, "pips_on_d6", config.pipsOnD6, defaults.pipsOnD6,
				value -> config.pipsOnD6 = value));
		die.addEntry(toggle(entries, "edges", config.showEdges, defaults.showEdges,
				value -> config.showEdges = value));
		die.addEntry(toggle(entries, "glow", config.showGlow, defaults.showGlow,
				value -> config.showGlow = value));
		die.addEntry(toggle(entries, "color_by_outcome", config.colorDiceByOutcome,
				defaults.colorDiceByOutcome, value -> config.colorDiceByOutcome = value));
		die.addEntry(toggle(entries, "fidget", config.fidget, defaults.fidget,
				value -> config.fidget = value));
		die.addEntry(toggle(entries, "drag_to_throw", config.dragToThrow, defaults.dragToThrow,
				value -> config.dragToThrow = value));
		die.addEntry(slider(entries, "drag_sensitivity", config.dragSensitivityPercent,
				defaults.dragSensitivityPercent, 25, 300,
				value -> config.dragSensitivityPercent = value, ClothConfigScreens::percent));
		die.addEntry(toggle(entries, "color_own_by_player", config.colorOwnByPlayer,
				defaults.colorOwnByPlayer, value -> config.colorOwnByPlayer = value));
		die.addEntry(toggle(entries, "color_others_by_player", config.colorOthersByPlayer,
				defaults.colorOthersByPlayer, value -> config.colorOthersByPlayer = value));
		die.addEntry(toggle(entries, "compact_others", config.compactOthers, defaults.compactOthers,
				value -> config.compactOthers = value));
		die.addEntry(slider(entries, "compact_size", config.compactSizePercent,
				defaults.compactSizePercent, 25, 100, value -> config.compactSizePercent = value,
				ClothConfigScreens::percent));

		ConfigCategory timing = category(builder, "timing");
		timing.addEntry(slider(entries, "fade_in", config.fadeInMs, defaults.fadeInMs, 0, 3000,
				value -> config.fadeInMs = value, ClothConfigScreens::millis));
		timing.addEntry(slider(entries, "spin", config.spinMs, defaults.spinMs, 300, 10000,
				value -> config.spinMs = value, ClothConfigScreens::millis));
		timing.addEntry(slider(entries, "hold", config.holdMs, defaults.holdMs, 200, 15000,
				value -> config.holdMs = value, ClothConfigScreens::millis));
		timing.addEntry(slider(entries, "fade_out", config.fadeOutMs, defaults.fadeOutMs, 0, 3000,
				value -> config.fadeOutMs = value, ClothConfigScreens::millis));

		ConfigCategory presentation = category(builder, "presentation");
		presentation.addEntry(slider(entries, "background_dim", config.backgroundDim,
				defaults.backgroundDim, 0, 100, value -> config.backgroundDim = value,
				ClothConfigScreens::percent));
		presentation.addEntry(toggle(entries, "flash", config.showFlash, defaults.showFlash,
				value -> config.showFlash = value));
		presentation.addEntry(toggle(entries, "outcome_text", config.showOutcomeText,
				defaults.showOutcomeText, value -> config.showOutcomeText = value));
		presentation.addEntry(toggle(entries, "roll_text", config.showRollText, defaults.showRollText,
				value -> config.showRollText = value));
		presentation.addEntry(toggle(entries, "flavor_text", config.showFlavor, defaults.showFlavor,
				value -> config.showFlavor = value));
		presentation.addEntry(toggle(entries, "roller_text", config.showRoller, defaults.showRoller,
				value -> config.showRoller = value));
		presentation.addEntry(slider(entries, "text_width", config.textWidthPercent,
				defaults.textWidthPercent, 20, 100, value -> config.textWidthPercent = value,
				ClothConfigScreens::percent));
		presentation.addEntry(slider(entries, "text_rows", config.textMaxRows, defaults.textMaxRows,
				1, 8, value -> config.textMaxRows = value, value -> Component.literal(String.valueOf(value))));
		presentation.addEntry(toggle(entries, "hint", config.showHint, defaults.showHint,
				value -> config.showHint = value));

		ConfigCategory colors = category(builder, "colors");
		colors.addEntry(hex(entries, "own_dice_color", config.ownDiceColor, defaults.ownDiceColor,
				value -> config.ownDiceColor = value));
		colors.addEntry(hex(entries, "others_dice_color", config.othersDiceColor,
				defaults.othersDiceColor, value -> config.othersDiceColor = value));
		colors.addEntry(toggle(entries, "custom_colors", config.customColors, defaults.customColors,
				value -> config.customColors = value));
		colors.addEntry(color(entries, "color_critical_failure", RollOutcome.CRITICAL_FAILURE, config));
		colors.addEntry(color(entries, "color_failure", RollOutcome.FAILURE, config));
		colors.addEntry(color(entries, "color_success", RollOutcome.SUCCESS, config));
		colors.addEntry(color(entries, "color_critical_success", RollOutcome.CRITICAL_SUCCESS, config));

		ConfigCategory sound = category(builder, "sound");
		sound.addEntry(toggle(entries, "sounds", config.sounds, defaults.sounds,
				value -> config.sounds = value));
		sound.addEntry(slider(entries, "sound_volume", config.soundVolumePercent,
				defaults.soundVolumePercent, 0, 200, value -> config.soundVolumePercent = value,
				ClothConfigScreens::percent));

		Screen screen = ConfigScreenMarker.mark(builder.build());
		LivePreview.start(screen, LIVE);
		return screen;
	}

	// ── helpers ─────────────────────────────────────────────────────────────

	private static ConfigCategory category(ConfigBuilder builder, String name) {
		return builder.getOrCreateCategory(Component.translatable("roleplayersdice.category." + name));
	}

	private static Component option(String key) {
		return Component.translatable("roleplayersdice.option." + key);
	}

	private static Component tooltip(String key) {
		return Component.translatable("roleplayersdice.option." + key + ".tooltip");
	}

	private static Component percent(int value) {
		return Component.translatable("roleplayersdice.unit.percent", value);
	}

	private static Component pixels(int value) {
		return Component.translatable("roleplayersdice.unit.pixels", value);
	}

	private static Component millis(int value) {
		return Component.translatable("roleplayersdice.unit.millis", value);
	}

	private static Component seconds(int millis) {
		return Component.translatable("roleplayersdice.unit.seconds", String.format("%.1f", millis / 1000.0f));
	}

	private static List<String> splitList(String value) {
		List<String> parts = new ArrayList<>();
		for (String piece : value.split(",")) {
			String trimmed = piece.trim();
			if (!trimmed.isEmpty()) {
				parts.add(trimmed);
			}
		}
		return parts;
	}

	private static me.shedaniel.clothconfig2.gui.entries.BooleanListEntry toggle(
			ConfigEntryBuilder entries, String key, boolean current, boolean fallback,
			Consumer<Boolean> setter) {
		var entry = entries.startBooleanToggle(option(key), current)
				.setDefaultValue(fallback)
				.setTooltip(tooltip(key))
				.setSaveConsumer(setter)
				.build();
		LIVE.add(() -> setter.accept(entry.getValue()));
		return entry;
	}

	/** Cloth's sliders are whole numbers only, which is why every setting here is one. */
	private static me.shedaniel.clothconfig2.gui.entries.IntegerSliderEntry slider(
			ConfigEntryBuilder entries, String key, int current, int fallback, int min, int max,
			Consumer<Integer> setter, Function<Integer, Component> display) {
		var entry = entries.startIntSlider(option(key), clamp(current, min, max), min, max)
				.setDefaultValue(fallback)
				.setTextGetter(display::apply)
				.setTooltip(tooltip(key))
				.setSaveConsumer(setter)
				.build();
		LIVE.add(() -> setter.accept(entry.getValue()));
		return entry;
	}

	/**
	 * The two body colours, as pickers over the hex the config keeps.
	 *
	 * <p>Cloth's picker works in plain ints; the file stores text, because a colour anybody might
	 * want to edit by hand should look like a colour when they open it.
	 */
	private static me.shedaniel.clothconfig2.gui.entries.ColorEntry hex(
			ConfigEntryBuilder entries, String key, String current, String fallback,
			Consumer<String> setter) {
		var entry = entries.startColorField(option(key), DiceConfig.parseColor(current, 0xFFFFFFFF) & 0xFFFFFF)
				.setDefaultValue(DiceConfig.parseColor(fallback, 0xFFFFFFFF) & 0xFFFFFF)
				.setTooltip(tooltip(key))
				.setSaveConsumer(value -> setter.accept(DiceConfig.hex(value)))
				.build();
		LIVE.add(() -> setter.accept(DiceConfig.hex(entry.getValue())));
		return entry;
	}

	private static me.shedaniel.clothconfig2.gui.entries.ColorEntry color(
			ConfigEntryBuilder entries, String key, RollOutcome outcome, DiceConfig config) {
		var entry = entries.startColorField(option(key), config.colorOf(outcome) & 0xFFFFFF)
				.setDefaultValue(outcome.defaultColor() & 0xFFFFFF)
				.setTooltip(tooltip(key))
				.setSaveConsumer(value -> config.setColorOf(outcome, value))
				.build();
		LIVE.add(() -> config.setColorOf(outcome, entry.getValue()));
		return entry;
	}

	private static int clamp(int value, int min, int max) {
		return value < min ? min : Math.min(value, max);
	}
}
