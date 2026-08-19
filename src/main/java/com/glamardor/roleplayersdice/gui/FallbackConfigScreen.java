package com.glamardor.roleplayersdice.gui;

import com.glamardor.roleplayersdice.config.ConfigScreenMarker;
import com.glamardor.roleplayersdice.config.DiceConfig;
import com.glamardor.roleplayersdice.config.DiceShape;
import com.glamardor.roleplayersdice.roll.RollOutcome;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.Selectable;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.ElementListWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The settings screen used when Cloth Config is not installed.
 *
 * <p>Same shape as the Cloth one on purpose: one long list with the section names in it, a search
 * box that looks through all of them at once, nothing hidden behind tabs, and no save button –
 * every widget writes straight into the live config as it is dragged, so the die on screen behind
 * it changes while you are still holding the mouse down.
 *
 * <p>Nothing is drawn behind it either. The world stays where it is, which is the whole reason the
 * "throw one" button is worth having.
 */
public class FallbackConfigScreen extends Screen {

	private static final int ROW_WIDTH = 310;

	@Nullable
	private final Screen parent;
	private final DiceConfig config = DiceConfig.get();
	private String filter = "";
	private OptionList list;
	private TextFieldWidget search;

	public FallbackConfigScreen(@Nullable Screen parent) {
		super(Text.translatable("roleplayersdice.config.title"));
		this.parent = parent;
		ConfigScreenMarker.mark(this);
	}

