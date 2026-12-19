//? if >=26.4 {
/*package com.itsthejimjam.realcamera.client.mixin;

import java.util.EnumMap;
import java.util.Map;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;

import net.minecraft.client.renderer.PostPass;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/^* Since 26.4 a pass states the format of what it draws into, always 8-bit here: the 16-bit photo's targets say theirs. ^/
@Mixin(PostPass.class)
public abstract class PostPassFormatMixin {
	@Unique
	private static final Map<GpuFormat, RenderPassLayout> realcamera$layouts = new EnumMap<>(GpuFormat.class);

	@ModifyExpressionValue(method = "lambda$addToFrame$1", at = @At(value = "FIELD",
			target = "Lnet/minecraft/client/renderer/RenderPassLayouts;COLOR_ONLY:Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout;"))
	private RenderPassLayout realcamera$layout(RenderPassLayout layout, @Local RenderTarget target) {
		GpuFormat f = target.getColorTexture() == null ? GpuFormat.RGBA8_UNORM : target.getColorTexture().getFormat();
		return f == GpuFormat.RGBA8_UNORM ? layout
				: realcamera$layouts.computeIfAbsent(f, k -> RenderPassLayout.simple("realcamera " + k, k));
	}
}
*///?}
