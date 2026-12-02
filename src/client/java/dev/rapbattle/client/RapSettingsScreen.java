package dev.rapbattle.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * Mod settings, split into categories instead of one wall of buttons: a rail on the left (звук / баттл / вид / сервис)
 * and a card on the right with that category's rows. The rows are drawn panels with switches and hand-drawn sliders, so
 * the screen looks like the battle HUD rather than a stack of vanilla buttons.
 * <p>
 * Everything is saved as soon as the screen closes; the beat volumes live here in "Звук" only, the old duplicate pair
 * on the main page is gone.
 */
public class RapSettingsScreen extends Screen {
	private static final String[] TABS = {"sound", "battle", "look", "service"};
	private static final int RAIL_W = 96, ROW = 22, GAP = 4;
	private static final int[] TAB_ICONS = {
		SettingsWidgets.Icons.SOUND, SettingsWidgets.Icons.BATTLE, SettingsWidgets.Icons.LOOK, SettingsWidgets.Icons.SERVICE
	};

	private final Screen parent;
	private int page;

	public RapSettingsScreen(Screen parent) {
		this(parent, 0);
	}

	public RapSettingsScreen(Screen parent, int page) {
		super(Text.translatable("rapbattle.settings.title"));
		this.parent = parent;
		this.page = Math.max(0, Math.min(TABS.length - 1, page));
	}

	@Override
	protected void init() {
		clearChildren();
		ClientConfig c = ClientConfig.get();
		int railX = 8, top = 34;
		for (int i = 0; i < TABS.length; i++) {
			final int index = i;
			addDrawableChild(new SettingsWidgets.Tab(railX, top + i * ROW, RAIL_W,
				Text.translatable("rapbattle.settings.tab." + TABS[i]), TAB_ICONS[i],
				() -> page == index, () -> {
					page = index;
					clearAndInit();
				}));
		}

		int x = railX + RAIL_W + 10;
		int contentW = Math.max(120, width - x - 10);
		int gridTop = top + 30;
		int cols = contentW >= 340 ? 2 : 1;
		int colW = (contentW - (cols - 1) * GAP) / cols;

		List<ClickableWidget> rows = switch (page) {
			case 0 -> soundRows(c);
			case 1 -> battleRows(c);
			case 2 -> lookRows(c);
			default -> serviceRows(c);
		};
		for (int i = 0; i < rows.size(); i++) {
			ClickableWidget row = rows.get(i);
			row.setX(x + (i % cols) * (colW + GAP));
			row.setY(gridTop + (i / cols) * ROW);
			row.setWidth(colW);
			addDrawableChild(row);
		}

		addDrawableChild(new SettingsWidgets.Action(width - 10 - 96, height - 26, 96,
			Text.translatable("rapbattle.settings.done"), Ui.GREEN, this::close));
	}

	// ---------------------------------------------------------------- pages

