//? if >=26.4 {
/*package com.itsthejimjam.realcamera.client.mixin;

import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.block.ColorCollection;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/^* Since 26.4 a dye's colour lives only here (DyeColor.getTextureDiffuseColor is gone). ^/
@Mixin(DyedItemColor.class)
public interface DyedItemColorAccessor {
	@Accessor("DYE_COLORS")
	static ColorCollection<Integer> realcamera$dyeColors() {
		throw new AssertionError();
	}
}
*///?}
