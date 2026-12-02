package dev.rapbattle.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;

/**
 * "Звук": everything about what you hear and what hears you. The beat, the crowd, Minecraft's own music during a
 * battle, which microphone records your verse, which speakers the microphone check plays into, and the microphone
 * gain from -10 to +10 dB.
 */
public class SoundScreen extends Screen {
	private final Screen parent;

	public SoundScreen(Screen parent) {
		super(Text.translatable("rapbattle.sound.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		ClientConfig c = ClientConfig.get();
		int w = 300, x = width / 2 - w / 2;

		addDrawableChild(percent(x, 34, w, "rapbattle.sound.music", () -> c.beatVolume, v -> c.beatVolume = v.floatValue()));
		addDrawableChild(percent(x, 56, w, "rapbattle.sound.crowd", () -> c.crowdVolume, v -> c.crowdVolume = v.floatValue()));
		addDrawableChild(CyclingButtonWidget.onOffBuilder(c.muteGameMusicInBattle)
			.build(x, 78, w, 20, Text.translatable("rapbattle.sound.mute_game_music"), (b, v) -> c.muteGameMusicInBattle = v));

		// Which backend records. "Auto" is right for almost everyone; the other two exist because on some systems one
		// of them is simply broken, and being able to say which is more useful than guessing.
		addDrawableChild(CyclingButtonWidget.<Integer>builder(i -> Text.translatable("rapbattle.sound.backend." + i),
				Math.max(0, Math.min(2, c.micBackend)))
			.values(List.of(0, 1, 2))
			.build(x, 100, w, 20, Text.translatable("rapbattle.sound.backend"), (b, v) -> c.micBackend = v));

		addDrawableChild(CyclingButtonWidget.<String>builder(name -> Text.literal(deviceLabel(name)),
				present(c.micDevice))
			.values(deviceChoices(c.micDevice, AudioDevices.inputs()))
			.build(x, 122, w, 20, Text.translatable("rapbattle.sound.mic"), (b, v) -> c.micDevice = v));

		addDrawableChild(CyclingButtonWidget.<String>builder(name -> Text.literal(deviceLabel(name)),
				present(c.speakerDevice))
			.values(deviceChoices(c.speakerDevice, AudioDevices.outputs()))
			.build(x, 144, w, 20, Text.translatable("rapbattle.sound.speakers"), (b, v) -> c.speakerDevice = v));

		addDrawableChild(new SliderWidget(x, 166, w, 20, Text.empty(), (c.micGainDb + 10) / 20.0) {
			{
				updateMessage();
			}

			@Override
			protected void updateMessage() {
				int db = gain();
				setMessage(Text.translatable("rapbattle.sound.gain_value", (db > 0 ? "+" : "") + db));
			}

			@Override
			protected void applyValue() {
				c.micGainDb = gain();
			}

			private int gain() {
				return Math.round((float) (value * 20 - 10));
			}
		});

		// Check and Done share the last row so the screen never runs off a short (phone) GUI height.
		addDrawableChild(ButtonWidget.builder(Text.translatable("rapbattle.sound.check_mic"), b -> {
			ClientConfig.save();
			client.setScreen(new MicTestScreen(this));
		}).dimensions(x, 190, 196, 20).build());

		addDrawableChild(ButtonWidget.builder(Text.translatable("rapbattle.sound.done"), b -> close())
			.dimensions(x + 200, 190, 100, 20).build());
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		super.render(ctx, mouseX, mouseY, delta);
		ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, 12, Ui.WHITE);
		ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable("rapbattle.sound.hint"), width / 2, 24, 0xFF9AA0B8);
	}

	/** Empty name = the system default; a device that has been unplugged stays in the list so it is not lost silently. */
	private static List<String> deviceChoices(String current, List<String> found) {
		List<String> list = new ArrayList<>();
		list.add(AudioDevices.DEFAULT);
		list.addAll(found);
		if (current != null && !current.isBlank() && !list.contains(current)) list.add(current);
		return list;
	}

	private static String present(String current) {
		return current == null || current.isBlank() ? AudioDevices.DEFAULT : current;
	}

	private String deviceLabel(String name) {
		if (name == null || name.isEmpty()) return Text.translatable("rapbattle.sound.default_device").getString();
		return textRenderer.trimToWidth(name, 150);
	}

	/** A 0..1 slider that shows whole percents, like the beat sliders on the settings screen. */
	private static SliderWidget percent(int x, int y, int w, String key, DoubleSupplier get, Consumer<Double> set) {
		return new SliderWidget(x, y, w, 20, Text.empty(), Math.max(0, Math.min(1, get.getAsDouble()))) {
			{
				updateMessage();
			}

			@Override
			protected void updateMessage() {
				setMessage(Text.translatable("rapbattle.sound.percent", Text.translatable(key), Math.round(value * 100)));
			}

			@Override
			protected void applyValue() {
				set.accept(value);
			}
		};
	}

	@Override
	public void close() {
		ClientConfig.save();
		client.setScreen(parent);
	}
}
