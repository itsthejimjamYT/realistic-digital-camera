package com.itsthejimjam.realcamera.legacy;

import net.minecraft.core.DefaultedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Minecraft before 1.19.3 keeps its registries as fields of Registry: the ones photo mode uses, under 1.19.3's names. */
public final class BuiltInRegistries {
	public static final DefaultedRegistry<Item> ITEM = Registry.ITEM;
	public static final DefaultedRegistry<Block> BLOCK = Registry.BLOCK;
	public static final DefaultedRegistry<EntityType<?>> ENTITY_TYPE = Registry.ENTITY_TYPE;
	public static final Registry<SoundEvent> SOUND_EVENT = Registry.SOUND_EVENT;
	public static final Registry<ParticleType<?>> PARTICLE_TYPE = Registry.PARTICLE_TYPE;
	// realcamera's
	public static final Registry<BlockEntityType<?>> BLOCK_ENTITY_TYPE = Registry.BLOCK_ENTITY_TYPE;
	public static final Registry<RecipeType<?>> RECIPE_TYPE = Registry.RECIPE_TYPE;
	public static final Registry<RecipeSerializer<?>> RECIPE_SERIALIZER = Registry.RECIPE_SERIALIZER;
	public static final Registry<MenuType<?>> MENU = Registry.MENU;
	public static final Registry<? extends Registry<?>> REGISTRY = Registry.REGISTRY;

	private BuiltInRegistries() {
	}
}
