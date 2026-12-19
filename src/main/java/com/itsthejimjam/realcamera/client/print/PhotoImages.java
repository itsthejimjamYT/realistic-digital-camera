package com.itsthejimjam.realcamera.client.print;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.Iterator;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

import com.itsthejimjam.realcamera.print.PhotoStore;
//? if >=26.2
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;

//? if <26.4
import net.minecraft.client.renderer.texture.AbstractTexture;

/** Reading saved photos at a smaller size, packing them for a print, and putting them on the graphics card. */
public final class PhotoImages {

	private PhotoImages() {
	}

	/** A photo read from disk: the picture at the asked size and the size it has in the file. */
	public record Loaded(BufferedImage image, int fullW, int fullH) {
	}

	/** {w, h} brought down so the long edge is at most {@code edge}. */
	public static int[] fit(int w, int h, int edge) {
		int full = Math.max(w, h);
		if (full <= edge) {
			return new int[] {w, h};
		}
		return new int[] {Math.max(1, Math.round((float) w * edge / full)), Math.max(1, Math.round((float) h * edge / full))};
	}

	/** Read a photo with its long edge brought down to {@code edge}. Rows are skipped while reading, so a very large
	 *  photo never sits in memory whole. */
	public static Loaded read(File file, int edge) throws IOException {
		try (ImageInputStream in = ImageIO.createImageInputStream(file)) {
			return read(in, edge);
		}
	}

	/** {width, height} of a picture file, from its header alone. */
	public static int[] size(File file) throws IOException {
		try (ImageInputStream in = ImageIO.createImageInputStream(file)) {
			Iterator<ImageReader> readers = in == null ? null : ImageIO.getImageReaders(in);
			if (readers == null || !readers.hasNext()) {
				throw new IOException("not a picture");
			}
			ImageReader reader = readers.next();
			try {
				reader.setInput(in, true, true);
				return new int[] {reader.getWidth(0), reader.getHeight(0)};
			} finally {
				reader.dispose();
			}
		}
	}

