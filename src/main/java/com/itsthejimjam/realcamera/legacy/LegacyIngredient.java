//? if <1.20.2 {
/*package com.itsthejimjam.realcamera.legacy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;

import net.minecraft.world.item.crafting.Ingredient;

/^* Minecraft before 1.20.2: an ingredient codec made of the game's own JSON reading and writing ({"item"} / {"tag"} / a list). ^/
public final class LegacyIngredient {
	public static final Codec<Ingredient> CODEC = Codec.PASSTHROUGH.xmap(
			d -> Ingredient.fromJson(d.convert(JsonOps.INSTANCE).getValue()),
			i -> new Dynamic<>(JsonOps.INSTANCE, i.toJson()));

	private LegacyIngredient() {
	}
}
*///?}
