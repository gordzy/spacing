package dev.gordzy.playback.mixin;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(KeyMapping.class)
public interface KeyMappingAccessor {
	@Accessor("clickCount")
	int playback$getClickCount();

	@Accessor("clickCount")
	void playback$setClickCount(int count);
}
