package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.PhotoModeSession;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The world moves the player while the drone flies (/tp, an ender pearl, a portal): PlayerFreezeMixin lets it. Pinned, the
 * player's game answered with the old place, and the world took that for a walk back.
 */
@Mixin(ClientPacketListener.class)
public class TeleportMixin {
	@Unique
	private static Vec3 realcamera$from;

	@Inject(method = "handleMovePlayer", at = @At("HEAD"))
	private void realcamera$letGo(CallbackInfo ci) {
		var player = Minecraft.getInstance().player;
		if (Minecraft.getInstance().isSameThread() && player != null) {   // (it comes on the network's thread first, and is handed over)
			realcamera$from = player.position();
			PhotoModeSession.worldMoves = true;
		}
	}

	@Inject(method = "handleMovePlayer", at = @At("RETURN"))
	private void realcamera$pinAgain(CallbackInfo ci) {
		var player = Minecraft.getInstance().player;
		if (Minecraft.getInstance().isSameThread() && player != null && realcamera$from != null) {
			PhotoModeSession.worldMoves = false;
			PhotoModeSession.bodyMoved(player.position().distanceTo(realcamera$from));
			realcamera$from = null;
		}
	}
}
