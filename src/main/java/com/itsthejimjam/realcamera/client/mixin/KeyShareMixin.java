package com.itsthejimjam.realcamera.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fabric before 1.21.10 (1.21.8 checked; 1.21.9 not read): the game keeps ONE key mapping per key (KeyMapping.MAP), so a
 * camera hotkey on a key the game also uses (Tab = player list: the settings menu never opened on 1.19.2) would never fire. Newer versions press every
 * mapping on the key;
 * this does the same for the camera mappings that share a key with the one the game picked.
 */
@Mixin(KeyMapping.class)
public abstract class KeyShareMixin {
	//? if <1.21.10 {
	/*@org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final private static java.util.Map<String, KeyMapping> ALL;
	@org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final private static java.util.Map<InputConstants.Key, KeyMapping> MAP;
	@org.spongepowered.asm.mixin.Shadow private InputConstants.Key key;
	@org.spongepowered.asm.mixin.Shadow private int clickCount;

	@Inject(method = "click", at = @At("TAIL"))
	private static void realcamera$clickShared(InputConstants.Key k, CallbackInfo ci) {
		for (KeyMapping m : shared(k)) {
			((KeyShareMixin) (Object) m).clickCount++;
		}
	}

	@Inject(method = "set", at = @At("TAIL"))
	private static void realcamera$setShared(InputConstants.Key k, boolean down, CallbackInfo ci) {
		for (KeyMapping m : shared(k)) {
			m.setDown(down);
		}
	}

	/^* The other mappings on this key, when camera's mappings are among them. ^/
	private static java.util.List<KeyMapping> shared(InputConstants.Key k) {
		KeyMapping picked = MAP.get(k);
		if (picked == null) {
			return java.util.List.of();
		}
		java.util.List<KeyMapping> out = new java.util.ArrayList<>();
		boolean ours = picked.getName().startsWith("key.realcamera.");
		for (KeyMapping m : ALL.values()) {
			if (m != picked && k.equals(((KeyShareMixin) (Object) m).key)) {
				out.add(m);
				ours |= m.getName().startsWith("key.realcamera.");
			}
		}
		return ours ? out : java.util.List.of();
	}
	*///?}
}
