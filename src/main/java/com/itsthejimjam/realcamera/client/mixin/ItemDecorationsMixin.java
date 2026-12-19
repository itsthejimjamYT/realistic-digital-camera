package com.itsthejimjam.realcamera.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
//? if <26.1 {
/*import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.Font;
import net.minecraft.world.item.ItemStack;
*///?}
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A print's size in the slot's corner, before Fabric had an event for it (skipped from 26.1). */
@Mixin(GuiGraphicsExtractor.class)
public class ItemDecorationsMixin {
	//? if <26.1 {
	/*@Inject(method = "renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At("TAIL"))
	private void realcamera$printSize(Font font, ItemStack stack, int x, int y, String text, CallbackInfo ci) {
		com.itsthejimjam.realcamera.client.print.PrintItemRenderer.decorate((GuiGraphicsExtractor) (Object) this, font, stack, x, y);
	}
	*///?}
}
