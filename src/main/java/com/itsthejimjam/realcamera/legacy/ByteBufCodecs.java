//? if <1.20.5 {
/*package com.itsthejimjam.realcamera.legacy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.IntFunction;

import com.mojang.authlib.GameProfile;

import io.netty.buffer.ByteBuf;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/^*
 * Minecraft before 1.20.5: the stream codecs photo mode and realcamera's messages use, made of the packet buffer's own read
 * and write calls, written the way the game's own codecs write them from 1.20.5.
 ^/
public final class ByteBufCodecs {

	static FriendlyByteBuf fb(ByteBuf buf) {
		return buf instanceof FriendlyByteBuf f ? f : new FriendlyByteBuf(buf);
	}

	public static final StreamCodec<ByteBuf, Boolean> BOOL = StreamCodec.of((b, v) -> b.writeBoolean(v), ByteBuf::readBoolean);
	public static final StreamCodec<ByteBuf, Integer> VAR_INT = StreamCodec.of((b, v) -> fb(b).writeVarInt(v), b -> fb(b).readVarInt());
	public static final StreamCodec<ByteBuf, Long> VAR_LONG = StreamCodec.of((b, v) -> fb(b).writeVarLong(v), b -> fb(b).readVarLong());
	public static final StreamCodec<ByteBuf, String> STRING_UTF8 = stringUtf8(32767);
	public static final StreamCodec<ByteBuf, UUID> UUID = StreamCodec.of((b, v) -> fb(b).writeUUID(v), b -> fb(b).readUUID());
	public static final StreamCodec<ByteBuf, BlockPos> BLOCK_POS = StreamCodec.of((b, v) -> fb(b).writeBlockPos(v), b -> fb(b).readBlockPos());
	public static final StreamCodec<ByteBuf, Ingredient> INGREDIENT = StreamCodec.of((b, v) -> v.toNetwork(fb(b)), b -> Ingredient.fromNetwork(fb(b)));

	public static StreamCodec<ByteBuf, String> stringUtf8(int max) {
		return StreamCodec.of((b, v) -> fb(b).writeUtf(v, max), b -> fb(b).readUtf(max));
	}

	public static StreamCodec<ByteBuf, byte[]> byteArray(int max) {
		return StreamCodec.of((b, v) -> fb(b).writeByteArray(v), b -> fb(b).readByteArray(max));
	}

	public static <B extends ByteBuf, V> StreamCodec<B, Optional<V>> optional(StreamCodec<? super B, V> codec) {
		return StreamCodec.of((b, v) -> {
			b.writeBoolean(v.isPresent());
			v.ifPresent(x -> codec.encode(b, x));
		}, b -> b.readBoolean() ? Optional.of(codec.decode(b)) : Optional.empty());
	}

	public static <B extends ByteBuf, V> StreamCodec.Operation<B, V, List<V>> list() {
		return codec -> StreamCodec.of((b, v) -> {
			fb(b).writeVarInt(v.size());
			for (V x : v) {
				codec.encode(b, x);
			}
		}, b -> {
			int n = fb(b).readVarInt();
			List<V> out = new ArrayList<>(Math.min(n, 65536));
			for (int i = 0; i < n; i++) {
				out.add(codec.decode(b));
			}
			return out;
		});
	}

	public static <B extends ByteBuf, K, V, M extends Map<K, V>> StreamCodec<B, M> map(IntFunction<? extends M> make,
			StreamCodec<? super B, K> keys, StreamCodec<? super B, V> values) {
		return StreamCodec.of((b, m) -> {
			fb(b).writeVarInt(m.size());
			m.forEach((k, v) -> {
				keys.encode(b, k);
				values.encode(b, v);
			});
		}, b -> {
			int n = fb(b).readVarInt();
			M m = make.apply(Math.min(n, 65536));
			for (int i = 0; i < n; i++) {
				K k = keys.decode(b);
				m.put(k, values.decode(b));
			}
			return m;
		});
	}

	/^* An entry of one of the game's built-in registries, by its number there. ^/
	@SuppressWarnings("unchecked")
	public static <T> StreamCodec<ByteBuf, T> registry(ResourceKey<? extends Registry<T>> key) {
		return StreamCodec.of((b, v) -> fb(b).writeVarInt(((Registry<T>) BuiltInRegistries.REGISTRY.get(key.location())).getId(v)),
				b -> ((Registry<T>) BuiltInRegistries.REGISTRY.get(key.location())).byId(fb(b).readVarInt()));
	}

	public static final StreamCodec<ByteBuf, GameProfile> GAME_PROFILE = new StreamCodec<>() {
		//? if >=1.19 {
		public void encode(ByteBuf b, GameProfile p) {
			fb(b).writeGameProfile(p);
		}

		public GameProfile decode(ByteBuf b) {
			return fb(b).readGameProfile();
		}
		//?} else {
		/^// as the game's own writeGameProfile from 1.19: id, name, properties
		public void encode(ByteBuf buf, GameProfile p) {
			FriendlyByteBuf b = fb(buf);
			b.writeUUID(p.getId());
			b.writeUtf(p.getName());
			b.writeVarInt(p.getProperties().size());
			for (com.mojang.authlib.properties.Property q : p.getProperties().values()) {
				b.writeUtf(q.getName());
				b.writeUtf(q.getValue());
				b.writeBoolean(q.hasSignature());
				if (q.hasSignature()) {
					b.writeUtf(q.getSignature());
				}
			}
		}

		public GameProfile decode(ByteBuf buf) {
			FriendlyByteBuf b = fb(buf);
			GameProfile p = new GameProfile(b.readUUID(), b.readUtf(16));
			for (int i = b.readVarInt(); i > 0; i--) {
				String name = b.readUtf(), value = b.readUtf();
				com.mojang.authlib.properties.Property q = b.readBoolean() ? new com.mojang.authlib.properties.Property(name, value, b.readUtf())
						: new com.mojang.authlib.properties.Property(name, value);
				p.getProperties().put(name, q);
			}
			return p;
		}
		^///?}
	};

	/^* An item stack, empty ones too. ^/
	public static final StreamCodec<ByteBuf, ItemStack> ITEM = StreamCodec.of((b, s) -> fb(b).writeItem(s), b -> fb(b).readItem());

	public static final StreamCodec<ByteBuf, ParticleOptions> PARTICLE = new StreamCodec<>() {
		public void encode(ByteBuf buf, ParticleOptions p) {
			FriendlyByteBuf b = fb(buf);
			b.writeVarInt(BuiltInRegistries.PARTICLE_TYPE.getId(p.getType()));   /^ (writeId: from 1.19) ^/
			p.writeToNetwork(b);
		}

		public ParticleOptions decode(ByteBuf buf) {
			FriendlyByteBuf b = fb(buf);
			return read(b, BuiltInRegistries.PARTICLE_TYPE.byId(b.readVarInt()));
		}

		private <T extends ParticleOptions> T read(FriendlyByteBuf b, ParticleType<T> type) {
			return type.getDeserializer().fromNetwork(type, b);
		}
	};

	private ByteBufCodecs() {
	}
}
*///?}
