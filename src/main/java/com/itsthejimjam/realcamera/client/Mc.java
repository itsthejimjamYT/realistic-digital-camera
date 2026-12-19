package com.itsthejimjam.realcamera.client;

import java.nio.ByteBuffer;
import java.util.function.Consumer;

//? if >=26.2 {
import com.mojang.blaze3d.GpuFormat;
//?} else
/*import com.mojang.blaze3d.textures.TextureFormat;*/
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

/** The game's own things whose place differs between Minecraft versions. */
public final class Mc {
	private Mc() {
	}

	public static Screen screen() {
		//? if >=26.2 {
		return Minecraft.getInstance().gui.screen();
		//?} else
		/*return Minecraft.getInstance().screen;*/
	}

	public static Camera camera() {
		//? if >=26.2 {
		return Minecraft.getInstance().gameRenderer.mainCamera();
		//?} else
		/*return Minecraft.getInstance().gameRenderer.getMainCamera();*/
	}

	public static RenderTarget main() {
		//? if >=26.2 {
		return Minecraft.getInstance().gameRenderer.mainRenderTarget();
		//?} else
		/*return Minecraft.getInstance().getMainRenderTarget();*/
	}

	/** Reads a buffer the GPU has written (USAGE_MAP_READ). */
	public static void read(GpuBuffer buffer, Consumer<ByteBuffer> reader) {
		//? if >=26.2 {
		try (var view = buffer.map(true, false)) {
			reader.accept(view.data());
		}
		//?} else {
		/*try (var view = RenderSystem.getDevice().createCommandEncoder().mapBuffer(buffer, true, false)) {
			reader.accept(view.data());
		}
		*///?}
	}

	/** An 8-bit picture to draw into. */
	public static TextureTarget target(String name, int w, int h, boolean depth) {
		//? if >=26.3 {
		/*return new TextureTarget(name, w, h, GpuFormat.RGBA8_UNORM, depth ? GpuFormat.D32_FLOAT : null);
		*///?} else if >=26.2 {
		return new TextureTarget(name, w, h, depth, GpuFormat.RGBA8_UNORM);
		//?} else if >=1.21.5 {
		/*return new TextureTarget(name, w, h, depth);
		*///?} else if >=1.21.2 {
		/*return new TextureTarget(w, h, depth);
		*///?} else
		/*return new TextureTarget(w, h, depth, Minecraft.ON_OSX);*/
	}

	/**
	 * A picture's edges hold their last pixel. 1.21.5 .. 1.21.10 keep that in the texture itself and start every new
	 * one as REPEAT (a point on the right edge then read the left edge's depth); later games have it in the sampler.
	 */
	public static GpuTexture edges(GpuTexture t) {
		//? if >=1.21.5 && <1.21.11
		/*t.setAddressMode(com.mojang.blaze3d.textures.AddressMode.CLAMP_TO_EDGE);*/
		return t;
	}

	/** An 8-bit texture. */
	public static GpuTexture texture(String name, int usage, int w, int h) {
		return edges(RenderSystem.getDevice().createTexture(name, usage,
				//? if >=26.2 {
				GpuFormat.RGBA8_UNORM,
				//?} else
				/*TextureFormat.RGBA8,*/
				w, h, 1, 1));
	}

	/** The game can draw into 16-bit pictures (before 26.2 its renderer only knows 8 bits a channel). */
	public static boolean has16Bit() {
		//? if >=26.2 {
		return true;
		//?} else
		/*return false;*/
	}

	/** The game's depth is 1 at the camera and 0 far away (before 26.2: 0 and 1, as shader packs keep it). */
	public static boolean reversedDepth() {
		//? if >=26.2 {
		return true;
		//?} else
		/*return false;*/
	}

	/** Before 26.1: the projection the world is drawn with this frame (CameraTileMixin). */
	public static final Matrix4f PROJECTION = new Matrix4f();

	/** The projection the world is drawn with. */
	public static Matrix4f projection() {
		//? if >=26.2 {
		return Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState.projectionMatrix;
		//?} else if >=26.1 {
		/*return Minecraft.getInstance().gameRenderer.getGameRenderState().levelRenderState.cameraRenderState.projectionMatrix;
		*///?} else
		/*return PROJECTION;*/
	}

	/** The time of day the level shows, in ticks since its first day. */
	public static long dayTime(ClientLevel level) {
		//? if >=26.1 {
		return level.getDefaultClockTime();
		//?} else
		/*return level.getDayTime();*/
	}

