//? if !fabric {
/*package com.itsthejimjam.realcamera.net;

import java.util.function.BiConsumer;

import com.itsthejimjam.realcamera.PhotoMode;

import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
//? if neoforge && <1.20.5 {
/^import net.minecraft.network.protocol.common.custom.*;   // the game's own CustomPacketPayload (the full name is swapped for our stand-in)
^///?}
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/^*
 * NeoForge and Forge: the one message each way that carries all of realcamera's messages (its name and its bytes), so each
 * loader's own message API is used in this place only. Big photos come in parts ({@code print/Chunks}).
 ^/
public final class Wire {

	private static final int MAX = 65536;

	/^* What the player's side does with a message (set by {@link ClientPlayNetworking}: this class is also there on a server without a client). ^/
	static BiConsumer<Identifier, byte[]> atPlayer = (id, data) -> { };

	private Wire() {
	}

	//? if neoforge && >=1.20.5 {
	public record Up(Identifier id, byte[] data) implements net.minecraft.network.protocol.common.custom.CustomPacketPayload {
		static final Type<Up> TYPE = new Type<>(channel("up"));
		static final net.minecraft.network.codec.StreamCodec<FriendlyByteBuf, Up> CODEC = net.minecraft.network.codec.StreamCodec.of(
				(buf, m) -> write(buf, m.id, m.data), buf -> new Up(readId(buf), buf.readByteArray(MAX)));

		@Override
		public Type<Up> type() {
			return TYPE;
		}
	}

	public record Down(Identifier id, byte[] data) implements net.minecraft.network.protocol.common.custom.CustomPacketPayload {
		static final Type<Down> TYPE = new Type<>(channel("down"));
		static final net.minecraft.network.codec.StreamCodec<FriendlyByteBuf, Down> CODEC = net.minecraft.network.codec.StreamCodec.of(
				(buf, m) -> write(buf, m.id, m.data), buf -> new Down(readId(buf), buf.readByteArray(MAX)));

		@Override
		public Type<Down> type() {
			return TYPE;
		}
	}

	public static void register(net.neoforged.bus.api.IEventBus modBus) {
		modBus.addListener(net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent.class, e -> e.registrar("1")
				.playToServer(Up.TYPE, Up.CODEC, (m, context) -> ServerPlayNetworking.arrived(m.id, m.data, (ServerPlayer) context.player()))
				.playToClient(Down.TYPE, Down.CODEC, (m, context) -> atPlayer.accept(m.id, m.data)));
	}

	static void toWorld(Connection to, Identifier id, byte[] data) {
		to.send(new net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket(new Up(id, data)));
	}

	static void toPlayer(ServerPlayer player, Identifier id, byte[] data) {
		player.connection.send(new net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket(new Down(id, data)));
	}
	//?} else if neoforge {
	/^// NeoForge 20.4: messages with an id and a write method; their handlers come on the network's thread
	public record Up(Identifier name, byte[] data) implements CustomPacketPayload {
		static final Identifier ID = channel("up");

		@Override
		public void write(FriendlyByteBuf buf) {
			Wire.write(buf, name, data);
		}

		@Override
		public Identifier id() {
			return ID;
		}
	}

	public record Down(Identifier name, byte[] data) implements CustomPacketPayload {
		static final Identifier ID = channel("down");

		@Override
		public void write(FriendlyByteBuf buf) {
			Wire.write(buf, name, data);
		}

		@Override
		public Identifier id() {
			return ID;
		}
	}

	public static void register(net.neoforged.bus.api.IEventBus modBus) {
		modBus.addListener(net.neoforged.neoforge.network.event.RegisterPayloadHandlerEvent.class, e -> e.registrar(PhotoMode.MOD_ID).versioned("1")
				.play(Up.ID, buf -> new Up(readId(buf), buf.readByteArray(MAX)), on -> on.server((m, context) -> context.workHandler().execute(
						() -> context.player().ifPresent(p -> ServerPlayNetworking.arrived(m.name, m.data, (ServerPlayer) p)))))
				.play(Down.ID, buf -> new Down(readId(buf), buf.readByteArray(MAX)), on -> on.client((m, context) -> context.workHandler().execute(
						() -> atPlayer.accept(m.name, m.data)))));
	}

	static void toWorld(Connection to, Identifier id, byte[] data) {
		to.send(new net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket(new Up(id, data)));
	}

	static void toPlayer(ServerPlayer player, Identifier id, byte[] data) {
		player.connection.send(new net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket(new Down(id, data)));
	}
	^///?} else if >=1.20.2 {
	/^public record Up(Identifier id, byte[] data) {
	}

	public record Down(Identifier id, byte[] data) {
	}

	private static final net.minecraftforge.network.SimpleChannel CHANNEL =
			net.minecraftforge.network.ChannelBuilder.named(channel("main")).networkProtocolVersion(1).simpleChannel();

	public static void register() {
		CHANNEL.messageBuilder(Up.class, net.minecraftforge.network.NetworkDirection.PLAY_TO_SERVER)
				.encoder((m, buf) -> write(buf, m.id, m.data)).decoder(buf -> new Up(readId(buf), buf.readByteArray(MAX)))
				.consumerMainThread((m, context) -> ServerPlayNetworking.arrived(m.id, m.data, context.getSender())).add();
		CHANNEL.messageBuilder(Down.class, net.minecraftforge.network.NetworkDirection.PLAY_TO_CLIENT)
				.encoder((m, buf) -> write(buf, m.id, m.data)).decoder(buf -> new Down(readId(buf), buf.readByteArray(MAX)))
				.consumerMainThread((m, context) -> atPlayer.accept(m.id, m.data)).add();
	}

	static void toWorld(Connection to, Identifier id, byte[] data) {
		CHANNEL.send(new Up(id, data), to);
	}

	static void toPlayer(ServerPlayer player, Identifier id, byte[] data) {
		CHANNEL.send(new Down(id, data), net.minecraftforge.network.PacketDistributor.PLAYER.with(player));
	}
	^///?} else {
	/^public record Up(Identifier id, byte[] data) {
	}

	public record Down(Identifier id, byte[] data) {
	}

	private static final net.minecraftforge.network.simple.SimpleChannel CHANNEL =
			net.minecraftforge.network.NetworkRegistry.newSimpleChannel(channel("main"), () -> "1", "1"::equals, "1"::equals);

	public static void register() {
		CHANNEL.registerMessage(0, Up.class, (m, buf) -> write(buf, m.id, m.data), buf -> new Up(readId(buf), buf.readByteArray(MAX)),
				(m, context) -> {
					ServerPlayer from = context.get().getSender();
					context.get().enqueueWork(() -> ServerPlayNetworking.arrived(m.id, m.data, from));
					context.get().setPacketHandled(true);
				}, java.util.Optional.of(net.minecraftforge.network.NetworkDirection.PLAY_TO_SERVER));
		CHANNEL.registerMessage(1, Down.class, (m, buf) -> write(buf, m.id, m.data), buf -> new Down(readId(buf), buf.readByteArray(MAX)),
				(m, context) -> {
					context.get().enqueueWork(() -> atPlayer.accept(m.id, m.data));
					context.get().setPacketHandled(true);
				}, java.util.Optional.of(net.minecraftforge.network.NetworkDirection.PLAY_TO_CLIENT));
	}

	static void toWorld(Connection to, Identifier id, byte[] data) {
		CHANNEL.sendTo(new Up(id, data), to, net.minecraftforge.network.NetworkDirection.PLAY_TO_SERVER);
	}

	static void toPlayer(ServerPlayer player, Identifier id, byte[] data) {
		CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player), new Down(id, data));
	}
	^///?}

	/^* Not PhotoMode.id: that class makes the mod's items as it loads, and this one loads before the registries are open. ^/
	static Identifier channel(String path) {
		return Identifier.fromNamespaceAndPath(PhotoMode.MOD_ID, path);
	}

	private static void write(FriendlyByteBuf buf, Identifier id, byte[] data) {
		buf.writeUtf(id.toString());
		buf.writeByteArray(data);
	}

	private static Identifier readId(FriendlyByteBuf buf) {
		return Identifier.parse(buf.readUtf());
	}
}
*///?}
