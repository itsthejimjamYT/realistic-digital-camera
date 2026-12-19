package com.itsthejimjam.realcamera.client;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GLCapabilities;

/**
 * Free graphics memory, asked from the driver (render thread only). NVIDIA: GL_NVX_gpu_memory_info, AMD:
 * GL_ATI_meminfo; other drivers have no such query and give -1.
 */
public final class GpuMemory {
	private static final int NVX_CURRENT_AVAILABLE_KB = 0x9049;   // GPU_MEMORY_INFO_CURRENT_AVAILABLE_VIDMEM_NVX
	private static final int ATI_TEXTURE_FREE_KB = 0x87FC;        // TEXTURE_FREE_MEMORY_ATI (4 values, the first = free)

	private GpuMemory() {
	}

	/** The longest side a texture can have on this card (16384 where the driver can't be asked). */
	public static int maxTextureSize() {
		if (VulkanInfo.active()) {
			return VulkanInfo.maxTextureSize();   // an OpenGL call would end the game here
		}
		try {
			int v = GL11.glGetInteger(GL11.GL_MAX_TEXTURE_SIZE);
			return v > 0 ? v : 16384;
		} catch (Throwable t) {
			return 16384;
		}
	}

	/** Every figure the driver gives, for the log. */
	public static String describe() {
		if (VulkanInfo.active()) {
			return "Vulkan, free " + freeMb() + " MB";
		}
		try {
			GLCapabilities caps = GL.getCapabilities();
			if (caps.GL_NVX_gpu_memory_info) {
				return "NVX dedicated " + GL11.glGetInteger(0x9047) / 1024 + " MB, total available "
						+ GL11.glGetInteger(0x9048) / 1024 + " MB, current available " + GL11.glGetInteger(0x9049) / 1024
						+ " MB, evictions " + GL11.glGetInteger(0x904A) + ", evicted " + GL11.glGetInteger(0x904B) / 1024 + " MB";
			}
			return caps.GL_ATI_meminfo ? "ATI free " + freeMb() + " MB" : "no memory query on this driver";
		} catch (Throwable t) {
			return "no OpenGL context here";
		}
	}

	/** Free graphics memory in MB, or -1 when the driver can't say. */
	public static int freeMb() {
		if (VulkanInfo.active()) {
			return VulkanInfo.freeMb();
		}
		try {
			GLCapabilities caps = GL.getCapabilities();
			if (caps.GL_NVX_gpu_memory_info) {
				int kb = GL11.glGetInteger(NVX_CURRENT_AVAILABLE_KB);
				return kb > 0 ? kb / 1024 : -1;
			}
			if (caps.GL_ATI_meminfo) {
				int[] v = new int[4];
				GL11.glGetIntegerv(ATI_TEXTURE_FREE_KB, v);
				return v[0] > 0 ? v[0] / 1024 : -1;
			}
		} catch (Throwable t) {
			// no OpenGL context on this thread (or another renderer): unknown
		}
		return -1;
	}
}
