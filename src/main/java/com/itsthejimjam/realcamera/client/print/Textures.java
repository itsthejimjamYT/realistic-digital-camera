package com.itsthejimjam.realcamera.client.print;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * The mod's own pictures under a texture name. Since 26.4 the game keeps outside textures as "providers" and no longer
 * closes them on release, so the mod closes its own here.
 */
public final class Textures {
	private Textures() {
	}

	//? if >=26.4 {
	/*private static final java.util.Map<Identifier, net.minecraft.client.renderer.texture.TextureHandle> OWN = new java.util.HashMap<>();

	public static void register(Identifier id, net.minecraft.client.renderer.texture.TextureHandle t) {
		release(id);
		Minecraft.getInstance().getTextureManager().registerProvider(id,
				new net.minecraft.client.renderer.texture.ExternalTextureProvider(t, (name, path) -> { }));
		OWN.put(id, t);
	}

	public static void release(Identifier id) {
		Minecraft.getInstance().getTextureManager().release(id);
		var t = OWN.remove(id);
		if (t instanceof AutoCloseable c) {
			try {
				c.close();
			} catch (Exception ignored) {
			}
		}
	}
	*///?} else {
	public static void register(Identifier id, net.minecraft.client.renderer.texture.AbstractTexture t) {
		Minecraft.getInstance().getTextureManager().register(id, t);
	}

	public static void release(Identifier id) {
		Minecraft.getInstance().getTextureManager().release(id);
	}
	//?}
}
