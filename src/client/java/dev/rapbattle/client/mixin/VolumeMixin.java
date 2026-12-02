package dev.rapbattle.client.mixin;

import dev.rapbattle.client.ClientBattle;
import dev.rapbattle.client.ClientConfig;
import dev.rapbattle.net.BattleView;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundSystem;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The mod's own volumes, applied where the engine asks for the volume of one sound: the engine asks once a tick for
 * every playing sound, so a slider moved in the middle of a round is heard immediately instead of at the next loop.
 * <p>
 * Beat: the looping beat is played at volume 1 and scaled here by the music setting of the player (or of the spectator).
 * Crowd: all our crowd, shout and solo sounds, scaled by the crowd slider.
 */
@Mixin(SoundSystem.class)
public class VolumeMixin {

	@Inject(method = "getAdjustedVolume(Lnet/minecraft/client/sound/SoundInstance;)F", at = @At("RETURN"), cancellable = true)
	private void rapbattle$volumes(SoundInstance sound, CallbackInfoReturnable<Float> cir) {
		float volume = cir.getReturnValueF();
		if (volume <= 0f) return;
		Identifier id = sound.getId();
		if (id == null || !"rapbattle".equals(id.getNamespace())) return;
		String path = id.getPath();
		ClientConfig cfg = ClientConfig.get();
		if (path.startsWith("beat.")) {
			BattleView view = ClientBattle.view;
			float chosen = view != null && view.spectator ? cfg.spectatorBeatVolume : cfg.beatVolume;
			cir.setReturnValue(volume * Math.max(0f, Math.min(1f, chosen)));
		} else if (path.startsWith("crowd.") || path.startsWith("shout") || path.startsWith("solo.")) {
			cir.setReturnValue(volume * Math.max(0f, Math.min(1f, cfg.crowdVolume)));
		}
	}
}
