package com.itsthejimjam.realcamera.client;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Set;
import java.util.function.Consumer;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

//? if >=26.2
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;

/**
 * Shot > File Type: PNG 16-bit (spec 3.5 / 7b.3: 16 bits per channel RGB, no alpha; the default). While a photo is
 * being taken, the effect chain runs as its "16" copy: every work target of it is 16 bits a channel (see
 * PostChainFormatMixin) and its last pass (the look) writes into a 16-bit picture of ours, which is then copied back
 * to the game's picture for the screen. The photo is read from the 16-bit picture. The game's own picture going in
 * is 8 bits; blur, lights and the look add the in-between steps that 16 bits keep.
 */
public final class Photo16 {
	private Photo16() {
	}

	public static final Identifier ID = PhotoControls.id("photo16");
	public static final Set<Identifier> TARGETS = Set.of(PostChain.MAIN_TARGET_ID, ID);
	public static final String[] OPTIONS = {"PNG 8-bit", "PNG 16-bit"};

	private static RenderTarget target;
	private static PostChain chainA, chainB;
	/** Size of the 16-bit picture drawn in the last frame (0 = none). */
	private static int drawnW, drawnH;

	public static boolean on() {
		return Mc.has16Bit() && JbsConfig.png16();
	}

	public static int index() {
		return on() ? 1 : 0;
	}

	public static void set(int i) {
		JbsConfig.setPng16(i == 1);
	}

	/** Whether this frame's chain should be the 16-bit one. */
	public static boolean wantedNow() {
		return on() && PhotoCapture.wants16();
	}

	/** The 16-bit copy of chain {@code base} ("dof" or "dof_shaderpack"), or null. */
	public static PostChain chain(String base) {
		try {
			PostChain c = Mc.postChain(PhotoControls.id(base + "16"), TARGETS);
			if (base.equals("dof")) {
				chainA = c;
			} else {
				chainB = c;
			}
			return c;
		} catch (Throwable t) {
			PhotoControls.LOGGER.error("[Photo Mode] 16-bit effect chain failed to load", t);
			return null;
		}
	}

	/** For PostChainFormatMixin: a pass of a 16-bit chain ("realcamera:dof16/2" ...)? */
	public static boolean isChainId(Identifier passId) {
		String p = passId.getPath();
		return PhotoControls.MOD_ID.equals(passId.getNamespace()) && (p.startsWith("dof16/") || p.startsWith("dof_shaderpack16/"));
	}

	/** For PostChainFormatMixin: is this one of the 16-bit chains? */
	public static boolean isOurs(Object chain) {
		return chain != null && (chain == chainA || chain == chainB);
	}

	private static RenderTarget ensure(int w, int h) {
		if (target == null || target.width != w || target.height != h) {
			if (target != null) {
				target.destroyBuffers();
			}
			//? if >=26.3 {
			/*target = new TextureTarget("realcamera 16-bit photo", w, h, GpuFormat.RGBA16_UNORM, null);
			*///?} else if >=26.2 {
			target = new TextureTarget("realcamera 16-bit photo", w, h, false, GpuFormat.RGBA16_UNORM);
			//?} else
			/*throw new IllegalStateException("no 16-bit pictures in this version");*/
		}
		return target;
	}

	private static PostChain.TargetBundle bundle(FrameGraphBuilder frame, PostChain.TargetBundle main, int w, int h) {
		RenderTarget t = ensure(w, h);
		ResourceHandle<RenderTarget> imported = frame.importExternal("realcamera_photo16", t);
		return new PostChain.TargetBundle() {
			private ResourceHandle<RenderTarget> photo = imported;

			@Override
			public void replace(Identifier id, ResourceHandle<RenderTarget> handle) {
				if (ID.equals(id)) {
					photo = handle;
				} else {
					main.replace(id, handle);
				}
			}

			@Override
			public ResourceHandle<RenderTarget> get(Identifier id) {
				return ID.equals(id) ? photo : main.get(id);
			}
		};
	}

	/** In the level's frame graph (no shader pack). */
	public static void addToFrame(PostChain chain, FrameGraphBuilder frame, int w, int h, PostChain.TargetBundle main) {
		chain.addToFrame(frame, w, h, bundle(frame, main, w, h));
		drawnW = w;
		drawnH = h;
	}

	/** On its own (shader pack, tiled photo): as PostChain.process, with the 16-bit picture as a second target. */
	public static void process(PostChain chain, RenderTarget mainTarget, GraphicsResourceAllocator alloc) {
		FrameGraphBuilder frame = new FrameGraphBuilder();
		PostChain.TargetBundle main = PostChain.TargetBundle.of(PostChain.MAIN_TARGET_ID, frame.importExternal("main", mainTarget));
		chain.addToFrame(frame, mainTarget.width, mainTarget.height, bundle(frame, main, mainTarget.width, mainTarget.height));
		frame.execute(alloc);
		drawnW = mainTarget.width;
		drawnH = mainTarget.height;
	}

