package dev.gordzy.playback.mixin;

import dev.gordzy.playback.Engine;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
	/** Your real mouse must not fight the macro. */
	@Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
	private void playback$lockMouse(double movementTime, CallbackInfo ci) {
		if (Engine.isPlaying()) ci.cancel();
	}

	/** Runs once per rendered frame, after the camera has turned. */
	@Inject(method = "handleAccumulatedMovement", at = @At("TAIL"))
	private void playback$frame(CallbackInfo ci) {
		Engine.onFrame();
	}
}
