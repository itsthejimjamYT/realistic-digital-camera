package com.itsthejimjam.realcamera.client.print;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;

import com.itsthejimjam.realcamera.client.Editor;
import com.itsthejimjam.realcamera.client.Mc;
import com.itsthejimjam.realcamera.client.PhotoControls;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;

import net.minecraft.client.renderer.PostChain;
//? if <26.4
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

/**
 * A saved photo with the Editor's changes. The photo itself is never written to: the edited picture is kept beside it as
 * {@code <name>_edit.png} with its settings in {@code <name>_edit.ini}, and editing again starts from the photo and those
 * settings. The changes are drawn by the camera's own last pass (post_effect/photo_edit.json).
 */
public final class PhotoEdit {

	/** Long edge of an edited picture at most; a larger photo is brought down to it. The camera makes none larger (PhotoCapture.MAX_EDGE). */
	public static final int MAX_EDGE = 8192;

	private static final Identifier CHAIN = PhotoControls.id("photo_edit");
	private static final Identifier PHOTO = PhotoControls.id("edit_photo");
	private static final Set<Identifier> TARGETS = Set.of(PostChain.MAIN_TARGET_ID, PHOTO);

	private final RenderTarget photo;
	private final RenderTarget edited;

	/** Takes a picture that is upside down (see {@link PhotoImages#pixels}) and closes it. Render thread. */
	public PhotoEdit(NativeImage upsideDown) {
		try (upsideDown) {
			int w = upsideDown.getWidth();
			int h = upsideDown.getHeight();
			photo = Mc.target("realcamera photo to edit", w, h, false);
			edited = Mc.target("realcamera edited photo", w, h, false);
			Mc.upload(Mc.colorTexture(photo), upsideDown);
		}
	}

	public int width() {
		return edited.width;
	}

	public int height() {
		return edited.height;
	}

	/** Draw the photo with the Editor's settings of this moment. */
	public boolean draw() {
		PostChain chain;
		try {
			chain = Mc.postChain(CHAIN, TARGETS);
		} catch (Exception e) {
			PhotoControls.LOGGER.error("[Photo Mode] the photo edit effect failed to load", e);
			return false;
		}
		if (chain == null) {
			return false;
		}
		Editor.applyToPhoto(chain);
		FrameGraphBuilder frame = new FrameGraphBuilder();
		ResourceHandle<RenderTarget> in = frame.importExternal("realcamera_edit_photo", photo);
		ResourceHandle<RenderTarget> out = frame.importExternal("realcamera_edited_photo", edited);
		chain.addToFrame(frame, edited.width, edited.height, new PostChain.TargetBundle() {
			private ResourceHandle<RenderTarget> from = in, to = out;

			@Override
			public void replace(Identifier id, ResourceHandle<RenderTarget> handle) {
				if (PHOTO.equals(id)) {
					from = handle;
				} else {
					to = handle;
				}
			}

			@Override
			public ResourceHandle<RenderTarget> get(Identifier id) {
				return PHOTO.equals(id) ? from : PostChain.MAIN_TARGET_ID.equals(id) ? to : null;
			}
		});
		frame.execute(GraphicsResourceAllocator.UNPOOLED);
		return true;
	}

	/** The edited picture, upright; handed over on the render thread. */
	public void read(java.util.function.Consumer<NativeImage> done) {
		Mc.screenshot(edited, 1, done);
	}

	public void close() {
		photo.destroyBuffers();
		edited.destroyBuffers();
	}

	/** The edited picture as something the interface can draw (upside down). Closing it does not close the picture. */
	//? if >=26.4 {
	/*public net.minecraft.client.renderer.texture.TextureHandle texture() {
		var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		return new net.minecraft.client.renderer.texture.TextureHandle() {   // not AutoCloseable: the picture stays open
			@Override
			public com.mojang.blaze3d.textures.GpuTextureView textureView() {
				return edited.getColorTextureView();
			}

			@Override
			public com.mojang.blaze3d.textures.GpuSampler sampler() {
				return sampler;
			}
		};
	}
	*///?} else {
	public AbstractTexture texture() {
		return new AbstractTexture() {
			{
				//? if >=1.21.5 {
				this.texture = edited.getColorTexture();
				this.textureView = edited.getColorTextureView();
				//?} else {
				/*this.id = edited.getColorTextureId();   // the picture's own OpenGL texture
				*///?}
				//? if >=1.21.11 {
				this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
				//?} else if >=1.21.2 {
				/*setClamp(true);
				setFilter(true, false);
				*///?} else {
				/*setFilter(true, false);
				com.mojang.blaze3d.platform.GlStateManager._texParameter(3553, 10242, 33071);   // GL_TEXTURE_WRAP_S: clamp to edge
				com.mojang.blaze3d.platform.GlStateManager._texParameter(3553, 10243, 33071);   // GL_TEXTURE_WRAP_T
				*///?}
			}

			@Override
			public void close() {
				//? if >=1.21.5 {
				this.texture = null;
				this.textureView = null;
				//?} else
				/*this.id = -1;   // the picture keeps its texture*/
			}

			//? if <1.21.2 {
			/*@Override
			public void load(net.minecraft.server.packs.resources.ResourceManager resources) {
			}
			*///?}
		};
	}
	//?}

	// ------------------------------------------------------------------ files

	private static File beside(File photo, String ending) {
		String name = photo.getName();
		int dot = name.lastIndexOf('.');
		return new File(photo.getParentFile(), (dot < 0 ? name : name.substring(0, dot)) + "_edit" + ending);
	}

	public static File picture(File photo) {
		return beside(photo, ".png");
	}

	/** Is this an edited copy (not a photo of its own)? */
	public static boolean isEdit(String name) {
		return name.toLowerCase(Locale.ROOT).endsWith("_edit.png");
	}

	/** What to show and print of a photo: the edited picture when there is one. */
	public static File shown(File photo) {
		File edit = picture(photo);
		return edit.isFile() ? edit : photo;
	}

	/** The settings of an earlier edit, or null. */
	public static String settings(File photo) {
		File f = beside(photo, ".ini");
		try {
			return f.isFile() && picture(photo).isFile() ? com.itsthejimjam.realcamera.client.SafeFiles.read(f.toPath()) : null;
		} catch (IOException e) {
			PhotoControls.LOGGER.warn("[Photo Mode] could not read {}", f.getName(), e);
			return null;
		}
	}

	/** Write the edited picture and its settings; the old one stays until the new one is whole. */
	public static void save(File photo, NativeImage picture, String settings) throws IOException {
		Path part = beside(photo, ".part").toPath();
		try {
			picture.writeToFile(part);
			Files.move(part, picture(photo).toPath(), StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(part);
		}
		com.itsthejimjam.realcamera.client.SafeFiles.write(beside(photo, ".ini").toPath(), settings);
	}

	/** Back to the photo as it was taken. */
	public static void forget(File photo) throws IOException {
		Files.deleteIfExists(picture(photo).toPath());
		Files.deleteIfExists(beside(photo, ".ini").toPath());
	}
}
