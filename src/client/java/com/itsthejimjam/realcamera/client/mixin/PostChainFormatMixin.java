//? if >=26.2 {
package com.itsthejimjam.realcamera.client.mixin;

import java.util.Optional;

import com.itsthejimjam.realcamera.client.Photo16;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.GpuFormat;
//? if <26.4 {
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
//?}

import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostChainConfig;
import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The 16-bit photo chains: their work targets are 16 bits a channel (the game makes every post target 8-bit). */
@Mixin(PostChain.class)
public abstract class PostChainFormatMixin {
	//? if >=26.3 {
	/*@ModifyArg(method = "addToFrame", at = @At(value = "INVOKE",
			target = "Lcom/mojang/blaze3d/resource/RenderTargetDescriptor$TextureProperties;<init>(Lorg/joml/Vector4fc;Lcom/mojang/blaze3d/GpuFormat;)V"),
			index = 1)
	*///?} else {
	@ModifyArg(method = "addToFrame", at = @At(value = "INVOKE",
			target = "Lcom/mojang/blaze3d/resource/RenderTargetDescriptor;<init>(IIZLorg/joml/Vector4fc;Lcom/mojang/blaze3d/GpuFormat;)V"),
			index = 4)
	//?}
	private GpuFormat realcamera$format16(GpuFormat format) {
		return Photo16.isOurs(this) ? GpuFormat.RGBA16_UNORM : format;
	}

	// (since 26.4 a pipeline takes the format of what it draws into)
	//? if <26.4 {
	/** ... and their passes are built to draw into 16-bit targets (all but the last copy back to the game's picture). */
	@WrapOperation(method = "createPass", at = @At(value = "INVOKE",
			target = "Lcom/mojang/blaze3d/pipeline/RenderPipeline$Builder;build()Lcom/mojang/blaze3d/pipeline/RenderPipeline;"))
	private static RenderPipeline realcamera$pipeline16(RenderPipeline.Builder builder, Operation<RenderPipeline> original,
			@Local(argsOnly = true) PostChainConfig.Pass config, @Local(argsOnly = true) Identifier id) {
		if (Photo16.isChainId(id) && !PostChain.MAIN_TARGET_ID.equals(config.outputTarget())) {
			builder.withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA16_UNORM, ColorTargetState.WRITE_ALL));
		}
		return original.call(builder);
	}
	//?}
}
//?}
