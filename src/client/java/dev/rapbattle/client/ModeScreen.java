package dev.rapbattle.client;

import dev.rapbattle.battle.BattleMode;
import dev.rapbattle.net.Payloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.text.Text;

/**
 * 6.43: battle mode menu. First "with hints" or "freestyle", then the topic: random / one of the topics with
 * hints, no topic / one of the topics in freestyle. Every click goes to the server at once, so the lobby (or the
 * PvP invite on the other side) shows the choice live.
 */
public class ModeScreen extends Screen {
	private final boolean pvp;
	private boolean hints;
	private int topic;
	private long openedAt, lastHold;

	private ModeScreen(boolean pvp, boolean hints, int topic) {
		super(Text.translatable("rapbattle.mode.title"));
		this.pvp = pvp;
		this.hints = hints;
		this.topic = topic;
	}

	/** Opens the menu unless another screen is up (chat, inventory...); [M] in the lobby reopens it. */
	public static void open(boolean pvp, boolean hints, int topic) {
		MinecraftClient mc = MinecraftClient.getInstance();
		mc.execute(() -> {
			if (mc.currentScreen != null || mc.player == null) return;
			mc.setScreen(new ModeScreen(pvp, hints, topic));
		});
	}

	@Override
	protected void init() {
		openedAt = openedAt == 0 ? System.currentTimeMillis() : openedAt;
		int cx = width / 2;
		int y = Math.max(34, height / 2 - 92);
		int bw = 150, gap = 6;
		addDrawableChild(pick(Text.translatable("rapbattle.mode.hints"), hints, () -> setHints(true))
			.dimensions(cx - bw - gap / 2, y, bw, 20).build());
		addDrawableChild(pick(Text.translatable("rapbattle.mode.free"), !hints, () -> setHints(false))
			.dimensions(cx + gap / 2, y, bw, 20).build());

		int ty = y + 56;
		int first = hints ? BattleMode.RANDOM : BattleMode.NONE;
		String firstKey = hints ? "rapbattle.mode.topic_random" : "rapbattle.mode.topic_none";
		int tw = 120, cols = 2;
		int x0 = cx - (tw * cols + gap * (cols - 1)) / 2;
		int n = BattleMode.TOPICS + 1;
		for (int i = 0; i < n; i++) {
			int id = i == 0 ? first : i;
			Text label = i == 0 ? Text.translatable(firstKey) : Text.translatable("rapbattle.topic." + i);
			boolean sel = topic == id || (i == 0 && (topic == BattleMode.RANDOM || topic == BattleMode.NONE));
			int col = i % cols, row = i / cols;
			addDrawableChild(pick(label, sel, () -> setTopic(id))
				.dimensions(x0 + col * (tw + gap), ty + row * 22, tw, 20).build());
		}
		int by = ty + ((n + cols - 1) / cols) * 22 + 10;
		if (!pvp) {
			addDrawableChild(ButtonWidget.builder(Text.translatable("rapbattle.mode.go"), b -> {
				send();
				ClientPlayNetworking.send(new Payloads.ActionC2S("{\"type\":\"go\"}"));
				close();
			}).dimensions(cx - bw - gap / 2, by, bw, 20).build());
			addDrawableChild(ButtonWidget.builder(Text.translatable("rapbattle.mode.done"), b -> close())
				.dimensions(cx + gap / 2, by, bw, 20).build());
		} else {
			addDrawableChild(ButtonWidget.builder(Text.translatable("rapbattle.mode.done"), b -> close())
				.dimensions(cx - bw / 2, by, bw, 20).build());
		}
	}

	private ButtonWidget.Builder pick(Text label, boolean selected, Runnable onClick) {
		Text t = selected ? Text.literal("▶ ").append(label).append(" ◀").formatted(net.minecraft.util.Formatting.YELLOW) : label;
		return ButtonWidget.builder(t, b -> onClick.run());
	}

	private void setHints(boolean h) {
		if (hints == h) return;
		hints = h;
		// The first topic button changes meaning: "random" with hints, "no topic" in freestyle.
		if (topic == BattleMode.RANDOM || topic == BattleMode.NONE) topic = h ? BattleMode.RANDOM : BattleMode.NONE;
		send();
		rebuild();
	}

	private void setTopic(int id) {
		topic = id;
		send();
		rebuild();
	}

	private void rebuild() {
		clearChildren();
		init();
	}

	private void send() {
		ClientPlayNetworking.send(new Payloads.ActionC2S("{\"type\":\"mode\",\"hints\":" + hints + ",\"topic\":" + topic + "}"));
	}

	/** The call-out was answered: the caller's menu goes away. */
	public static void closePvp() {
		MinecraftClient mc = MinecraftClient.getInstance();
		mc.execute(() -> {
			if (mc.currentScreen instanceof ModeScreen s && s.pvp) s.close();
		});
	}

	@Override
	public void tick() {
		long now = System.currentTimeMillis();
		// The lobby (or the invite) waits while the menu is open.
		if (now - lastHold > 3000) {
			lastHold = now;
			ClientPlayNetworking.send(new Payloads.ActionC2S("{\"type\":\"mode_menu\"}"));
		}
		if (!pvp && !ClientBattle.inLobbyChallenger()) close();
		if (pvp && (ClientBattle.view != null || now - openedAt > 40_000)) close();
	}

	@Override
	public boolean shouldPause() { return false; }

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		super.render(ctx, mouseX, mouseY, delta);
		int cx = width / 2;
		int y = Math.max(34, height / 2 - 92);
		ctx.drawCenteredTextWithShadow(textRenderer, title, cx, y - 16, 0xFFFFE07A);
		String desc = I18n.translate(hints ? "rapbattle.mode.hints_desc" : "rapbattle.mode.free_desc");
		ctx.drawCenteredTextWithShadow(textRenderer, desc, cx, y + 26, 0xFFC8C8D8);
		ctx.drawCenteredTextWithShadow(textRenderer, I18n.translate("rapbattle.mode.topic_title"), cx, y + 43, 0xFFFFFFFF);
		String note = I18n.translate(pvp ? "rapbattle.mode.pvp_note" : "rapbattle.mode.lobby_note");
		ctx.drawCenteredTextWithShadow(textRenderer, note, cx, height - 16, 0xFF8A8AA0);
	}
}
