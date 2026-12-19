package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.PhotoCapture;

import net.minecraft.client.Camera;
//? if >=26.1
import net.minecraft.client.renderer.state.level.CameraRenderState;

import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A tiled photo draws one part of the picture a frame: the projection the frame is drawn with is narrowed to that
 * part here (the camera itself, and what the game culls for, stay those of the whole picture).
 * The shift lens (Lens) moves the drawn projection off centre, and the culling projection the same way.
 */
//? if >=26.1 {
@Mixin(Camera.class)
//?} else
/*@Mixin(net.minecraft.client.renderer.GameRenderer.class)*/
public class CameraTileMixin {

	//? if >=26.1 {
	//? if >=26.3 {
	/*@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void realcamera$tile(CameraRenderState state, net.minecraft.client.DeltaTracker delta, CallbackInfo ci) {
	*///?} else {
	@Inject(method = "extractRenderState(Lnet/minecraft/client/renderer/state/level/CameraRenderState;F)V", at = @At("TAIL"))
	private void realcamera$tile(CameraRenderState state, float partialTick, CallbackInfo ci) {
	//?}
		if (state.projectionMatrix != null) {
			com.itsthejimjam.realcamera.client.Lens.shift(state.projectionMatrix);
		}
		Matrix4f t = PhotoCapture.tileMatrix();
		if (t != null && state.projectionMatrix != null) {
			state.projectionMatrix.mulLocal(t);
		}
	}

	//? if >=26.4 {
	/*@org.spongepowered.asm.mixin.injection.ModifyArg(method = "createCullFrustum", index = 1, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/culling/Frustum;<init>(Lorg/joml/Matrix4fc;Lorg/joml/Matrix4f;)V"))
	private Matrix4f realcamera$shiftCulling(Matrix4f projection) {
		return com.itsthejimjam.realcamera.client.Lens.shiftCulling(projection);
	}
	*///?} else {
	@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "createProjectionMatrixForCulling", at = @At("RETURN"))
	private Matrix4f realcamera$shiftCulling(Matrix4f projection) {
		return com.itsthejimjam.realcamera.client.Lens.shiftCulling(projection);
	}
	//?}
	//?} else if >=1.21.2 {
	/*@com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", ordinal = 0,
			target = "Lnet/minecraft/client/renderer/GameRenderer;getProjectionMatrix(F)Lorg/joml/Matrix4f;"))
	private Matrix4f realcamera$tile(Matrix4f projection) {
		com.itsthejimjam.realcamera.client.Lens.shift(projection);
		Matrix4f t = PhotoCapture.tileMatrix();
		if (t != null) {
			projection.mulLocal(t);
		}
		com.itsthejimjam.realcamera.client.Mc.PROJECTION.set(projection);
		return projection;
	}

	/^ the culling projection: its own method from 1.21.10, before that the second getProjectionMatrix in renderLevel
	   (handed to LevelRenderer.prepareCullFrustum; read in 1.21.4 and 1.21.8) ^/
	//? if >=1.21.10 {
	/^@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "getProjectionMatrixForCulling", at = @At("RETURN"))
	private Matrix4f realcamera$shiftCulling(Matrix4f projection) {
		return com.itsthejimjam.realcamera.client.Lens.shiftCulling(projection);
	}
	^///?} else {
	/^@com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", ordinal = 1,
			target = "Lnet/minecraft/client/renderer/GameRenderer;getProjectionMatrix(F)Lorg/joml/Matrix4f;"))
	private Matrix4f realcamera$shiftCulling(Matrix4f projection) {
		return com.itsthejimjam.realcamera.client.Lens.shiftCulling(projection);
	}
	^///?}
	*///?} else {
	/*/^ before 1.21.2 renderLevel asks for the projection twice: first the one drawn with, then (wider) the one culled with ^/
	//? if >=1.19.3 {
	@com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", ordinal = 0,
			target = "Lnet/minecraft/client/renderer/GameRenderer;getProjectionMatrix(D)Lorg/joml/Matrix4f;"))
	private Matrix4f realcamera$tile(Matrix4f projection) {
		com.itsthejimjam.realcamera.client.Lens.shift(projection);
		Matrix4f t = PhotoCapture.tileMatrix();
		if (t != null) {
			projection.mulLocal(t);
		}
		com.itsthejimjam.realcamera.client.Mc.PROJECTION.set(projection);
		return projection;
	}

	@com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", ordinal = 1,
			target = "Lnet/minecraft/client/renderer/GameRenderer;getProjectionMatrix(D)Lorg/joml/Matrix4f;"))
	private Matrix4f realcamera$shiftCulling(Matrix4f projection) {
		return com.itsthejimjam.realcamera.client.Lens.shiftCulling(projection);
	}
	//?} else {
	/^// before 1.19.3 the game's matrices are its own (com.mojang.math): worked on as JOML and put back
	@com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", ordinal = 0,
			target = "Lnet/minecraft/client/renderer/GameRenderer;getProjectionMatrix(D)Lcom/mojang/math/Matrix4f;"))
	private com.mojang.math.Matrix4f realcamera$tile(com.mojang.math.Matrix4f game) {
		Matrix4f projection = PmJoml.of(game);
		com.itsthejimjam.realcamera.client.Lens.shift(projection);
		Matrix4f t = PhotoCapture.tileMatrix();
		if (t != null) {
			projection.mulLocal(t);
		}
		com.itsthejimjam.realcamera.client.Mc.PROJECTION.set(projection);
		return PmJoml.mc(projection);
	}

	@com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", ordinal = 1,
			target = "Lnet/minecraft/client/renderer/GameRenderer;getProjectionMatrix(D)Lcom/mojang/math/Matrix4f;"))
	private com.mojang.math.Matrix4f realcamera$shiftCulling(com.mojang.math.Matrix4f game) {
		return PmJoml.mc(com.itsthejimjam.realcamera.client.Lens.shiftCulling(PmJoml.of(game)));
	}
	^///?}

	*///?}
}
