package com.itsthejimjam.realcamera.test.harness.impl;

/** Added to the game's Options by OptionsMixin. */
public interface OptionsHooks {
	/** Every option back to its value right after the Options were made (before the game applied its graphics preset). */
	void pm$restoreDefaults();

	//? if <1.19.3 {
	/*/^* Before 1.19.3: a sound category's volume without the sound manager (not made yet when the Options are). ^/
	void pm$setVolume(net.minecraft.sounds.SoundSource source, float volume);
	*///?}
}
