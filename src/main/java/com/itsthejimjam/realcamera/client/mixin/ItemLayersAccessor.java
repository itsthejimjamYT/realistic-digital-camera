package com.itsthejimjam.realcamera.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
//? if >=1.21.4 && <1.21.5 {
/*import org.spongepowered.asm.mixin.gen.Accessor;
*///?}
import net.minecraft.client.renderer.item.ItemStackRenderState;

/** 1.21.4 has no bounding box of an item's model: the tripod reads the first layer's baked model (skipped elsewhere). */
@Mixin(ItemStackRenderState.class)
public interface ItemLayersAccessor {
	//? if >=1.21.4 && <1.21.5 {
	/*@Accessor("layers")
	ItemStackRenderState.LayerRenderState[] realcamera$layers();

	@Accessor("activeLayerCount")
	int realcamera$count();

	static net.minecraft.client.resources.model.BakedModel firstModel(ItemStackRenderState state) {
		ItemLayersAccessor a = (ItemLayersAccessor) state;
		return a.realcamera$count() > 0 ? ((ItemLayerAccessor) a.realcamera$layers()[0]).realcamera$model() : null;
	}
	*///?}
}