	/** Music, crowd and everything about the microphone. */
	private List<ClickableWidget> soundRows(ClientConfig c) {
		List<ClickableWidget> rows = new ArrayList<>();
		rows.add(new SettingsWidgets.Slider(0, 0, 10, c.beatVolume,
			v -> c.beatVolume = v.floatValue(), v -> percent("rapbattle.settings.beat_volume", v)));
		rows.add(new SettingsWidgets.Slider(0, 0, 10, c.spectatorBeatVolume,
			v -> c.spectatorBeatVolume = v.floatValue(), v -> percent("rapbattle.settings.spectator_beat_volume", v)));
		rows.add(new SettingsWidgets.Slider(0, 0, 10, c.crowdVolume,
			v -> c.crowdVolume = v.floatValue(), v -> percent("rapbattle.sound.crowd", v)));
		rows.add(new SettingsWidgets.Toggle(0, 0, 10, Text.translatable("rapbattle.sound.mute_game_music"),
			() -> c.muteGameMusicInBattle, v -> c.muteGameMusicInBattle = v));
		rows.add(new SettingsWidgets.Choice<>(0, 0, 10, Text.translatable("rapbattle.sound.backend"),
			List.of(0, 1, 2), Math.max(0, Math.min(2, c.micBackend)),
			i -> Text.translatable("rapbattle.sound.backend." + i), v -> c.micBackend = v));
		List<String> microphones = withDevices(c.micDevice, AudioDevices.inputs());
		rows.add(new SettingsWidgets.Choice<>(0, 0, 10, Text.translatable("rapbattle.sound.mic"),
			microphones, c.micDevice == null ? "" : c.micDevice, RapSettingsScreen::deviceName, v -> c.micDevice = v));
		List<String> speakers = withDevices(c.speakerDevice, AudioDevices.outputs());
		rows.add(new SettingsWidgets.Choice<>(0, 0, 10, Text.translatable("rapbattle.sound.speakers"),
			speakers, c.speakerDevice == null ? "" : c.speakerDevice, RapSettingsScreen::deviceName, v -> c.speakerDevice = v));
		rows.add(new SettingsWidgets.Slider(0, 0, 10, (c.micGainDb + 10) / 20.0,
			v -> c.micGainDb = (int) Math.round(v * 20 - 10),
			v -> {
				int db = (int) Math.round(v * 20 - 10);
				return Text.translatable("rapbattle.sound.gain_value", (db > 0 ? "+" : "") + db);
			}));
		rows.add(new SettingsWidgets.Action(0, 0, 10, Text.translatable("rapbattle.sound.check_mic"), Ui.GREEN, () -> {
			ClientConfig.save();
			client.setScreen(new MicTestScreen(this));
		}));
		return rows;
	}

