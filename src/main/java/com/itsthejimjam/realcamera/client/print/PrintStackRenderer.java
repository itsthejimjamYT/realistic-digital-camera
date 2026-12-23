//? if !fabric && <1.21.4 {
/*package com.itsthejimjam.realcamera.client.print;

import com.itsthejimjam.realcamera.PhotoMode;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
//? if neoforge {
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
//?} else if >=1.19 {
/^import net.minecraftforge.client.extensions.common.IClientItemExtensions;
^///?} else
/^import net.minecraftforge.client.IItemRenderProperties;^/

/^* NeoForge and Forge before 1.21.4: the print with a photo (models/item/print_photo, builtin/entity) drawn by {@link PrintItemRenderer}. ^/
public final class PrintStackRenderer extends BlockEntityWithoutLevelRenderer {

	//? if neoforge || >=1.19 {
	public static final IClientItemExtensions LOOK = new IClientItemExtensions() {
		private PrintStackRenderer made;

		@Override
		public BlockEntityWithoutLevelRenderer getCustomRenderer() {
			return made == null ? made = new PrintStackRenderer() : made;   // the item is made before the game is
		}
	};
	//?} else {
	/^public static final IItemRenderProperties LOOK = new IItemRenderProperties() {
		private PrintStackRenderer made;

		@Override
		public BlockEntityWithoutLevelRenderer getItemStackRenderer() {
			return made == null ? made = new PrintStackRenderer() : made;   // the item is made before the game is
		}
	};
	^///?}

	private final PrintItemRenderer renderer = new PrintItemRenderer();

	private PrintStackRenderer() {
		super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
	}

	@Override
	public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
		renderer.render(renderer.extractArgument(stack), context, pose, buffers, light, overlay, false);
	}

	/^* A print with a photo turns into models/item/print_photo (the build adds the override). At client setup. ^/
	public static void property() {
		ItemProperties.register(PhotoMode.PRINT_ITEM, PhotoMode.id("printed"),
				(stack, level, entity, seed) -> com.itsthejimjam.realcamera.Comp.has(stack, PhotoMode.PRINT) ? 1.0f : 0.0f);
	}
}
*///?}
