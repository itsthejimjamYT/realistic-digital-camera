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

/** A print's size in the slot's corner, before Fabric had an event for it (skipped from 26.1). Before 1.20 the item renderer draws it. */
//? if >=1.20 {
@Mixin(GuiGraphicsExtractor.class)
//?} else
/*@Mixin(net.minecraft.client.renderer.entity.ItemRenderer.class)*/
public class ItemDecorationsMixin {
	//? if >=1.20 && <26.1 {
	/*@Inject(method = "renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At("TAIL"))
	private void realcamera$printSize(Font font, ItemStack stack, int x, int y, String text, CallbackInfo ci) {
		GuiGraphicsExtractor g = (GuiGraphicsExtractor) (Object) this;
		com.itsthejimjam.realcamera.client.Ui.push(g);
		// above the item, as the count is (the method is back on the item's own layer here)
		//? if <1.21.6
		/^g.pose().translate(0.0f, 0.0f, 200.0f);^/
		com.itsthejimjam.realcamera.client.print.PrintItemRenderer.decorate(g, font, stack, x, y);
		com.itsthejimjam.realcamera.client.Ui.pop(g);
	}
	*///?} else if <1.20 {
	/*@Inject(method = "renderGuiItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At("TAIL"))
	private void realcamera$printSize(Font font, ItemStack stack, int x, int y, String text, CallbackInfo ci) {
		com.mojang.blaze3d.vertex.PoseStack pose = new com.mojang.blaze3d.vertex.PoseStack();
		pose.translate(0, 0, ((net.minecraft.client.renderer.entity.ItemRenderer) (Object) this).blitOffset + 200);   // above the item, as the count is
		com.itsthejimjam.realcamera.client.print.PrintItemRenderer.decorate(new GuiGraphicsExtractor(pose), font, stack, x, y);
	}
	*///?}
}