	/** True when the 16-bit picture of the last frame is w x h. */
	public static boolean ready(int w, int h) {
		return target != null && drawnW == w && drawnH == h;
	}

	public static void forget() {
		drawnW = 0;
		drawnH = 0;
	}

	/** The photo is read: give its graphics memory back (8 bytes a pixel, 300 MB for the largest). */
	public static void free() {
		forget();
		if (target != null) {
			target.destroyBuffers();
			target = null;
		}
	}

	/**
	 * Read the 16-bit picture back: RGB, 16 bits each, big-endian (PNG's order), top row first. The callback runs
	 * on the render thread once the GPU copy is done.
	 */
	public static void read(Consumer<byte[]> done) {
		RenderTarget t = target;
		GpuTexture tex = Mc.colorTexture(t);
		int w = t.width, h = t.height;
		GpuBuffer buffer = Mc.buffer(() -> "realcamera 16-bit readback", GpuBuffer.USAGE_MAP_READ
				| GpuBuffer.USAGE_COPY_DST, (long) w * h * 8);
		Mc.copyToBuffer(tex, buffer, () -> {
			byte[][] out = new byte[1][];
			try {
				Mc.read(buffer, data -> {
					ByteBuffer d = data.duplicate().order(ByteOrder.LITTLE_ENDIAN);
					byte[] rgb = new byte[w * h * 6];
					int o = 0;
					for (int y = h - 1; y >= 0; y--) {   // the GPU's rows run bottom up
						int row = y * w * 8;
						for (int x = 0; x < w; x++) {
							int p = row + x * 8;
							for (int c = 0; c < 3; c++) {
								short v = d.getShort(p + c * 2);
								rgb[o++] = (byte) (v >> 8);
								rgb[o++] = (byte) v;
							}
						}
					}
					out[0] = rgb;
				});
			} catch (Throwable e) {   // also OutOfMemoryError for a very big photo
				PhotoControls.LOGGER.error("[Photo Mode] 16-bit photo read failed", e);
			} finally {
				buffer.close();
			}
			done.accept(out[0]);
		});
	}

	/** A 16-bit RGB PNG (colour type 2, bit depth 16), rows filtered with Sub. */
	public static void writePng(File file, byte[] rgb, int w, int h) throws IOException {
		try (OutputStream raw = new BufferedOutputStream(new FileOutputStream(file), 1 << 20)) {
			raw.write(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
			ByteArrayOutputStream ih = new ByteArrayOutputStream();
			DataOutputStream ihd = new DataOutputStream(ih);
			ihd.writeInt(w);
			ihd.writeInt(h);
			ihd.writeByte(16);   // bit depth
			ihd.writeByte(2);    // truecolour
			ihd.writeByte(0);
			ihd.writeByte(0);
			ihd.writeByte(0);
			chunk(raw, "IHDR", ih.toByteArray(), ih.size());
			ChunkStream idat = new ChunkStream(raw);
			Deflater def = new Deflater(4);
			try (DeflaterOutputStream z = new DeflaterOutputStream(idat, def, 1 << 16)) {
				int stride = w * 6;
				byte[] line = new byte[stride + 1];
				for (int y = 0; y < h; y++) {
					int r = y * stride;
					line[0] = 1;   // Sub: each byte minus the same byte of the pixel to its left
					for (int i = 0; i < stride; i++) {
						line[i + 1] = (byte) (rgb[r + i] - (i >= 6 ? rgb[r + i - 6] : 0));
					}
					z.write(line);
				}
			} finally {
				def.end();
			}
			idat.flushChunk();
			chunk(raw, "IEND", new byte[0], 0);
		}
	}

	private static void chunk(OutputStream out, String type, byte[] data, int len) throws IOException {
		DataOutputStream d = new DataOutputStream(out);
		d.writeInt(len);
		byte[] t = type.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
		d.write(t);
		d.write(data, 0, len);
		CRC32 crc = new CRC32();
		crc.update(t);
		crc.update(data, 0, len);
		d.writeInt((int) crc.getValue());
		d.flush();
	}

	/** Collects compressed bytes into IDAT chunks of up to 1 MB. */
	private static final class ChunkStream extends OutputStream {
		private final OutputStream out;
		private final byte[] buf = new byte[1 << 20];
		private int n;

		ChunkStream(OutputStream out) {
			this.out = out;
		}

		@Override
		public void write(int b) throws IOException {
			if (n == buf.length) {
				flushChunk();
			}
			buf[n++] = (byte) b;
		}

		@Override
		public void write(byte[] b, int off, int len) throws IOException {
			while (len > 0) {
				if (n == buf.length) {
					flushChunk();
				}
				int k = Math.min(len, buf.length - n);
				System.arraycopy(b, off, buf, n, k);
				n += k;
				off += k;
				len -= k;
			}
		}

		void flushChunk() throws IOException {
			if (n > 0) {
				chunk(out, "IDAT", buf, n);
				n = 0;
			}
		}

		@Override
		public void close() throws IOException {
			flushChunk();
		}
	}
}
