package dev.gordzy.playback.mixin;

import dev.gordzy.playback.Engine;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public class LocalPlayerMixin {
	/** /tick freeze leaves players moving, so paused playback stops the player here. */
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void playback$freeze(CallbackInfo ci) {
		if (Engine.holdPlayer()) {
			((LocalPlayer) (Object) this).setOldPosAndRot();
			ci.cancel();
		}
	}
}
