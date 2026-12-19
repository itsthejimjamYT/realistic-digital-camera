package com.itsthejimjam.realcamera.client.print;

//? if <1.21.9 {
/*import java.util.function.BiConsumer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
*///?}

/**
 * Before 1.21.9 the game has no submit queue: geometry goes straight into a buffer of the frame's buffer source. Stonecutter
 * turns {@code out.submitCustomGeometry(pose, ...)} into a call of this there.
 */
public final class Geometry {

	private Geometry() {
	}

	//? if <1.21.9 {
	/*public static void custom(MultiBufferSource out, PoseStack pose, RenderType type, BiConsumer<PoseStack.Pose, VertexConsumer> draw) {
		draw.accept(pose.last(), out.getBuffer(type));
	}
	*///?}
}