	/** Before 26.1 the game resizes its picture only from the window's own event: this does it when a photo wants a size. */
	public static void matchSize() {
		//? if <26.1 {
		/*Minecraft mc = Minecraft.getInstance();
		var w = mc.getWindow();
		if (w.getWidth() > 0 && w.getHeight() > 0 && (main().width != w.getWidth() || main().height != w.getHeight())) {
			mc.resizeDisplay();
		}
		*///?}
	}

	/** Frames shown in the last second, as the game counts them. */
	public static int fps() {
		//? if >=1.20 {
		return Minecraft.getInstance().getFps();
		//?} else {
		/*/^ before 1.20 the count is private; its debug text starts with it ("60 fps T: ...") ^/
		String s = Minecraft.getInstance().fpsString;
		int i = s.indexOf(' ');
		try {
			return Integer.parseInt(i < 0 ? s : s.substring(0, i));
		} catch (NumberFormatException ex) {
			return 0;
		}
		*///?}
	}

	/** The game's field of view setting, degrees. */
	public static double fov() {
		//? if >=1.19 {
		return Minecraft.getInstance().options.fov().get();
		//?} else
		/*return Minecraft.getInstance().options.fov;*/
	}

	/** The game's mouse sensitivity setting, 0 .. 1. */
	public static double sensitivity() {
		//? if >=1.19 {
		return Minecraft.getInstance().options.sensitivity().get();
		//?} else
		/*return Minecraft.getInstance().options.sensitivity;*/
	}

	/** A text file of the game's resources. */
	public static java.io.BufferedReader reader(Identifier file) throws java.io.IOException {
		//? if >=1.19 {
		return Minecraft.getInstance().getResourceManager().openAsReader(file);
		//?} else {
		/*return new java.io.BufferedReader(new java.io.InputStreamReader(
				Minecraft.getInstance().getResourceManager().getResource(file).getInputStream(), java.nio.charset.StandardCharsets.UTF_8));
		*///?}
	}

	//? if <1.21 {
	/*/^* Draws the quads begun in bb with the shader set. ^/
	public static void drawQuads(com.mojang.blaze3d.vertex.BufferBuilder bb) {
		//? if >=1.19 {
		com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(bb.end());
		//?} else {
		/^bb.end();
		com.mojang.blaze3d.vertex.BufferUploader.end(bb);
		^///?}
	}
	*///?}

	public static void verticalLine(GuiGraphicsExtractor g, int x, int y0, int y1, int color) {
		//? if >=26.1 {
		g.verticalLine(x, y0, y1, color);
		//?} else
		/*g.vLine(x, y0, y1, color);*/
	}

	/** The picture the Glowing outlines are drawn into. */
	public static RenderTarget outlineTarget() {
		//? if >=26.3 {
		/*return ((com.itsthejimjam.realcamera.client.mixin.LevelRendererAccessor) Minecraft.getInstance().levelRenderer).realcamera$outlineTarget();
		*///?} else if >=1.21.2 {
		return Minecraft.getInstance().levelRenderer.entityOutlineTarget();
		//?} else
		/*return Minecraft.getInstance().levelRenderer.entityTarget();*/
	}

	public static boolean fullscreen(com.mojang.blaze3d.platform.Window w) {
		//? if >=26.3 {
		/*return Minecraft.getInstance().options.fullscreen().get();
		*///?} else
		return w.isFullscreen();
	}

	public static void openFolder(java.io.File dir) {
		//? if >=26.3 {
		/*com.mojang.blaze3d.Blaze3D.openPath(dir.toPath());
		*///?} else
		net.minecraft.util.Util.getPlatform().openFile(dir);
	}

	/** A pixel of a picture as ARGB. */
	public static int pixel(NativeImage img, int x, int y) {
		//? if >=1.21.2 {
		return img.getPixel(x, y);
		//?} else
		/*return abgr(img.getPixelRGBA(x, y));*/
	}

	/** Sets a pixel of a picture from ARGB. */
	public static void setPixel(NativeImage img, int x, int y, int argb) {
		//? if >=1.21.2 {
		img.setPixel(x, y, argb);
		//?} else
		/*img.setPixelRGBA(x, y, abgr(argb));*/
	}

