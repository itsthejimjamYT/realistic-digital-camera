package com.itsthejimjam.realcamera.legacy;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.itsthejimjam.realcamera.client.PhotoControls;
import com.mojang.blaze3d.pipeline.RenderTarget;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryUtil;

/**
 * Minecraft before 1.21.5: the mod's effect chains (assets/realcamera/post_effect/*.json, in the jar pm_post_effect, written in the format of the
 * newer game) run by the mod itself with OpenGL: the same fragment shaders, inputs, uniform blocks and pictures as the
 * game's own PostChain of 26.2 runs them, so the picture is the same. Every piece of OpenGL state changed is put back.
 */
public class PostChain implements PostChainAccessor {
	public static final ResourceLocation MAIN_TARGET_ID = ResourceLocation.withDefaultNamespace("main");

	/** The pictures a chain reads and writes besides its own, by name. */
	public interface TargetBundle {
		void replace(ResourceLocation id, ResourceHandle<RenderTarget> handle);

		ResourceHandle<RenderTarget> get(ResourceLocation id);

		static TargetBundle of(ResourceLocation id, ResourceHandle<RenderTarget> handle) {
			return new TargetBundle() {
				private ResourceHandle<RenderTarget> h = handle;

				@Override
				public void replace(ResourceLocation i, ResourceHandle<RenderTarget> nh) {
					if (i.equals(id)) {
						h = nh;
					} else {
						throw new IllegalArgumentException("no target " + i);
					}
				}

				@Override
				public ResourceHandle<RenderTarget> get(ResourceLocation i) {
					return i.equals(id) ? h : null;
				}
			};
		}
	}

	private static final Map<ResourceLocation, PostChain> LOADED = new HashMap<>();

	/** The chain of realcamera:post_effect/<name>.json (loaded once). */
	public static PostChain get(ResourceLocation id) throws IOException {
		PostChain c = LOADED.get(id);
		if (c == null) {
			c = new PostChain(id);
			LOADED.put(id, c);
		}
		return c;
	}

	/** The game reloaded its resources: chains and shaders are read again when next wanted. */
	public static void forgetAll() {
		for (PostChain c : LOADED.values()) {
			c.close();
		}
		LOADED.clear();
	}

	private final ResourceLocation id;
	private final List<PostPass> passes = new ArrayList<>();
	/** The chain's own pictures (name -> size wanted, 0 = the chain's size). */
	private final Map<ResourceLocation, int[]> internalSize = new LinkedHashMap<>();
	private final Map<ResourceLocation, GlTexture> internal = new HashMap<>();
	private final Map<ResourceLocation, Integer> fbo = new HashMap<>();
	private int builtW = -1, builtH = -1;

