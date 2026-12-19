package com.itsthejimjam.realcamera.test.harness.mixin;

import java.util.Deque;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.multiplayer.ClientLevel;

@Mixin(ClientLevel.class)
public interface ClientLevelAccess {
	@Accessor("lightUpdateQueue")
	Deque<Runnable> pm$lightUpdateQueue();
}
