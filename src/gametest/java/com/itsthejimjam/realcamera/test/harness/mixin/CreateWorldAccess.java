package com.itsthejimjam.realcamera.test.harness.mixin;

import org.spongepowered.asm.mixin.Mixin;
//? if <1.19.4
/*import org.spongepowered.asm.mixin.gen.Accessor;*/

import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;

/** Before 1.19.4 the Create World screen keeps its game rules and folder name to itself (Mcx.openCreateWorld). */
@Mixin(CreateWorldScreen.class)
public interface CreateWorldAccess {
	//? if <1.19.4 {
	/*@Accessor("gameRules")
	net.minecraft.world.level.GameRules pm$gameRules();

	@Accessor("resultFolder")
	String pm$resultFolder();
	*///?}
}
