package com.itsthejimjam.realcamera.client.print;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** One vertex of the prints' geometry, in each version's way of writing it (addVertex... from 1.21, vertex... endVertex before). */
final class Vtx {

	private Vtx() {
	}

	static void put(VertexConsumer b, PoseStack.Pose p, float x, float y, float z, int argb, float u, float v, int overlay,
			int light, float nx, float ny, float nz) {
		//? if >=1.21 {
		b.addVertex(p, x, y, z).setColor(argb).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
		//?} else if >=1.20.5 {
		/*b.vertex(p, x, y, z).color(argb).uv(u, v).overlayCoords(overlay).uv2(light).normal(p, nx, ny, nz).endVertex();
		*///?} else
		/*b.vertex(p.pose(), x, y, z).color(argb).uv(u, v).overlayCoords(overlay).uv2(light).normal(p.normal(), nx, ny, nz).endVertex();*/
	}
}
