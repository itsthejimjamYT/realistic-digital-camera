package com.itsthejimjam.realcamera.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
//? if >=1.21.4 && <1.21.5 {
/*import org.spongepowered.asm.mixin.gen.Accessor;
*///?}
import net.minecraft.client.renderer.item.ItemStackRenderState;

/** A layer's baked model in 1.21.4 (see {@link ItemLayersAccessor}; skipped elsewhere). */
@Mixin(ItemStackRenderState.LayerRenderState.class)
public interface ItemLayerAccessor {
	//? if >=1.21.4 && <1.21.5 {
	/*@Accessor("model")
	net.minecraft.client.resources.model.BakedModel realcamera$model();
	*///?}
}