	private PostChain(ResourceLocation id) throws IOException {
		this.id = id;
		ResourceLocation file = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "pm_post_effect/" + id.getPath() + ".json");   // the jar keeps them there (gradle/resources.gradle.kts)
		JsonObject root;
		try (BufferedReader r = com.itsthejimjam.realcamera.client.Mc.reader(file)) {
			root = JsonParser.parseReader(r).getAsJsonObject();
		}
		if (root.has("targets")) {
			for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("targets").entrySet()) {
				JsonObject t = e.getValue().getAsJsonObject();
				internalSize.put(ResourceLocation.parse(e.getKey()), new int[] {t.has("width") ? t.get("width").getAsInt() : 0,
						t.has("height") ? t.get("height").getAsInt() : 0});
			}
		}
		int n = 0;
		for (JsonElement pe : root.getAsJsonArray("passes")) {
			JsonObject p = pe.getAsJsonObject();
			List<PostPass.Input> inputs = new ArrayList<>();
			if (p.has("inputs")) {
				for (JsonElement ie : p.getAsJsonArray("inputs")) {
					JsonObject in = ie.getAsJsonObject();
					String sampler = in.get("sampler_name").getAsString();
					boolean bilinear = in.has("bilinear") && in.get("bilinear").getAsBoolean();
					if (in.has("location")) {
						inputs.add(new PostPass.TextureInput(sampler, ResourceLocation.parse(in.get("location").getAsString()), bilinear));
					} else {
						inputs.add(new PostPass.TargetInput(sampler, ResourceLocation.parse(in.get("target").getAsString()),
								in.has("use_depth_buffer") && in.get("use_depth_buffer").getAsBoolean(), bilinear));
					}
				}
			}
			PostPass pass = new PostPass(id + "/" + n++, ResourceLocation.parse(p.get("fragment_shader").getAsString()), inputs,
					ResourceLocation.parse(p.get("output").getAsString()));
			if (p.has("uniforms")) {
				for (Map.Entry<String, JsonElement> u : p.getAsJsonObject("uniforms").entrySet()) {
					pass.realcamera$customUniforms().put(u.getKey(), defaults(u.getKey(), u.getValue().getAsJsonArray()));
				}
			}
			passes.add(pass);
		}
	}

	/** A uniform block filled with the json's values (std140). */
	private static GpuBuffer defaults(String name, JsonArray fields) {
		ByteBuffer data = MemoryUtil.memCalloc(4096);
		try {
			Std140Builder b = Std140Builder.intoBuffer(data);
			for (JsonElement fe : fields) {
				JsonObject f = fe.getAsJsonObject();
				String type = f.get("type").getAsString();
				JsonElement v = f.get("value");
				float[] x = new float[4];
				if (v != null && v.isJsonArray()) {
					JsonArray a = v.getAsJsonArray();
					for (int i = 0; i < Math.min(4, a.size()); i++) {
						x[i] = a.get(i).getAsFloat();
					}
				} else if (v != null) {
					x[0] = v.getAsFloat();
				}
				switch (type) {
					case "float" -> b.putFloat(x[0]);
					case "int" -> b.putInt((int) x[0]);
					case "vec2" -> b.putVec2(x[0], x[1]);
					case "vec3" -> b.putVec3(x[0], x[1], x[2]);
					default -> b.putVec4(x[0], x[1], x[2], x[3]);
				}
			}
			int size = (data.position() + 15) & ~15;
			data.position(0).limit(size);
			GpuBuffer buf = GpuDevice.get().createBuffer(() -> name, GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, Math.max(16, size));
			GpuDevice.get().createCommandEncoder().writeToBuffer(buf.slice(), data);
			return buf;
		} finally {
			MemoryUtil.memFree(data);
		}
	}

	@Override
	public List<PostPass> realcamera$passes() {
		return passes;
	}

	public void addToFrame(FrameGraphBuilder frame, int w, int h, TargetBundle targets) {
		Map<ResourceLocation, ResourceHandle<RenderTarget>> ext = new HashMap<>();
		for (PostPass p : passes) {
			for (PostPass.Input in : p.inputs) {
				if (in instanceof PostPass.TargetInput) {
					collect(ext, targets, ((PostPass.TargetInput) in).targetId());
				}
			}
			collect(ext, targets, p.outputTarget);
		}
		frame.addPass(id.toString()).executes(() -> run(w, h, ext));
	}

	private void collect(Map<ResourceLocation, ResourceHandle<RenderTarget>> ext, TargetBundle targets, ResourceLocation t) {
		if (!internalSize.containsKey(t) && !ext.containsKey(t)) {
			ResourceHandle<RenderTarget> h = targets.get(t);
			if (h == null) {
				throw new IllegalStateException("effect chain " + id + ": no picture " + t);
			}
			ext.put(t, h);
		}
	}

	public void process(RenderTarget main, GraphicsResourceAllocator alloc) {
		FrameGraphBuilder frame = new FrameGraphBuilder();
		addToFrame(frame, main.width, main.height, TargetBundle.of(MAIN_TARGET_ID, frame.importExternal("main", main)));
		frame.execute(alloc);
	}

	// ------------------------------------------------------------------ drawing

	private static int vao, samplerLinear, samplerNearest;

	private void build(int w, int h) {
		if (w == builtW && h == builtH) {
			return;
		}
		freeTargets();
		for (Map.Entry<ResourceLocation, int[]> e : internalSize.entrySet()) {
			int tw = e.getValue()[0] > 0 ? e.getValue()[0] : w;
			int th = e.getValue()[1] > 0 ? e.getValue()[1] : h;
			internal.put(e.getKey(), GlTexture.create("realcamera " + id + " " + e.getKey(), GpuFormat.RGBA8_UNORM, tw, th));
		}
		builtW = w;
		builtH = h;
	}

	private void run(int w, int h, Map<ResourceLocation, ResourceHandle<RenderTarget>> ext) {
		build(w, h);
		int units = 0;
		for (PostPass p : passes) {
			units = Math.max(units, p.inputs.size());
		}
		GlState.Saved saved = GlState.save(Math.min(units, GlState.UNITS));
		try {
			if (vao == 0) {
				vao = GL30.glGenVertexArrays();
				if (GlState.samplers()) {
					samplerLinear = sampler(GL11.GL_LINEAR);
					samplerNearest = sampler(GL11.GL_NEAREST);
				}
			}
			GL11.glDisable(GL11.GL_BLEND);
			GL11.glDisable(GL11.GL_DEPTH_TEST);
			GL11.glDisable(GL11.GL_CULL_FACE);
			GL11.glDisable(GL11.GL_SCISSOR_TEST);
			GL11.glDisable(GL11.GL_STENCIL_TEST);
			GL11.glDepthMask(false);
			GL11.glColorMask(true, true, true, true);
			GL30.glBindVertexArray(vao);
			for (PostPass p : passes) {
				draw(p, ext);
			}
		} finally {
			GlState.restore(saved);
		}
	}

	private static int sampler(int filter) {
		int s = GL33.glGenSamplers();
		GL33.glSamplerParameteri(s, GL11.GL_TEXTURE_MIN_FILTER, filter);
		GL33.glSamplerParameteri(s, GL11.GL_TEXTURE_MAG_FILTER, filter);
		GL33.glSamplerParameteri(s, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
		GL33.glSamplerParameteri(s, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
		return s;
	}

	private void draw(PostPass p, Map<ResourceLocation, ResourceHandle<RenderTarget>> ext) {
		if (p.program == 0) {
			p.program = Shaders.program(p.fragment);
		}
		GL20.glUseProgram(p.program);
		// where it draws
		int ow, oh;
		GlTexture own = internal.get(p.outputTarget);
		if (own != null) {
			Integer f = fbo.get(p.outputTarget);
			if (f == null) {
				f = GL30.glGenFramebuffers();
				fbo.put(p.outputTarget, f);
			}
			GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, f);
			GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, own.glId(), 0);
			ow = own.getWidth(0);
			oh = own.getHeight(0);
		} else {
			RenderTarget t = ext.get(p.outputTarget).get();
			GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, t.frameBufferId);
			ow = t.width;
			oh = t.height;
		}
		GL11.glViewport(0, 0, ow, oh);
		// what it reads
		Map<ResourceLocation, ResourceHandle<RenderTarget>> all = new HashMap<>(ext);
		for (Map.Entry<ResourceLocation, GlTexture> e : internal.entrySet()) {
			all.put(e.getKey(), new ResourceHandle<>(new InternalTarget(e.getValue())));
		}
		List<int[]> oldFilter = new ArrayList<>();
		for (int i = 0; i < p.inputs.size() && i < GlState.UNITS; i++) {
			PostPass.Input in = p.inputs.get(i);
			GpuTextureView view = in.texture(all);
			int tex = view.texture().glId();
			GL13.glActiveTexture(GL13.GL_TEXTURE0 + i);
			GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex);
			int filter = in.bilinear() ? GL11.GL_LINEAR : GL11.GL_NEAREST;
			if (GlState.samplers()) {
				GL33.glBindSampler(i, in.bilinear() ? samplerLinear : samplerNearest);
			} else {
				oldFilter.add(new int[] {i, tex, GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER),
						GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER)});
				GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
				GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
			}
			int loc = GL20.glGetUniformLocation(p.program, in.samplerName() + "Sampler");
			if (loc >= 0) {
				GL20.glUniform1i(loc, i);
			}
		}
		int k = 0;
		for (Map.Entry<String, GpuBuffer> u : p.realcamera$customUniforms().entrySet()) {
			int idx = GL31.glGetUniformBlockIndex(p.program, u.getKey());
			if (idx != GL31.GL_INVALID_INDEX && k < GlState.UBOS && u.getValue().glId != 0) {
				GL31.glUniformBlockBinding(p.program, idx, k);
				GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, k, u.getValue().glId);
				k++;
			}
		}
		GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
		for (int[] o : oldFilter) {
			GL13.glActiveTexture(GL13.GL_TEXTURE0 + o[0]);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, o[2]);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, o[3]);
		}
		if (own != null) {
			GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, 0, 0);
		}
	}

	/** One of the chain's own pictures, handed to an input as a picture of the game's kind. */
	private static final class InternalTarget extends RenderTarget {
		InternalTarget(GlTexture t) {
			super(false);
			this.width = t.getWidth(0);
			this.height = t.getHeight(0);
			this.colorTextureId = t.glId();
		}
	}

	private void freeTargets() {
		for (GlTexture t : internal.values()) {
			t.close();
		}
		internal.clear();
		for (int f : fbo.values()) {
			GL30.glDeleteFramebuffers(f);
		}
		fbo.clear();
		builtW = builtH = -1;
	}

	public void close() {
		freeTargets();
		for (PostPass p : passes) {
			for (GpuBuffer b : p.realcamera$customUniforms().values()) {
				b.close();
			}
			if (p.program != 0) {
				GL20.glDeleteProgram(p.program);
				p.program = 0;
			}
		}
	}
}
