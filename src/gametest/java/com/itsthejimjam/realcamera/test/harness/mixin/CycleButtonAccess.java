package com.itsthejimjam.realcamera.test.harness.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.network.chat.Component;

//? if >=26.4 {
/*@Mixin(net.minecraft.client.gui.components.AbstractCycleButton.class)
*///?} else
@Mixin(net.minecraft.client.gui.components.CycleButton.class)
public interface CycleButtonAccess {
	@Accessor("name")
	Component pm$name();
}