	/** ARGB <-> ABGR (red and blue swapped). */
	static int abgr(int c) {
		return c & 0xFF00FF00 | (c >> 16) & 0xFF | (c & 0xFF) << 16;
	}

	/** The colour texture of one of the game's pictures. */
	public static GpuTexture colorTexture(RenderTarget t) {
		//? if >=1.21.5 {
		return t.getColorTexture();
		//?} else
		/*return com.mojang.blaze3d.opengl.GlTexture.of(t.getColorTextureId(), "color");*/
	}

	/** The depth texture of one of the game's pictures (null if it has none). */
	public static GpuTexture depthTexture(RenderTarget t) {
		//? if >=1.21.5 {
		return t.getDepthTexture();
		//?} else
		/*return t.useDepth ? com.mojang.blaze3d.opengl.GlTexture.of(t.getDepthTextureId(), "depth") : null;*/
	}

	public static com.mojang.blaze3d.textures.GpuTextureView depthView(RenderTarget t) {
		//? if >=1.21.5 {
		return t.getDepthTextureView();
		//?} else
		/*return t.useDepth ? RenderSystem.getDevice().createTextureView(depthTexture(t)) : null;*/
	}

	/** One of the mod's effect chains (assets/realcamera/post_effect). */
	public static PostChain postChain(Identifier id, java.util.Set<Identifier> targets) throws Exception {
		//? if >=1.21.5 {
		return Minecraft.getInstance().getShaderManager().getPostChain(id, targets);
		//?} else
		/*return PostChain.get(id);*/
	}

	/** A picture of a target, made smaller by a whole factor (the mean of each block of pixels), handed over on the render thread. */
	public static void screenshot(RenderTarget target, int downscale, Consumer<NativeImage> done) {
		//? if >=1.21.5 {
		net.minecraft.client.Screenshot.takeScreenshot(target, downscale, done);
		//?} else {
		/*// as the newer game's Screenshot.takeScreenshot(target, factor, consumer) does it
		int w = target.width, h = target.height;
		if (w % downscale != 0 || h % downscale != 0) {
			throw new IllegalArgumentException("Image size is not divisible by downscale factor");
		}
		GpuTexture tex = colorTexture(target);
		var buffer = RenderSystem.getDevice().createBuffer(() -> "screenshot",
				com.mojang.blaze3d.buffers.GpuBuffer.USAGE_MAP_READ | com.mojang.blaze3d.buffers.GpuBuffer.USAGE_COPY_DST,
				(long) w * h * tex.getFormat().blockSize());
		copyToBuffer(tex, buffer, () -> {
			try {
				read(buffer, data -> {
					int ow = w / downscale, oh = h / downscale;
					NativeImage img = new NativeImage(ow, oh, false);
					int bs = tex.getFormat().blockSize();
					for (int y = 0; y < oh; y++) {
						for (int x = 0; x < ow; x++) {
							if (downscale == 1) {
								setPixel(img, x, oh - y - 1, abgr(data.getInt((x + y * w) * bs) | 0xFF000000));   // (the bytes as read are ABGR)
								continue;
							}
							int r = 0, g = 0, b = 0;
							for (int dy = 0; dy < downscale; dy++) {
								for (int dx = 0; dx < downscale; dx++) {
									int v = data.getInt(((x * downscale + dx) + (y * downscale + dy) * w) * bs);
									r += (v >> 16) & 0xFF;
									g += (v >> 8) & 0xFF;
									b += v & 0xFF;
								}
							}
							int n = downscale * downscale;
							setPixel(img, x, oh - y - 1, abgr(0xFF000000 | (r / n) << 16 | (g / n) << 8 | b / n));
						}
					}
					done.accept(img);
				});
			} finally {
				buffer.close();
			}
		});
		*///?}
	}

	// 26.4 has no Mth.clamp any more
	public static int clamp(int v, int min, int max) {
		return Math.min(Math.max(v, min), max);
	}

	public static float clamp(float v, float min, float max) {
		return v < min ? min : Math.min(v, max);
	}

	public static double clamp(double v, double min, double max) {
		return v < min ? min : Math.min(v, max);
	}

	/** The pointer in the window, in the window's own units. */
	public static double mouseX() {
		return ((com.itsthejimjam.realcamera.client.mixin.MouseHandlerAccessor) Minecraft.getInstance().mouseHandler).realcamera$xpos();
	}

	public static double mouseY() {
		return ((com.itsthejimjam.realcamera.client.mixin.MouseHandlerAccessor) Minecraft.getInstance().mouseHandler).realcamera$ypos();
	}