	/** The beat, the camera, the dance and the latency calibration. */
	private List<ClickableWidget> battleRows(ClientConfig c) {
		List<ClickableWidget> rows = new ArrayList<>();
		rows.add(new SettingsWidgets.Toggle(0, 0, 10, Text.translatable("rapbattle.settings.real_beats"),
			() -> c.realBeats, v -> c.realBeats = v));
		rows.add(new SettingsWidgets.Toggle(0, 0, 10, Text.translatable("rapbattle.settings.intro"),
			() -> c.intro, v -> c.intro = v));
		rows.add(new SettingsWidgets.Toggle(0, 0, 10, Text.translatable("rapbattle.settings.camera_motion"),
			() -> c.cameraMotion, v -> c.cameraMotion = v));
		rows.add(new SettingsWidgets.Choice<>(0, 0, 10, Text.translatable("rapbattle.settings.victory_dance"),
			List.of(0, 1, 2, 3), Math.floorMod(c.victoryDance, 4),
			i -> Text.translatable("rapbattle.settings.dance." + i), v -> c.victoryDance = v));
		rows.add(new SettingsWidgets.Action(0, 0, 10, Text.translatable("rapbattle.settings.latency", c.latencyMs), Ui.CYAN,
			() -> client.setScreen(new CalibrationScreen(this))));
		SettingsWidgets.Action guide = new SettingsWidgets.Action(0, 0, 10, Text.translatable("rapbattle.settings.guide"), Ui.GOLD, () -> {
			if (client.getNetworkHandler() != null) {
				net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
					new dev.rapbattle.net.Payloads.ActionC2S("{\"type\":\"guide\"}"));
				client.setScreen(null);
			}
		});
		guide.active = client.getNetworkHandler() != null;
		rows.add(guide);
		return rows;
	}

	/** Animations, props, effects and the MC's handwriting. */
	private List<ClickableWidget> lookRows(ClientConfig c) {
		List<ClickableWidget> rows = new ArrayList<>();
		rows.add(new SettingsWidgets.Toggle(0, 0, 10, Text.translatable("rapbattle.settings.animations"),
			() -> c.animations, v -> c.animations = v));
		rows.add(new SettingsWidgets.Toggle(0, 0, 10, Text.translatable("rapbattle.settings.bling"),
			() -> c.bling, v -> c.bling = v));
		rows.add(new SettingsWidgets.Toggle(0, 0, 10, Text.translatable("rapbattle.settings.stage_fx"),
			() -> c.stageFx, v -> c.stageFx = v));
		rows.add(new SettingsWidgets.Toggle(0, 0, 10, Text.translatable("rapbattle.settings.spectator_hud"),
			() -> c.spectatorHud, v -> c.spectatorHud = v));
		rows.add(new SettingsWidgets.Action(0, 0, 10, Text.translatable("rapbattle.settings.style"), Ui.BOSS,
			() -> client.setScreen(new StyleScreen(this))));
		return rows;
	}

	/** Keys, models and the calibration, plus what this screen actually changes. */
	private List<ClickableWidget> serviceRows(ClientConfig c) {
		List<ClickableWidget> rows = new ArrayList<>();
		rows.add(new SettingsWidgets.Action(0, 0, 10, Text.translatable("rapbattle.settings.api_keys"), Ui.CYAN,
			() -> client.setScreen(new KeysScreen(this))));
		rows.add(new SettingsWidgets.Action(0, 0, 10, Text.translatable("rapbattle.settings.latency", c.latencyMs), Ui.GOLD,
			() -> client.setScreen(new CalibrationScreen(this))));
		rows.add(new SettingsWidgets.Action(0, 0, 10, Text.translatable("rapbattle.settings.style"), Ui.BOSS,
			() -> client.setScreen(new StyleScreen(this))));
		return rows;
	}

	// ---------------------------------------------------------------- helpers

	private static Text percent(String key, double value) {
		return Text.translatable("rapbattle.sound.percent", Text.translatable(key), Math.round(value * 100));
	}

	/** Every device, with "system default" first; a device that has gone away stays in the list instead of vanishing. */
	private static List<String> withDevices(String current, List<String> found) {
		List<String> list = new ArrayList<>();
		list.add("");
		list.addAll(found);
		if (current != null && !current.isBlank() && !list.contains(current)) list.add(current);
		return list;
	}

	private static Text deviceName(String name) {
		if (name == null || name.isEmpty()) return Text.translatable("rapbattle.sound.default_device");
		return Text.literal(name);
	}

	// ---------------------------------------------------------------- drawing

	@Override
	public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
		super.renderBackground(ctx, mouseX, mouseY, delta);
		int railX = 8, top = 34;
		// Rail: one dark plate behind the four categories.
		Ui.panel(ctx, railX - 4, top - 4, RAIL_W + 8, TABS.length * ROW + 6, Ui.GOLD, 0.85f);
		// Card for the open page.
		int x = railX + RAIL_W + 10;
		int contentW = Math.max(120, width - x - 10);
		Ui.panel(ctx, x - 6, top - 4, contentW + 12, height - top - 26, Ui.GOLD, 0.85f);
		ctx.drawTextWithShadow(textRenderer, Text.translatable("rapbattle.settings.page." + TABS[page]).copy().formatted(net.minecraft.util.Formatting.BOLD),
			x, top + 2, Ui.WHITE);
		ctx.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(
			Text.translatable("rapbattle.settings.page." + TABS[page] + ".hint").getString(), contentW), x, top + 14, Ui.DIM);
		// A slanted title tab in the corner, the same shape the HUD uses.
		Ui.tab(ctx, textRenderer, title.getString(), railX, 30, Ui.GOLD, Ui.WHITE);
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		super.render(ctx, mouseX, mouseY, delta);
		String hint = Text.translatable("rapbattle.settings.saved_hint").getString();
		ctx.drawTextWithShadow(textRenderer, Text.literal(hint), 10, height - 20, Ui.DIM);
	}

	@Override
	public void close() {
		ClientConfig.save();
		client.setScreen(parent);
	}
}