	public static BufferedImage read(byte[] jpeg) throws IOException {
		if (PhotoStore.checkedSize(jpeg) == null) {
			throw new IOException("not a stored photo");
		}
		try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(jpeg))) {
			return read(in, PhotoStore.MAX_EDGE).image();
		}
	}

	private static Loaded read(ImageInputStream in, int edge) throws IOException {
		Iterator<ImageReader> readers = in == null ? null : ImageIO.getImageReaders(in);
		if (readers == null || !readers.hasNext()) {
			throw new IOException("not a picture");
		}
		ImageReader reader = readers.next();
		try {
			reader.setInput(in, true, true);
			int w = reader.getWidth(0);
			int h = reader.getHeight(0);
			int skip = Math.max(1, Math.max(w, h) / (edge * 2));
			ImageReadParam param = reader.getDefaultReadParam();
			param.setSourceSubsampling(skip, skip, 0, 0);
			BufferedImage raw = reader.read(0, param);
			int[] to = fit(w, h, edge);
			BufferedImage out = new BufferedImage(to[0], to[1], BufferedImage.TYPE_INT_RGB);
			Graphics2D g = out.createGraphics();
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.drawImage(raw, 0, 0, to[0], to[1], null);
			g.dispose();
			return new Loaded(out, w, h);
		} finally {
			reader.dispose();
		}
	}

	/** Pack for a print; a picture too busy for the limit is packed harder. */
	public static byte[] jpeg(BufferedImage image) throws IOException {
		for (float quality = 0.92f; quality > 0.3f; quality -= 0.15f) {
			ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
			try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
				ImageWriteParam param = writer.getDefaultWriteParam();
				param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
				param.setCompressionQuality(quality);
				writer.setOutput(out);
				writer.write(null, new IIOImage(image, null, null), param);
			} finally {
				writer.dispose();
			}
			if (bytes.size() <= PhotoStore.MAX_BYTES) {
				return bytes.toByteArray();
			}
		}
		throw new IOException("photo too large to print");
	}

	/** The picture and its smaller copies (each half the one before), so a print far away does not shimmer. */
	public static NativeImage[] mips(BufferedImage image) {
		int levels = 1;
		while (Math.min(image.getWidth(), image.getHeight()) >> levels >= 4) {
			levels++;
		}
		NativeImage[] out = new NativeImage[levels];
		BufferedImage now = image;
		for (int i = 0; i < levels; i++) {
			int w = Math.max(1, image.getWidth() >> i);
			int h = Math.max(1, image.getHeight() >> i);
			if (i > 0) {
				BufferedImage half = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
				Graphics2D g = half.createGraphics();
				g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
				g.drawImage(now, 0, 0, w, h, null);
				g.dispose();
				now = half;
			}
			out[i] = pixels(now, false);
		}
		return out;
	}

	/** The picture for the graphics card; upside down when it is to be worked on there (its pictures start at the bottom). */
	public static NativeImage pixels(BufferedImage image, boolean upsideDown) {
		int w = image.getWidth();
		int h = image.getHeight();
		NativeImage out = new NativeImage(w, h, false);
		int[] row = new int[w];
		for (int y = 0; y < h; y++) {
			image.getRGB(0, y, w, 1, row, 0, w);
			int to = upsideDown ? h - 1 - y : y;
			for (int x = 0; x < w; x++) {
				com.itsthejimjam.realcamera.client.Mc.setPixel(out, x, to, 0xFF000000 | row[x]);
			}
		}
		return out;
	}

	/** A photo on the graphics card, smooth and with its smaller copies. Made on the render thread; closes the images. */
	public static final class PhotoTexture
			//? if >=26.4 {
			/*implements net.minecraft.client.renderer.texture.TextureHandle, AutoCloseable {
		private com.mojang.blaze3d.textures.GpuTexture texture;
		private com.mojang.blaze3d.textures.GpuTextureView textureView;
		private com.mojang.blaze3d.textures.GpuSampler sampler;

		@Override
		public com.mojang.blaze3d.textures.GpuTextureView textureView() {
			return textureView;
		}

		@Override
		public com.mojang.blaze3d.textures.GpuSampler sampler() {
			return sampler;
		}

		@Override
		public void close() {
			textureView.close();
			texture.close();
		}
		*///?} else {
			extends AbstractTexture {
		//?}
		public final int width;
		public final int height;

		public PhotoTexture(String label, NativeImage[] mips) {
			this.width = mips[0].getWidth();
			this.height = mips[0].getHeight();
			//? if >=1.21.5 {
			var device = RenderSystem.getDevice();
			//?}
			//? if >=26.2 {
			this.texture = device.createTexture(label, 5, GpuFormat.RGBA8_UNORM, width, height, 1, mips.length);
			//?} else if >=1.21.5 {
			/*this.texture = device.createTexture(label, 5, com.mojang.blaze3d.textures.TextureFormat.RGBA8, width, height, 1, mips.length);
			*///?}
			//? if >=1.21.5 {
			this.textureView = device.createTextureView(this.texture);
			//?} else {
			/*// before 1.21.5: a plain OpenGL texture with its mip levels (prepareImage binds it)
			com.mojang.blaze3d.platform.TextureUtil.prepareImage(getId(), mips.length - 1, width, height);
			for (int i = 0; i < mips.length; i++) {
				mips[i].upload(i, 0, 0, true);   // closes the image
			}
			setFilter(true, true);
			//? if >=1.21.2 {
			setClamp(true);
			//?} else {
			/^bind();
			com.mojang.blaze3d.platform.GlStateManager._texParameter(3553, 10242, 33071);   // GL_TEXTURE_WRAP_S: clamp to edge
			com.mojang.blaze3d.platform.GlStateManager._texParameter(3553, 10243, 33071);   // GL_TEXTURE_WRAP_T
			^///?}
			*///?}
			//? if >=1.21.11 {
			this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR, true);
			//?} else if >=1.21.5 {
			/*setClamp(true);
			setFilter(true, true);
			*///?}
			//? if >=1.21.5 {
			for (int i = 0; i < mips.length; i++) {
				try (NativeImage level = mips[i]) {
					//? if >=26.4 {
					/*level.writeToGpuTexture(device.createCommandEncoder(), this.texture, i, 0, 0, 0);
					*///?} else if >=26.2 {
					device.createCommandEncoder().writeToTexture(this.texture, level, i, 0, 0, 0);
					//?} else
					/*device.createCommandEncoder().writeToTexture(this.texture, level, i, 0, 0, 0, level.getWidth(), level.getHeight(), 0, 0);*/
				}
			}
			//?}
		}

		//? if <1.21.2 {
		/*@Override
		public void load(net.minecraft.server.packs.resources.ResourceManager resources) {
		}
		*///?}
	}
}
