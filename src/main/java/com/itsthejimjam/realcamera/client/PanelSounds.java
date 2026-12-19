package com.itsthejimjam.realcamera.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/**
 * Tactile UI feedback for the settings panel — a soft detent tick when a dial turns,
 * a firmer click when a setting is reset. Played only for the local player, never as a
 * world sound.
 */
public final class PanelSounds {

	private static final SoundEvent TICK = SoundEvents.COMPARATOR_CLICK;
	private static final SoundEvent CLICK = SoundEvents.STONE_BUTTON_CLICK_ON;
	private static final SoundEvent SNAP = SoundEvents.LEVER_CLICK;

	private PanelSounds() {
	}

	/** A crisp mirrorless-style shutter snap for a capture. */
	public static void shutter() {
		play(CLICK, 0.55f, 1.12f);
		play(SNAP, 0.30f, 1.5f);
	}

	/** A soft detent tick for turning a settings dial. {@code pos01} (0..1) nudges the
	 *  pitch so a run toward one end rises and toward the other falls. */
	public static void dialTick(float pos01) {
		play(TICK, 0.085f, 1.12f + 0.32f * Mc.clamp(pos01, 0.0f, 1.0f));
	}

	/** A single firm click for a discrete action — resetting a setting to default. */
	public static void resetClick() {
		play(TICK, 0.13f, 0.95f);
	}

	private static void play(SoundEvent sound, float volume, float pitch) {
		Minecraft.getInstance().getSoundManager()
				//? if <26.4 {
				.play(SimpleSoundInstance.forUI(sound, pitch, volume));
				//?} else
				/*.play(SimpleSoundInstance.forUI(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), pitch, volume));*/
	}
}
