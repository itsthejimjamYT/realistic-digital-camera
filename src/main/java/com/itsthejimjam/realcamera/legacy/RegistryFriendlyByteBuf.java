//? if <1.20.5 {
/*package com.itsthejimjam.realcamera.legacy;

import io.netty.buffer.ByteBuf;

import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;

/^* Minecraft before 1.20.5: a plain packet buffer (items and particles were written without the registries). ^/
public class RegistryFriendlyByteBuf extends FriendlyByteBuf {
	public RegistryFriendlyByteBuf(ByteBuf buf, RegistryAccess registries) {
		super(buf);
	}
}
*///?}
