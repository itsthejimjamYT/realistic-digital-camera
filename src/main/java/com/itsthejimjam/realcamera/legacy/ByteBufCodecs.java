//? if <1.20.5 {
/*package com.itsthejimjam.realcamera.legacy;

import com.mojang.authlib.GameProfile;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

/^* Minecraft before 1.20.5: the few stream codecs photo mode uses, made of the buffer's own read and write calls. ^/
public final class ByteBufCodecs {
	public interface Codec<T> {
		void encode(FriendlyByteBuf b, T value);

		T decode(FriendlyByteBuf b);
	}

	public static final Codec<GameProfile> GAME_PROFILE = new Codec<>() {
		//? if >=1.19 {
		public void encode(FriendlyByteBuf b, GameProfile p) {
			b.writeGameProfile(p);
		}

		public GameProfile decode(FriendlyByteBuf b) {
			return b.readGameProfile();
		}
		//?} else {
		/^// as the game's own writeGameProfile from 1.19: id, name, properties
		public void encode(FriendlyByteBuf b, GameProfile p) {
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

		public GameProfile decode(FriendlyByteBuf b) {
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
	public static final Codec<ItemStack> ITEM = new Codec<>() {
		public void encode(FriendlyByteBuf b, ItemStack s) {
			b.writeItem(s);
		}

		public ItemStack decode(FriendlyByteBuf b) {
			return b.readItem();
		}
	};

	public static final Codec<ParticleOptions> PARTICLE = new Codec<>() {
		public void encode(FriendlyByteBuf b, ParticleOptions p) {
			b.writeVarInt(BuiltInRegistries.PARTICLE_TYPE.getId(p.getType()));   /^ (writeId: from 1.19) ^/
			p.writeToNetwork(b);
		}

		public ParticleOptions decode(FriendlyByteBuf b) {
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
