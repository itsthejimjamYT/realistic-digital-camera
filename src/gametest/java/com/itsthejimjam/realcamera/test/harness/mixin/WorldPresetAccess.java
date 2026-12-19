package com.itsthejimjam.realcamera.test.harness.mixin;

import org.spongepowered.asm.mixin.Mixin;

//? if <1.19 {
/*import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.worldselection.WorldPreset;

/^* Before 1.19: the flat world type is private to the Create World screen's list (Mcx.openCreateWorld). ^/
@Mixin(WorldPreset.class)
public interface WorldPresetAccess {
	@Accessor("FLAT")
	static WorldPreset pm$flat() {
		throw new AssertionError();
	}
}
*///?} else {
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;

/** Only used before 1.19 (the flat world type of the Create World screen): nothing here. */
@Mixin(CreateWorldScreen.class)
public interface WorldPresetAccess {
}
//?}
