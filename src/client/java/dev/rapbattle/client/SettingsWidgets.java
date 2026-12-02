package dev.rapbattle.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.screen.narration.NarrationPart;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The look of the settings screen: dark panels with an accent frame (the same language as the battle HUD), a slider
 * whose track is drawn by hand, a switch instead of an "On/Off" button, and rows that cycle through a list of choices.
 * All of them are real widgets, so clicking, keyboard focus and narration keep working.
 */
final class SettingsWidgets {
	private SettingsWidgets() {}

	static final int ROW_H = 20;

	/** A row: a dark panel with an accent frame that lights up on hover, and an action on click. */
	abstract static class Row extends ClickableWidget {
		Row(int x, int y, int w, Text label) {
			super(x, y, w, ROW_H, label);
		}

		/** What a click does; the click sound is played for every row. */
		protected abstract void press();

		@Override
		public void onClick(Click click, boolean doubled) {
			playDownSound(MinecraftClient.getInstance().getSoundManager());
			press();
		}

		@Override
		protected void appendClickableNarrations(NarrationMessageBuilder builder) {
			builder.put(NarrationPart.TITLE, getMessage());
		}

		/** The frame of every row: accent when the mouse is over it or the row is important. */
		void frame(DrawContext ctx, int mouseX, int mouseY, int accent) {
			boolean hover = isMouseOver(mouseX, mouseY);
			Ui.panel(ctx, getX(), getY(), getWidth(), getHeight(), hover ? Ui.GOLD : accent, hover ? 1f : 0.9f);
		}
	}

	/** Label on the left, a drawn switch on the right. Clicking the whole row flips it. */
	static final class Toggle extends Row {
		private final BooleanSupplier get;
		private final Consumer<Boolean> set;

		Toggle(int x, int y, int w, Text label, BooleanSupplier get, Consumer<Boolean> set) {
			super(x, y, w, label);
			this.get = get;
			this.set = set;
		}

		@Override
		protected void press() {
			set.accept(!get.getAsBoolean());
		}

		@Override
		protected void renderWidget(DrawContext ctx, int mouseX, int mouseY, float delta) {
			boolean on = get.getAsBoolean();
			boolean hover = isMouseOver(mouseX, mouseY);
			TextRenderer tr = MinecraftClient.getInstance().textRenderer;
			Ui.panel(ctx, getX(), getY(), getWidth(), getHeight(), on ? Ui.GREEN : hover ? Ui.GOLD : 0xFF3A3F55, on ? 1f : 0.9f);
			int h = 10, w = 22;
			int sx = getX() + getWidth() - w - 6, sy = getY() + (getHeight() - h) / 2;
			ctx.fill(sx, sy, sx + w, sy + h, on ? 0xFF2C6B48 : 0xFF232634);
			int knob = on ? sx + w - h : sx;
			ctx.fill(knob, sy, knob + h, sy + h, on ? Ui.WHITE : 0xFF6C7290);
			ctx.fill(sx, sy, sx + w, sy + 1, 0x40000000);
			ctx.drawTextWithShadow(tr, getMessage(), getX() + 6, getY() + 6, on ? Ui.WHITE : Ui.DIM);
		}
	}

	/** Label and current choice on one row; clicking picks the next one and wraps around. */
	static final class Choice<T> extends Row {
		private final List<T> values;
		private final Function<T, Text> name;
		private final Consumer<T> set;
		private T current;

		Choice(int x, int y, int w, Text label, List<T> values, T current, Function<T, Text> name, Consumer<T> set) {
			super(x, y, w, label);
			this.values = values;
			this.name = name;
			this.set = set;
			this.current = current;
		}

		@Override
		protected void press() {
			int i = values.indexOf(current);
			current = values.get((i + 1) % values.size());
			set.accept(current);
		}

		@Override
		protected void renderWidget(DrawContext ctx, int mouseX, int mouseY, float delta) {
			boolean hover = isMouseOver(mouseX, mouseY);
			TextRenderer tr = MinecraftClient.getInstance().textRenderer;
			frame(ctx, mouseX, mouseY, 0xFF3A3F55);
			// A little arrow, so it reads as "click to change" instead of "click to do".
			int ax = getX() + getWidth() - 11, ay = getY() + getHeight() / 2;
			ctx.fill(ax, ay, ax + 6, ay + 1, hover ? Ui.WHITE : Ui.DIM);
			ctx.fill(ax + 1, ay + 1, ax + 5, ay + 2, hover ? Ui.WHITE : Ui.DIM);
			ctx.fill(ax + 2, ay + 2, ax + 4, ay + 3, hover ? Ui.WHITE : Ui.DIM);
			ctx.drawTextWithShadow(tr, getMessage(), getX() + 6, getY() + 6, hover ? Ui.WHITE : Ui.DIM);
			Text value = name.apply(current);
			String shown = value.getString();
			int room = getWidth() - tr.getWidth(getMessage()) - 26;
			if (room < 24) return;
			shown = tr.trimToWidth(shown, room);
			ctx.drawTextWithShadow(tr, Text.literal(shown), getX() + getWidth() - tr.getWidth(shown) - 15, getY() + 6, Ui.GOLD);
		}
	}

	/** A plain action row: centred label, accent frame on hover. */
	static final class Action extends Row {
		private final int accent;
		private final Runnable action;

		Action(int x, int y, int w, Text label, int accent, Runnable action) {
			super(x, y, w, label);
			this.accent = accent;
			this.action = action;
		}

		@Override
		protected void press() {
			action.run();
		}