	//? if >=26.4 {
	/*/^* The pointer in interface units (screens are no longer told where it is). ^/
	public static int guiMouseX() {
		Minecraft mc = Minecraft.getInstance();
		return (int) mc.mouseHandler.getScaledXPos(mc.getWindow());
	}

	public static int guiMouseY() {
		Minecraft mc = Minecraft.getInstance();
		return (int) mc.mouseHandler.getScaledYPos(mc.getWindow());
	}
	*///?}

	/** A GPU buffer (its size is an int before 1.21.11). */
	public static com.mojang.blaze3d.buffers.GpuBuffer buffer(java.util.function.Supplier<String> name, int usage, long size) {
		//? if >=1.21.11 || <1.21.5 {
		return RenderSystem.getDevice().createBuffer(name, usage, size);
		//?} else
		/*return RenderSystem.getDevice().createBuffer(name, usage, Math.toIntExact(size));*/
	}

	/** Copies a texture into a buffer; done runs on the render thread once the GPU is through with it. */
	public static void copyToBuffer(GpuTexture t, GpuBuffer buffer, Runnable done) {
		//? if >=26.4 {
		/*RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(t, buffer, 0L, 0);
		RenderSystem.queueFencedTask(done);
		*///?} else if >=1.21.11 || <1.21.5 {
		RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(t, buffer, 0L, done, 0);
		//?} else
		/*RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(t, buffer, 0, done, 0);*/
	}

	public static void upload(GpuTexture t, NativeImage img) {
		//? if >=26.4 {
		/*img.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), t);
		*///?} else
		RenderSystem.getDevice().createCommandEncoder().writeToTexture(t, img);
	}

	/** The GPU's copy of one of the game's (or a mod's) texture files. */
	public static GpuTexture fileTexture(Identifier id) {
		//? if >=26.4 {
		/*var t = Minecraft.getInstance().getTextureManager().getTexture(id);
		return t == null || t.textureView() == null ? null : t.textureView().texture();
		*///?} else if >=1.21.5 {
		var t = Minecraft.getInstance().getTextureManager().getTexture(id);
		return t == null ? null : t.getTexture();
		//?} else {
		/*var t = Minecraft.getInstance().getTextureManager().getTexture(id);
		return t == null ? null : com.mojang.blaze3d.opengl.GlTexture.of(t.getId(), id.toString());
		*///?}
	}

	/** Makes a texture of a picture, to be drawn under that name; the picture is closed with it (or right away). */
	public static void addTexture(Identifier id, String name, NativeImage img, boolean smooth) {
		//? if >=26.4 {
		/*var old = OWN.remove(id);
		try (img) {
			var t = net.minecraft.client.renderer.texture.TextureResources.from2dImage(() -> name, img, smooth
					? RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR) : RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST));
			Minecraft.getInstance().getTextureManager().registerProvider(id, new net.minecraft.client.renderer.texture.ExternalTextureProvider(t));
			OWN.put(id, t);
		}
		if (old != null) {
			old.close();
		}
		*///?} else
		Minecraft.getInstance().getTextureManager().register(id, new OwnTexture(name, img, smooth));
	}

	public static void dropTexture(Identifier id) {
		Minecraft.getInstance().getTextureManager().release(id);
		//? if >=26.4 {
		/*var t = OWN.remove(id);   // the game does not close a texture it did not make
		if (t != null) {
			t.close();
		}
		*///?}
	}

	//? if >=26.4 {
	/*private static final java.util.Map<Identifier, net.minecraft.client.renderer.texture.TextureResources> OWN = new java.util.HashMap<>();
	*///?} else {
	private static final class OwnTexture extends net.minecraft.client.renderer.texture.DynamicTexture {
		OwnTexture(String name, NativeImage img, boolean smooth) {
			//? if >=1.21.5 {
			super(() -> name, img);
			if (smooth) {
				//? if >=1.21.11 {
				this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
				//?} else {
				/*setClamp(true);
				setFilter(true, false);
				*///?}
			}
			//?} else {
			/*super(img);
			if (smooth) {
				setFilter(true, false);
				bind();
				org.lwjgl.opengl.GL11.glTexParameteri(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_S, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
				org.lwjgl.opengl.GL11.glTexParameteri(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_T, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
			}
			*///?}
		}
	}
	//?}
}
