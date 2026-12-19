package com.itsthejimjam.realcamera.legacy;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/** Minecraft before 1.19.3: the registry keys photo mode uses, under 1.19.3's names (Registry.X_REGISTRY). */
public final class Registries {
	public static final ResourceKey<Registry<Item>> ITEM = Registry.ITEM_REGISTRY;
	public static final ResourceKey<Registry<Block>> BLOCK = Registry.BLOCK_REGISTRY;
	public static final ResourceKey<Registry<EntityType<?>>> ENTITY_TYPE = Registry.ENTITY_TYPE_REGISTRY;   // realcamera's

	private Registries() {
	}
}
