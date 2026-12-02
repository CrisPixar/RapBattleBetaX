package dev.rapbattle.client.mixin;

import dev.rapbattle.client.ClientConfig;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundSystem;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The crowd is a pile of ordinary vanilla sounds the server sends, so the only place a client can turn it down
 * separately from everything else is where the engine asks for the volume of one sound. Our own crowd sounds are all
 * in the mod namespace under crowd / shout / solo, so the check is cheap and cannot touch anything vanilla.
 */
@Mixin(SoundSystem.class)
public class CrowdVolumeMixin {

	@Inject(method = "getAdjustedVolume(Lnet/minecraft/client/sound/SoundInstance;)F", at = @At("RETURN"), cancellable = true)
	private void rapbattle$crowdVolume(SoundInstance sound, CallbackInfoReturnable<Float> cir) {
		float volume = cir.getReturnValueF();
		if (volume <= 0f) return;
		Identifier id = sound.getId();
		if (id == null || !"rapbattle".equals(id.getNamespace())) return;
		String path = id.getPath();
		if (!path.startsWith("crowd.") && !path.startsWith("shout") && !path.startsWith("solo.")) return;
		cir.setReturnValue(volume * ClientConfig.get().crowdVolume);
	}
}
