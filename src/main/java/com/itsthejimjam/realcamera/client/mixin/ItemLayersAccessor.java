package com.itsthejimjam.realcamera.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
//? if >=1.21.4 && <1.21.5 {
/*import org.spongepowered.asm.mixin.gen.Accessor;
*///?}
import net.minecraft.client.renderer.item.ItemStackRenderState;

/** 1.21.4 has no bounding box of an item's model: the tripod reads the first layer's baked model (skipped elsewhere).
 * Accessors only: a helper method here makes Mixin take it for an interface mixin and refuse it at start (seen 2026-12-19). */
@Mixin(ItemStackRenderState.class)
public interface ItemLayersAccessor {
	//? if >=1.21.4 && <1.21.5 {
	/*@Accessor("layers")
	ItemStackRenderState.LayerRenderState[] realcamera$layers();

	@Accessor("activeLayerCount")
	int realcamera$count();

	*///?}
}