	/** Leaves the world – and the die being previewed over it – visible. */
	@Override
	public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
	}

	@Override
	protected void init() {
		search = new TextFieldWidget(this.textRenderer, this.width / 2 - 100, 20, 200, 18,
				Text.translatable("roleplayersdice.config.search"));
		search.setPlaceholder(Text.translatable("roleplayersdice.config.search")
				.copy().formatted(net.minecraft.util.Formatting.DARK_GRAY));
		search.setText(filter);
		search.setChangedListener(value -> {
			if (!value.equals(filter)) {
				filter = value;
				rebuildList();
			}
		});
		addDrawableChild(search);

		list = new OptionList(this.client, this.width, this.height - 96, 44, 25);
		buildOptions();
		addDrawableChild(list);

		ButtonWidget demo = ButtonWidget.builder(Text.translatable("roleplayersdice.config.demo"),
						button -> PreviewLoop.throwNow())
				.dimensions(this.width / 2 - 154, this.height - 54, 150, 20).build();
		demo.setTooltip(Tooltip.of(Text.translatable("roleplayersdice.config.demo.tooltip")));
		addDrawableChild(demo);

		ButtonWidget reset = ButtonWidget.builder(Text.translatable("roleplayersdice.config.reset"), button -> {
			config.resetToDefaults();
			clearAndInit();
		}).dimensions(this.width / 2 + 4, this.height - 54, 150, 20).build();
		reset.setTooltip(Tooltip.of(Text.translatable("roleplayersdice.config.reset.tooltip")));
		addDrawableChild(reset);

		addDrawableChild(ButtonWidget.builder(ScreenTexts.DONE, button -> close())
				.dimensions(this.width / 2 - 100, this.height - 28, 200, 20)
				.build());
	}

	/** Rebuilds only the list, so typing in the search box does not steal the caret from itself. */
	private void rebuildList() {
		remove(list);
		list = new OptionList(this.client, this.width, this.height - 96, 44, 25);
		buildOptions();
		addDrawableChild(list);
		setFocused(search);
	}

	private void buildOptions() {
		Section general = section("general");
		general.add(toggle("enabled", () -> config.enabled, value -> config.enabled = value));
		general.add(toggle("auto_roll", () -> config.autoRoll, value -> config.autoRoll = value));
		general.add(millisSlider("auto_roll_delay", config.autoRollDelayMs, 0, 5000,
				value -> config.autoRollDelayMs = value));
		general.add(secondsSlider("click_timeout", config.clickTimeoutMs, 1000, 60000,
				value -> config.clickTimeoutMs = value));
		general.add(toggle("skip_on_click", () -> config.skipOnClick, value -> config.skipOnClick = value));
		general.add(toggle("dismiss_on_escape", () -> config.dismissOnEscape,
				value -> config.dismissOnEscape = value));
		general.add(toggle("dismiss_on_damage", () -> config.dismissOnDamage,
				value -> config.dismissOnDamage = value));
		general.add(toggle("block_clicks", () -> config.blockClicks, value -> config.blockClicks = value));
		general.add(toggle("hide_original", () -> config.hideOriginalMessage,
				value -> config.hideOriginalMessage = value));
		general.add(toggle("animate_others", () -> config.animateOthers,
				value -> config.animateOthers = value));
		general.add(intSlider("max_queued", config.maxQueued, 1, 20, value -> config.maxQueued = value));
		general.flush();

		Section detection = section("detection");
		detection.add(textField("commands", String.join(", ", config.commandNames),
				value -> config.commandNames = splitList(value)));
		detection.add(textField("pattern", config.resultPattern, value -> config.resultPattern = value));
		detection.add(secondsSlider("match_window", config.matchWindowMs, 500, 30000,
				value -> config.matchWindowMs = value));
		detection.add(toggle("require_max_match", () -> config.requireMaxMatch,
				value -> config.requireMaxMatch = value));
		detection.flush();

		Section reading = section("reading");
		reading.add(percentSlider("success_from", config.successFromPercent, 0, 100,
				value -> config.successFromPercent = value));
		reading.add(percentSlider("critical_success_from", config.criticalSuccessFromPercent, 1, 100,
				value -> config.criticalSuccessFromPercent = value));
		reading.add(intSlider("critical_failure_up_to", config.criticalFailureUpTo, 0, 20,
				value -> config.criticalFailureUpTo = value));
		reading.flush();

		Section die = section("die");
		die.add(cycle("shape", () -> Text.translatable(config.shape.translationKey()), () -> {
			DiceShape[] all = DiceShape.values();
			config.shape = all[(config.shape.ordinal() + 1) % all.length];
		}));
		die.add(percentSlider("size", config.diceSizePercent, 40, 300,
				value -> config.diceSizePercent = value));
		die.add(pixelSlider("offset_x", config.offsetX, -600, 600, value -> config.offsetX = value));
		die.add(pixelSlider("offset_y", config.offsetY, -400, 400, value -> config.offsetY = value));
		die.add(percentSlider("number_scale", config.numberScalePercent, 50, 250,
				value -> config.numberScalePercent = value));
		die.add(toggle("face_numbers", () -> config.showFaceNumbers,
				value -> config.showFaceNumbers = value));
		die.add(toggle("pips_on_d6", () -> config.pipsOnD6, value -> config.pipsOnD6 = value));
		die.add(toggle("edges", () -> config.showEdges, value -> config.showEdges = value));
		die.add(toggle("glow", () -> config.showGlow, value -> config.showGlow = value));
		die.add(toggle("color_by_outcome", () -> config.colorDiceByOutcome,
				value -> config.colorDiceByOutcome = value));
		die.add(toggle("fidget", () -> config.fidget, value -> config.fidget = value));
		die.add(toggle("drag_to_throw", () -> config.dragToThrow,
				value -> config.dragToThrow = value));
		die.add(percentSlider("drag_sensitivity", config.dragSensitivityPercent, 25, 300,
				value -> config.dragSensitivityPercent = value));
		die.add(toggle("color_own_by_player", () -> config.colorOwnByPlayer,
				value -> config.colorOwnByPlayer = value));
		die.add(toggle("color_others_by_player", () -> config.colorOthersByPlayer,
				value -> config.colorOthersByPlayer = value));
		die.add(toggle("compact_others", () -> config.compactOthers,
				value -> config.compactOthers = value));
		die.add(percentSlider("compact_size", config.compactSizePercent, 25, 100,
				value -> config.compactSizePercent = value));
		die.flush();

		Section timing = section("timing");
		timing.add(millisSlider("fade_in", config.fadeInMs, 0, 3000, value -> config.fadeInMs = value));
		timing.add(millisSlider("spin", config.spinMs, 300, 10000, value -> config.spinMs = value));
		timing.add(millisSlider("hold", config.holdMs, 200, 15000, value -> config.holdMs = value));
		timing.add(millisSlider("fade_out", config.fadeOutMs, 0, 3000, value -> config.fadeOutMs = value));
		timing.flush();

		Section presentation = section("presentation");
		presentation.add(percentSlider("background_dim", config.backgroundDim, 0, 100,
				value -> config.backgroundDim = value));
		presentation.add(toggle("flash", () -> config.showFlash, value -> config.showFlash = value));
		presentation.add(toggle("outcome_text", () -> config.showOutcomeText,
				value -> config.showOutcomeText = value));
		presentation.add(toggle("roll_text", () -> config.showRollText, value -> config.showRollText = value));
		presentation.add(toggle("flavor_text", () -> config.showFlavor, value -> config.showFlavor = value));
		presentation.add(toggle("roller_text", () -> config.showRoller, value -> config.showRoller = value));
		presentation.add(percentSlider("text_width", config.textWidthPercent, 20, 100,
				value -> config.textWidthPercent = value));
		presentation.add(intSlider("text_rows", config.textMaxRows, 1, 8,
				value -> config.textMaxRows = value));
		presentation.add(toggle("hint", () -> config.showHint, value -> config.showHint = value));
		presentation.flush();

		Section colors = section("colors");
		colors.add(hexField("own_dice_color", () -> config.ownDiceColor, value -> config.ownDiceColor = value));
		colors.add(hexField("others_dice_color", () -> config.othersDiceColor,
				value -> config.othersDiceColor = value));
		colors.add(toggle("custom_colors", () -> config.customColors, value -> config.customColors = value));
		colors.add(colorField("color_critical_failure", RollOutcome.CRITICAL_FAILURE));
		colors.add(colorField("color_failure", RollOutcome.FAILURE));
		colors.add(colorField("color_success", RollOutcome.SUCCESS));
		colors.add(colorField("color_critical_success", RollOutcome.CRITICAL_SUCCESS));
		colors.flush();

		Section sound = section("sound");
		sound.add(toggle("sounds", () -> config.sounds, value -> config.sounds = value));
		sound.add(percentSlider("sound_volume", config.soundVolumePercent, 0, 200,
				value -> config.soundVolumePercent = value));
		sound.flush();
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 8, 0xFFFFFFFF);
		if (!ConfigScreenFactory.isClothPresent()) {
			context.drawCenteredTextWithShadow(this.textRenderer,
					Text.translatable("roleplayersdice.config.no_cloth"), this.width / 2,
					this.height - 66, 0xFF9A9A9A);
		}
	}

	@Override
	public void close() {
		DiceConfig.save();
		MinecraftClient.getInstance().setScreen(parent);
	}

	// ── Building blocks ──────────────────────────────────────────────────────

	/**
	 * One section of the list, held back until it is known whether the search left anything in it –
	 * a heading over nothing is worse than no heading.
	 */
	private final class Section {
		private final String name;
		private final List<ClickableWidget> kept = new ArrayList<>();

		private Section(String name) {
			this.name = name;
		}

		void add(Option option) {
			if (matches(option.key())) {
				kept.add(option.widget());
			}
		}

		void flush() {
			if (kept.isEmpty()) {
				return;
			}
			list.addHeader(Text.translatable("roleplayersdice.category." + name));
			for (ClickableWidget widget : kept) {
				list.addWidget(widget);
			}
		}
	}

	private Section section(String name) {
		return new Section(name);
	}

	/** A widget together with the key it was built from, which is what the search looks at. */
	private record Option(String key, ClickableWidget widget) {
	}

	private boolean matches(String key) {
		if (filter.isBlank()) {
			return true;
		}
		String needle = filter.toLowerCase(Locale.ROOT).trim();
		String label = Text.translatable("roleplayersdice.option." + key).getString().toLowerCase(Locale.ROOT);
		String tooltip = Text.translatable("roleplayersdice.option." + key + ".tooltip")
				.getString().toLowerCase(Locale.ROOT);
		return label.contains(needle) || tooltip.contains(needle) || key.contains(needle);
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

	private Option toggle(String key, Supplier<Boolean> getter, Consumer<Boolean> setter) {
		return cycle(key, () -> getter.get() ? ScreenTexts.ON : ScreenTexts.OFF,
				() -> setter.accept(!getter.get()));
	}

	private Option cycle(String key, Supplier<Text> value, Runnable onClick) {
		ButtonWidget button = ButtonWidget.builder(label(key, value.get()), widget -> {
			onClick.run();
			widget.setMessage(label(key, value.get()));
		}).dimensions(0, 0, ROW_WIDTH, 20).build();
		button.setTooltip(Tooltip.of(Text.translatable("roleplayersdice.option." + key + ".tooltip")));
		return new Option(key, button);
	}

	private Option textField(String key, String current, Consumer<String> setter) {
		TextFieldWidget field = new TextFieldWidget(this.textRenderer, 0, 0, ROW_WIDTH, 20,
				Text.translatable("roleplayersdice.option." + key));
		field.setMaxLength(512);
		field.setText(current);
		// Written back on every keystroke: there is no save button on this screen, and a field that
		// only committed on enter would quietly lose what was typed.
		field.setChangedListener(setter);
		field.setTooltip(Tooltip.of(Text.translatable("roleplayersdice.option." + key + ".tooltip")));
		return new Option(key, field);
	}

	/** A colour kept as text in the config, typed as hex here for the same reason. */
	private Option hexField(String key, Supplier<String> getter, Consumer<String> setter) {
		TextFieldWidget field = new TextFieldWidget(this.textRenderer, 0, 0, ROW_WIDTH, 20,
				Text.translatable("roleplayersdice.option." + key));
		field.setMaxLength(9);
		field.setText(getter.get());
		field.setChangedListener(setter);
		field.setTooltip(Tooltip.of(Text.translatable("roleplayersdice.option." + key + ".tooltip")));
		return new Option(key, field);
	}

	/** A colour, typed as hex. Cloth has a picker for this; vanilla widgets do not. */
	private Option colorField(String key, RollOutcome outcome) {
		TextFieldWidget field = new TextFieldWidget(this.textRenderer, 0, 0, ROW_WIDTH, 20,
				Text.translatable("roleplayersdice.option." + key));
		field.setMaxLength(9);
		field.setText(DiceConfig.hex(config.colorOf(outcome)));
		field.setChangedListener(value ->
				config.setColorOf(outcome, DiceConfig.parseColor(value, outcome.defaultColor())));
		field.setTooltip(Tooltip.of(Text.translatable("roleplayersdice.option." + key + ".tooltip")));
		return new Option(key, field);
	}

	private Option intSlider(String key, int current, int min, int max, Consumer<Integer> setter) {
		return new Option(key, new OptionSlider(key, current, min, max, setter,
				value -> Text.literal(String.valueOf(value))));
	}

	private Option percentSlider(String key, int current, int min, int max, Consumer<Integer> setter) {
		return new Option(key, new OptionSlider(key, current, min, max, setter,
				value -> Text.translatable("roleplayersdice.unit.percent", value)));
	}

	private Option pixelSlider(String key, int current, int min, int max, Consumer<Integer> setter) {
		return new Option(key, new OptionSlider(key, current, min, max, setter,
				value -> Text.translatable("roleplayersdice.unit.pixels", value)));
	}

	private Option millisSlider(String key, int current, int min, int max, Consumer<Integer> setter) {
		return new Option(key, new OptionSlider(key, current, min, max, setter,
				value -> Text.translatable("roleplayersdice.unit.millis", value)));
	}

	private Option secondsSlider(String key, int current, int min, int max, Consumer<Integer> setter) {
		return new Option(key, new OptionSlider(key, current, min, max, setter,
				value -> Text.translatable("roleplayersdice.unit.seconds",
						String.format("%.1f", value / 1000.0f))));
	}

	private static Text label(String key, Text value) {
		return Text.translatable("roleplayersdice.option." + key).copy().append(": ").append(value);
	}

	/** Slider over a whole-number range that writes straight back into the config object. */
	private static class OptionSlider extends SliderWidget {
		private final String key;
		private final int min;
		private final int max;
		private final Consumer<Integer> setter;
		private final Function<Integer, Text> display;

		OptionSlider(String key, int current, int min, int max, Consumer<Integer> setter,
				Function<Integer, Text> display) {
			super(0, 0, ROW_WIDTH, 20, Text.empty(),
					MathHelper.clamp((current - min) / (double) (max - min), 0.0, 1.0));
			this.key = key;
			this.min = min;
			this.max = max;
			this.setter = setter;
			this.display = display;
			setTooltip(Tooltip.of(Text.translatable("roleplayersdice.option." + key + ".tooltip")));
			updateMessage();
		}

		private int currentValue() {
			return (int) Math.round(min + (max - min) * this.value);
		}

		@Override
		protected void updateMessage() {
			setMessage(label(key, display.apply(currentValue())));
		}

		@Override
		protected void applyValue() {
			setter.accept(currentValue());
		}
	}

	private static class OptionList extends ElementListWidget<OptionList.Entry> {
		OptionList(MinecraftClient client, int width, int height, int y, int itemHeight) {
			super(client, width, height, y, itemHeight);
		}

		void addWidget(ClickableWidget widget) {
			addEntry(new WidgetEntry(widget));
		}

		void addHeader(Text text) {
			addEntry(new HeaderEntry(text));
		}

		@Override
		public int getRowWidth() {
			return ROW_WIDTH;
		}

		abstract static class Entry extends ElementListWidget.Entry<Entry> {
		}

		static class WidgetEntry extends Entry {
			private final ClickableWidget widget;

			WidgetEntry(ClickableWidget widget) {
				this.widget = widget;
			}

			@Override
			public void render(DrawContext context, int index, int y, int x, int entryWidth,
					int entryHeight, int mouseX, int mouseY, boolean hovered, float tickDelta) {
				widget.setX(x);
				widget.setY(y);
				widget.setWidth(entryWidth);
				widget.render(context, mouseX, mouseY, tickDelta);
			}

			@Override
			public List<? extends Element> children() {
				return List.of(widget);
			}

			@Override
			public List<? extends Selectable> selectableChildren() {
				return List.of(widget);
			}
		}

		static class HeaderEntry extends Entry {
			private final Text text;

			HeaderEntry(Text text) {
				this.text = text;
			}

			@Override
			public void render(DrawContext context, int index, int y, int x, int entryWidth,
					int entryHeight, int mouseX, int mouseY, boolean hovered, float tickDelta) {
				MinecraftClient client = MinecraftClient.getInstance();
				context.drawCenteredTextWithShadow(client.textRenderer, text,
						x + entryWidth / 2, y + 8, 0xFFE0C070);
			}

			@Override
			public List<? extends Element> children() {
				return List.of();
			}

			@Override
			public List<? extends Selectable> selectableChildren() {
				return List.of();
			}
		}
	}
}
