package dev.gordzy.spacing;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** The sounds offered in the menu. The config file accepts any sound id, these are just the presets. */
public final class SpacingSounds {
	public record Preset(String id, String name) {}

	public static final Preset[] PRESETS = {
			new Preset("", "None"),
			new Preset("minecraft:block.note_block.pling", "Pling"),
			new Preset("minecraft:block.note_block.bell", "Bell"),
			new Preset("minecraft:block.note_block.chime", "Chime"),
			new Preset("minecraft:block.note_block.harp", "Harp"),
			new Preset("minecraft:block.note_block.hat", "Hat"),
			new Preset("minecraft:block.note_block.bit", "Bit"),
			new Preset("minecraft:block.note_block.xylophone", "Xylophone"),
			new Preset("minecraft:block.note_block.iron_xylophone", "Iron xylophone"),
			new Preset("minecraft:block.note_block.basedrum", "Bass drum"),
			new Preset("minecraft:block.note_block.bass", "Bass"),
			new Preset("minecraft:block.note_block.snare", "Snare"),
			new Preset("minecraft:block.note_block.banjo", "Banjo"),
			new Preset("minecraft:block.note_block.flute", "Flute"),
			new Preset("minecraft:block.note_block.guitar", "Guitar"),
			new Preset("minecraft:block.note_block.cow_bell", "Cow bell"),
			new Preset("minecraft:block.note_block.didgeridoo", "Didgeridoo"),
			new Preset("minecraft:entity.experience_orb.pickup", "XP orb"),
			new Preset("minecraft:entity.player.levelup", "Level up"),
			new Preset("minecraft:entity.arrow.hit_player", "Arrow ding"),
			new Preset("minecraft:entity.player.attack.crit", "Crit"),
			new Preset("minecraft:entity.player.attack.strong", "Strong hit"),
			new Preset("minecraft:entity.player.attack.knockback", "Knockback hit"),
			new Preset("minecraft:entity.player.attack.sweep", "Sweep"),
			new Preset("minecraft:entity.player.attack.weak", "Weak hit"),
			new Preset("minecraft:ui.button.click", "Click"),
			new Preset("minecraft:block.anvil.land", "Anvil"),
			new Preset("minecraft:entity.villager.no", "Villager no"),
			new Preset("minecraft:entity.villager.yes", "Villager yes"),
			new Preset("minecraft:block.bell.use", "Bell ring"),
			new Preset("minecraft:entity.item.pickup", "Item pickup"),
			new Preset("minecraft:block.amethyst_block.chime", "Amethyst"),
			new Preset("minecraft:entity.firework_rocket.blast", "Firework"),
			new Preset("minecraft:entity.chicken.egg", "Egg pop"),
	};

	private SpacingSounds() {}

	/** Index of the preset with this id, or -1 for a custom id typed into the config file. */
	public static int indexOf(String id) {
		for (int i = 0; i < PRESETS.length; i++) {
			if (PRESETS[i].id().equals(id)) {
				return i;
			}
		}
		return -1;
	}

	public static String nameOf(String id) {
		int i = indexOf(id);
		return i >= 0 ? PRESETS[i].name() : "Custom";
	}

	public static void play(SpacingConfig.TickStyle style) {
		if (style.sound == null || style.sound.isEmpty()) {
			return;
		}
		Identifier id = Identifier.tryParse(style.sound);
		if (id == null) {
			return;
		}
		SoundEvent event = SoundEvent.createVariableRangeEvent(id);
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, style.pitch, style.volume));
	}
}
