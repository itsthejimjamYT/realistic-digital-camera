package com.itsthejimjam.realcamera.legacy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.pipeline.RenderTarget;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/**
 * Minecraft before 1.21.2: one pass of a {@link PostChain}: a fragment shader drawn over a whole picture, its inputs and
 * its uniform blocks (the same names as the game's PostPass, so the mod's accessor and input mixins apply to it too).
 */
public class PostPass implements PostPassAccessor {
	final String name;
	final ResourceLocation fragment;
	final List<Input> inputs;
	final ResourceLocation outputTarget;
	/** Uniform block name -> its buffer (filled from the json's values; the mod puts its own buffers in). */
	private final Map<String, GpuBuffer> customUniforms = new HashMap<>();
	int program;

	PostPass(String name, ResourceLocation fragment, List<Input> inputs, ResourceLocation outputTarget) {
		this.name = name;
		this.fragment = fragment;
		this.inputs = inputs;
		this.outputTarget = outputTarget;
	}

	@Override
	public Map<String, GpuBuffer> realcamera$customUniforms() {
		return customUniforms;
	}

	/** An input: a picture (or its depth) of the chain, or a texture file. */
	public interface Input {
		String samplerName();

		boolean bilinear();

		GpuTextureView texture(Map<ResourceLocation, ResourceHandle<RenderTarget>> targets);
	}

	public static final class TargetInput implements Input {
		private final String samplerName;
		private final ResourceLocation targetId;
		private final boolean depthBuffer;
		private final boolean bilinear;

		TargetInput(String samplerName, ResourceLocation targetId, boolean depthBuffer, boolean bilinear) {
			this.samplerName = samplerName;
			this.targetId = targetId;
			this.depthBuffer = depthBuffer;
			this.bilinear = bilinear;
		}

		public ResourceLocation targetId() {
			return targetId;
		}

		@Override
		public String samplerName() {
			return samplerName;
		}

		@Override
		public boolean bilinear() {
			return bilinear;
		}

		@Override
		public GpuTextureView texture(Map<ResourceLocation, ResourceHandle<RenderTarget>> targets) {
			ResourceHandle<RenderTarget> h = targets.get(targetId);
			if (h == null) {
				throw new IllegalStateException("post pass input " + targetId + " is not there");
			}
			GpuTextureView over = com.itsthejimjam.realcamera.client.FilterSession.inputOverride(samplerName, depthBuffer, targetId);
			if (over != null) {
				return over;
			}
			RenderTarget t = h.get();
			int id = depthBuffer ? t.getDepthTextureId() : t.getColorTextureId();
			return new GpuTextureView(GlTexture.of(id, targetId + (depthBuffer ? " depth" : "")));
		}
	}

	public static final class TextureInput implements Input {
		private final String samplerName;
		private final ResourceLocation location;
		private final boolean bilinear;

		TextureInput(String samplerName, ResourceLocation location, boolean bilinear) {
			this.samplerName = samplerName;
			this.location = location;
			this.bilinear = bilinear;
		}

		@Override
		public String samplerName() {
			return samplerName;
		}

		@Override
		public boolean bilinear() {
			return bilinear;
		}

		@Override
		public GpuTextureView texture(Map<ResourceLocation, ResourceHandle<RenderTarget>> targets) {
			ResourceLocation file = ResourceLocation.fromNamespaceAndPath(location.getNamespace(),
					"textures/effect/" + location.getPath() + ".png");
			var t = Minecraft.getInstance().getTextureManager().getTexture(file);
			return new GpuTextureView(GlTexture.of(t.getId(), file.toString()));
		}
	}
}
