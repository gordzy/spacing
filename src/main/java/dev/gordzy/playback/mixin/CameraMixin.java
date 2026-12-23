package dev.gordzy.playback.mixin;

import dev.gordzy.playback.Engine;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow private boolean detached;

	@Shadow protected abstract void setPosition(Vec3 pos);

	@Shadow protected abstract void setRotation(float yaw, float pitch);

	@Inject(method = "setup", at = @At("TAIL"))
	private void playback$freecam(CallbackInfo ci) {
		if (!Engine.freecam) return;
		detached = true; // draw your own body
		setRotation(Engine.camYaw, Engine.camPitch);
		setPosition(new Vec3(Engine.camX, Engine.camY, Engine.camZ));
	}
}
