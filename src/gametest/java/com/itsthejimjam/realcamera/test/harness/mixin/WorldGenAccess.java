package com.itsthejimjam.realcamera.test.harness.mixin;

import org.spongepowered.asm.mixin.Mixin;

//? if <1.19.4 {
/*import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.gui.components.EditBox;
//? if >=1.19
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.gui.screens.worldselection.WorldGenSettingsComponent;

/^* Before 1.19.4: the world type and seed part of the Create World screen (Mcx.openCreateWorld). ^/
@Mixin(WorldGenSettingsComponent.class)
public interface WorldGenAccess {
	@Accessor("seedEdit")
	EditBox pm$seedEdit();

	//? if >=1.19 {
	@Invoker("updateSettings")
	void pm$updateSettings(WorldCreationContext.Updater updater);
	//?} else {
	/^@Invoker("updateSettings")
	void pm$updateSettings(net.minecraft.world.level.levelgen.WorldGenSettings settings);
	^///?}
}
*///?} else {
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;

/** Only used before 1.19.4 (the world type and seed part of the Create World screen): nothing here. */
@Mixin(CreateWorldScreen.class)
public interface WorldGenAccess {
}
//?}
