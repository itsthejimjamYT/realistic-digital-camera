package com.itsthejimjam.realcamera;

import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/**
 * Puts the mod's items, blocks and so on in the game's registries. Fabric takes them at once. NeoForge and Forge open their
 * registries only during their register events (Forge one registry at a time), so there they wait here until their event.
 */
public final class Reg {

	private Reg() {
	}

	//? if fabric {
	public static <V, T extends V> T add(Registry<V> registry, Identifier id, T value) {
		return Registry.register(registry, id, value);
	}

	public static <V, T extends V> T add(Registry<V> registry, ResourceKey<V> key, T value) {
		return Registry.register(registry, key, value);
	}
	//?} else {
	/*private record Waiting(ResourceKey<?> registry, Identifier id, Object value) {
	}

	private static final java.util.List<Waiting> WAITING = new java.util.ArrayList<>();

	public static <V, T extends V> T add(Registry<V> registry, Identifier id, T value) {
		WAITING.add(new Waiting(registry.key(), id, value));
		return value;
	}

	public static <V, T extends V> T add(Registry<V> registry, ResourceKey<V> key, T value) {
		//? if >=1.21.11 {
		return add(registry, key.identifier(), value);
		//?} else
		/^return add(registry, key.location(), value);^/
	}

	/^* Everything waiting for this registry, in the order it was made. ^/
	public static void flush(ResourceKey<?> registry, java.util.function.BiConsumer<Identifier, Object> to) {
		for (java.util.Iterator<Waiting> it = WAITING.iterator(); it.hasNext();) {
			Waiting w = it.next();
			if (w.registry().equals(registry)) {
				it.remove();
				to.accept(w.id(), w.value());
			}
		}
	}
	*///?}
}