		@Override
		protected void renderWidget(DrawContext ctx, int mouseX, int mouseY, float delta) {
			boolean hover = isMouseOver(mouseX, mouseY);
			TextRenderer tr = MinecraftClient.getInstance().textRenderer;
			int colour = active ? hover ? accent : 0xFF3A3F55 : 0xFF2A2C38;
			Ui.panel(ctx, getX(), getY(), getWidth(), getHeight(), colour, active ? (hover ? 1f : 0.9f) : 0.6f);
			ctx.drawCenteredTextWithShadow(tr, getMessage(), getX() + getWidth() / 2, getY() + 6,
				active ? (hover ? Ui.WHITE : Ui.TEXT) : Ui.DIM);
		}
	}

	/** A category on the left rail: icon, label, and a lit frame while it is the open page. */
	static final class Tab extends Row {
		private final int icon;
		private final BooleanSupplier selected;
		private final Runnable action;

		Tab(int x, int y, int w, Text label, int icon, BooleanSupplier selected, Runnable action) {
			super(x, y, w, label);
			this.icon = icon;
			this.selected = selected;
			this.action = action;
		}

		@Override
		protected void press() {
			action.run();
		}

		@Override
		protected void renderWidget(DrawContext ctx, int mouseX, int mouseY, float delta) {
			boolean on = selected.getAsBoolean();
			boolean hover = isMouseOver(mouseX, mouseY);
			TextRenderer tr = MinecraftClient.getInstance().textRenderer;
			Ui.panel(ctx, getX(), getY(), getWidth(), getHeight(), on ? Ui.GOLD : hover ? Ui.CYAN : 0xFF3A3F55, on ? 1f : 0.85f);
			Icons.draw(ctx, icon, getX() + 6, getY() + 5, on ? Ui.GOLD : hover ? Ui.WHITE : Ui.DIM);
			ctx.drawTextWithShadow(tr, getMessage(), getX() + 21, getY() + 6, on ? Ui.WHITE : hover ? Ui.TEXT : Ui.DIM);
			if (on) ctx.fill(getX(), getY(), getX() + 2, getY() + getHeight(), Ui.GOLD);
		}
	}

	/** A hand-drawn slider: label and value on top, a glowing track at the bottom. Vanilla handles the dragging. */
	static final class Slider extends SliderWidget {
		private final Consumer<Double> apply;
		private final Function<Double, Text> label;

		Slider(int x, int y, int w, double value, Consumer<Double> apply, Function<Double, Text> label) {
			super(x, y, w, ROW_H, Text.empty(), Math.max(0, Math.min(1, value)));
			this.apply = apply;
			this.label = label;
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(label.apply(value));
		}

		@Override
		protected void applyValue() {
			apply.accept(value);
		}

		@Override
		public void renderWidget(DrawContext ctx, int mouseX, int mouseY, float delta) {
			boolean hover = isMouseOver(mouseX, mouseY) || isFocused();
			TextRenderer tr = MinecraftClient.getInstance().textRenderer;
			Ui.panel(ctx, getX(), getY(), getWidth(), getHeight(), hover ? Ui.GOLD : 0xFF3A3F55, 0.9f);
			int trackY = getY() + getHeight() - 8;
			int trackX = getX() + 6, trackW = getWidth() - 12;
			ctx.fill(trackX, trackY, trackX + trackW, trackY + 4, 0xFF12131C);
			int fillW = Math.round(trackW * (float) value);
			ctx.fill(trackX, trackY, trackX + fillW, trackY + 4, hover ? Ui.GOLD : Ui.CYAN);
			ctx.fill(trackX + fillW - 1, trackY - 2, trackX + fillW + 2, trackY + 6, Ui.WHITE);
			ctx.drawTextWithShadow(tr, getMessage(), getX() + 6, getY() + 4, hover ? Ui.WHITE : Ui.TEXT);
		}
	}

	/** Tiny pixel glyphs for the rail — drawn, not typed, so nothing depends on the font having the character. */
	static final class Icons {
		static final int SOUND = 0, BATTLE = 1, LOOK = 2, SERVICE = 3;

		private Icons() {}

		static void draw(DrawContext ctx, int icon, int x, int y, int color) {
			switch (icon) {
				case SOUND -> {
					// equaliser bars
					ctx.fill(x, y + 4, x + 2, y + 10, color);
					ctx.fill(x + 3, y + 1, x + 5, y + 10, color);
					ctx.fill(x + 6, y + 6, x + 8, y + 10, color);
				}
				case BATTLE -> {
					// a microphone: head, collar, stem, base
					ctx.fill(x + 2, y, x + 6, y + 4, color);
					ctx.fill(x + 1, y + 1, x + 2, y + 3, color);
					ctx.fill(x + 6, y + 1, x + 7, y + 3, color);
					ctx.fill(x + 1, y + 5, x + 7, y + 6, color);
					ctx.fill(x + 3, y + 6, x + 5, y + 9, color);
					ctx.fill(x + 1, y + 9, x + 7, y + 10, color);
				}
				case LOOK -> {
					// an eye
					ctx.fill(x, y + 4, x + 8, y + 6, color);
					ctx.fill(x + 1, y + 3, x + 7, y + 7, color);
					ctx.fill(x + 2, y + 2, x + 6, y + 8, color);
					ctx.fill(x + 3, y + 3, x + 5, y + 7, 0xFF14151F);
					ctx.fill(x + 3, y + 4, x + 5, y + 6, color);
				}
				default -> {
					// a spanner-ish cross for the service page
					ctx.fill(x + 3, y, x + 5, y + 10, color);
					ctx.fill(x, y + 3, x + 8, y + 5, color);
					ctx.fill(x + 2, y + 2, x + 6, y + 8, 0xFF14151F);
					ctx.fill(x + 3, y + 3, x + 5, y + 7, color);
				}
			}
		}
	}
}
