package dev.rapbattle.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;

/**
 * "Проверить микрофон": the game goes silent, the chosen microphone is played back through the chosen speakers, and a
 * bar shows how loud you are — green when you are nearly silent, yellow in the sweet spot, red when you clip. Level
 * and peak hold are drawn per frame, so you can set the gain slider and see the result at once.
 */
public class MicTestScreen extends Screen {
	private final Screen parent;
	private final MicMonitor monitor = new MicMonitor();
	private final float[] volumes = new float[SoundCategory.values().length];
	private boolean muted;
	private String error = "";
	private float shown, peak;
	private long peakAt;

	public MicTestScreen(Screen parent) {
		super(Text.translatable("rapbattle.mictest.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		muteGame();
		String err = monitor.start();
		if (err != null) {
			String[] parts = err.split("\\|", 2);
			error = Text.translatable(parts[0], parts.length > 1 ? parts[1] : "").getString();
		}
		addDrawableChild(ButtonWidget.builder(Text.translatable("rapbattle.mictest.back"), b -> close())
			.dimensions(width / 2 - 100, height - 28, 200, 20).build());
		ClientConfig.save();
	}

	/** All game sound off while you listen to yourself. */
	private void muteGame() {
		if (muted) return;
		SoundCategory[] cats = SoundCategory.values();
		for (int i = 0; i < cats.length; i++) {
			volumes[i] = volume(cats[i]);
			setVolume(cats[i], 0f);
		}
		muted = true;
	}

	private void unmuteGame() {
		if (!muted) return;
		SoundCategory[] cats = SoundCategory.values();
		for (int i = 0; i < cats.length; i++) setVolume(cats[i], volumes[i]);
		muted = false;
	}

	/** Volume options are boxed as Double on some versions and Float on others: go through a raw option. */
	@SuppressWarnings("rawtypes")
	private float volume(SoundCategory cat) {
		SimpleOption option = client.options.getSoundVolumeOption(cat);
		Object v = option.getValue();
		return v instanceof Number n ? n.floatValue() : 0f;
	}

	@SuppressWarnings({"rawtypes", "unchecked"})
	private void setVolume(SoundCategory cat, float value) {
		SimpleOption option = client.options.getSoundVolumeOption(cat);
		// Write back the same boxed type the option came with, or it throws on a type mismatch.
		option.setValue(option.getValue() instanceof Float ? (Object) value : (Object) (double) value);
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		super.render(ctx, mouseX, mouseY, delta);
		ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, 12, Ui.WHITE);
		int x = width / 2 - 150, w = 300;

		// Fast attack, slow release: the bar jumps on a clap and fades like a real level meter.
		float now = monitor.level;
		shown = Math.max(now, shown - 0.02f);
		if (shown >= peak) {
			peak = shown;
			peakAt = System.currentTimeMillis();
		} else if (System.currentTimeMillis() - peakAt > 1200) {
			peak = Math.max(shown, peak - 0.01f);
		}

		if (!error.isEmpty()) {
			int y = 60;
			for (var line : textRenderer.wrapLines(Text.literal(error), w)) {
				ctx.drawCenteredTextWithShadow(textRenderer, line, width / 2, y, Ui.LOSS);
				y += 10;
			}
		}

		for (var line : textRenderer.wrapLines(Text.translatable("rapbattle.mictest.hint"), w)) {
			ctx.drawTextWithShadow(textRenderer, line, x, 34, 0xFF9AA0B8);
		}

		// Meter: green -> yellow -> red, one segment per 2 % so it reads at a glance.
		int my = 96, mh = 26, segments = 50, sw = w / segments;
		ctx.fill(x - 2, my - 2, x + w + 2, my + mh + 2, 0xFF101018);
		for (int i = 0; i < segments; i++) {
			float at = (i + 0.5f) / segments;
			boolean lit = at <= shown;
			int color = at < 0.6f ? 0xFF4CD97B : at < 0.85f ? 0xFFE8C14A : 0xFFE8333F;
			ctx.fill(x + i * sw, my, x + i * sw + sw - 1, my + mh, lit ? color : (color & 0xFFFFFF) | 0x22000000);
		}
		// Peak hold: a white tick that shows how close you came to clipping.
		int peakX = x + Math.round(peak * w);
		ctx.fill(peakX, my - 6, peakX + 2, my + mh + 6, 0xFFFFFFFF);

		ctx.drawTextWithShadow(textRenderer, Text.translatable("rapbattle.mictest.quiet"), x, my + mh + 6, 0xFF4CD97B);
		String loud = Text.translatable("rapbattle.mictest.loud").getString();
		ctx.drawTextWithShadow(textRenderer, Text.literal(loud), x + w - textRenderer.getWidth(loud), my + mh + 6, 0xFFE8333F);

		String level = Text.translatable("rapbattle.mictest.level", Math.round(shown * 100)).getString();
		ctx.drawCenteredTextWithShadow(textRenderer, Text.literal(level), width / 2, my + mh + 20, Ui.TEXT);

		String device = ClientConfig.get().micDevice;
		Text mic = device.isEmpty()
			? Text.translatable("rapbattle.mictest.mic_default", Math.round(ClientConfig.get().micGainDb))
			: Text.translatable("rapbattle.mictest.mic_named", device, Math.round(ClientConfig.get().micGainDb));
		ctx.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(mic.getString(), w), width / 2, my + mh + 34, 0xFF9AA0B8);

		if (!monitor.audible && error.isEmpty() && monitor.isRunning()) {
			ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable("rapbattle.mictest.silent_out"), width / 2, my + mh + 48, Ui.YELLOW);
		}
	}

	@Override
	public void removed() {
		monitor.stop();
		unmuteGame();
		super.removed();
	}

	@Override
	public void close() {
		client.setScreen(parent);
	}
}
