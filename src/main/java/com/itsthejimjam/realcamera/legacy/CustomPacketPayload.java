//? if <1.20.5 {
/*package com.itsthejimjam.realcamera.legacy;

import net.minecraft.resources.ResourceLocation;

/^* Minecraft before 1.20.5: a message of realcamera's, named by its type (legacy/net sends it through Fabric's buffers). ^/
public interface CustomPacketPayload {
	Type<? extends CustomPacketPayload> type();

	record Type<T extends CustomPacketPayload>(ResourceLocation id) {
	}
}
*///?}
