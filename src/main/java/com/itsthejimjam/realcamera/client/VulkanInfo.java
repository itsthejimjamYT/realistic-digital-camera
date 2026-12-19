package com.itsthejimjam.realcamera.client;

//? if >=26.2 {
import com.mojang.blaze3d.systems.RenderSystem;

import java.lang.reflect.Field;

import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VK11;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryBudgetPropertiesEXT;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties2;
//?}

/** The game can draw with Vulkan instead of OpenGL since 26.2 (26.4 does so by itself). */
public final class VulkanInfo {
	private VulkanInfo() {
	}

	private static Boolean vulkan;

	/** Render thread only. */
	public static boolean active() {
		//? if >=26.2 {
		if (vulkan == null) {
			if (RenderSystem.tryGetDevice() == null) {
				return false;
			}
			vulkan = "Vulkan".equalsIgnoreCase(RenderSystem.getDevice().getDeviceInfo().backendName());
		}
		return vulkan;
		//?} else
		/*return false;*/
	}

	public static int maxTextureSize() {
		//? if >=26.2 {
		return RenderSystem.getDevice().getDeviceInfo().limits().maxTextureSize();
		//?} else
		/*return 16384;*/
	}

	/** Free memory on the card in MB (VK_EXT_memory_budget), or -1 when the driver can't say. */
	public static int freeMb() {
		//? if >=26.2 {
		VkPhysicalDevice card = card();
		if (card == null) {
			return -1;
		}
		try (MemoryStack stack = MemoryStack.stackPush()) {
			var budget = VkPhysicalDeviceMemoryBudgetPropertiesEXT.calloc(stack).sType$Default();
			var props = VkPhysicalDeviceMemoryProperties2.calloc(stack).sType$Default().pNext(budget.address());
			VK11.vkGetPhysicalDeviceMemoryProperties2(card, props);
			var memory = props.memoryProperties();
			long most = -1, size = 0;
			for (int i = 0; i < memory.memoryHeapCount(); i++) {
				var heap = memory.memoryHeaps(i);
				if ((heap.flags() & VK10.VK_MEMORY_HEAP_DEVICE_LOCAL_BIT) != 0 && heap.size() > size && budget.heapBudget(i) > 0) {
					size = heap.size();   // the card's main heap
					most = Math.max(0, budget.heapBudget(i) - budget.heapUsage(i));
				}
			}
			return most < 0 ? -1 : (int) (most >> 20);
		} catch (Throwable t) {
			return -1;
		}
		//?} else
		/*return -1;*/
	}

	//? if >=26.2 {
	private static VkPhysicalDevice card;
	private static boolean looked;

	private static VkPhysicalDevice card() {
		if (!looked) {
			looked = true;
			try {
				VkDevice d = device(RenderSystem.getDevice(), 0);
				card = d == null ? null : d.getPhysicalDevice();
			} catch (Throwable t) {
				PhotoControls.LOGGER.warn("[Photo Mode] no Vulkan memory figures: {}", t.toString());
			}
		}
		return card;
	}

	/** The game's device, or the one inside it (the game wraps it, differently in each version). */
	private static VkDevice device(Object o, int deep) throws IllegalAccessException {
		if (o == null || deep > 3) {
			return null;
		}
		for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
			for (Field f : c.getDeclaredFields()) {
				boolean wanted = f.getType() == VkDevice.class, inner = f.getType().getSimpleName().startsWith("GpuDevice");
				if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !wanted && !inner) {
					continue;
				}
				f.setAccessible(true);
				VkDevice d = wanted ? (VkDevice) f.get(o) : device(f.get(o), deep + 1);
				if (d != null) {
					return d;
				}
			}
		}
		return null;
	}
	//?}
}
