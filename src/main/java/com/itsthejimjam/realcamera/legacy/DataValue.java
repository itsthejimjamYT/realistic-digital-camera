package com.itsthejimjam.realcamera.legacy;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;

/**
 * Minecraft before 1.19.3 has no SynchedEntityData.DataValue (one synced value with its id, as packets carry it):
 * this is 1.19.3's record, written and read the same way (id byte, serializer number, value).
 */
public record DataValue<T>(int id, EntityDataSerializer<T> serializer, T value) {
	public static <T> DataValue<T> create(EntityDataAccessor<T> a, T value) {
		EntityDataSerializer<T> s = a.getSerializer();
		return new DataValue<>(a.getId(), s, s.copy(value));
	}

	/** A copy of the game's synced value (as 1.19.3's DataItem.value()). */
	public static <T> DataValue<T> of(SynchedEntityData.DataItem<T> item) {
		return create(item.getAccessor(), item.getValue());
	}

	public void write(FriendlyByteBuf b) {
		int s = EntityDataSerializers.getSerializedId(serializer);
		if (s < 0) {
			throw new IllegalStateException("Unknown serializer type " + serializer);
		}
		b.writeByte(id);
		b.writeVarInt(s);
		serializer.write(b, value);
	}

	public static DataValue<?> read(FriendlyByteBuf b, int id) {
		int s = b.readVarInt();
		EntityDataSerializer<?> ser = EntityDataSerializers.getSerializer(s);
		if (ser == null) {
			throw new IllegalStateException("Unknown serializer type " + s);
		}
		return read(b, id, ser);
	}

	private static <T> DataValue<T> read(FriendlyByteBuf b, int id, EntityDataSerializer<T> ser) {
		return new DataValue<>(id, ser, ser.read(b));
	}

	private SynchedEntityData.DataItem<T> item() {
		return new SynchedEntityData.DataItem<>(serializer.createAccessor(id), value);
	}

	/** As 1.19.3's SynchedEntityData.assignValues(List of DataValue). */
	public static void assign(SynchedEntityData data, List<DataValue<?>> values) {
		List<SynchedEntityData.DataItem<?>> items = new ArrayList<>();
		for (DataValue<?> v : values) {
			items.add(v.item());
		}
		data.assignValues(items);
	}
}
