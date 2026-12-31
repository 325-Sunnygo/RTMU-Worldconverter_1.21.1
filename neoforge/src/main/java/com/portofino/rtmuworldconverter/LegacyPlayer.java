package com.portofino.rtmuworldconverter;

import com.mojang.serialization.Dynamic;
import net.minecraft.nbt.CompoundTag;

/** プレイヤーのデータ。持ち物を変換し、乗っていた RTM の車両を外す (車両はチャンクの側で出す)。 */
public final class LegacyPlayer {
    private LegacyPlayer() {
    }

    public static boolean isLegacy(int version) {
        return version < LegacyWorld.FLATTENED_VERSION && LegacyWorld.current() != null;
    }

    @SuppressWarnings("unchecked")
    public static <T> Dynamic<T> before(Dynamic<T> data) {
        LegacyWorld world = LegacyWorld.current();
        if (world == null || !(data.getValue() instanceof CompoundTag original)) {
            return data;
        }
        CompoundTag tag = original.copy();
        if (LegacyEntities.isConvertible(tag.getCompound("Riding"))) {
            tag.remove("Riding");
        }
        if (LegacyEntities.isConvertible(tag.getCompound("RootVehicle").getCompound("Entity"))) {
            tag.remove("RootVehicle");
        }
        LegacyItems.hide(world, tag);
        return new Dynamic<>(data.getOps(), (T) tag);
    }

    public static <T> Dynamic<T> after(Dynamic<T> data) {
        LegacyWorld world = LegacyWorld.current();
        if (world != null && data.getValue() instanceof CompoundTag tag) {
            LegacyItems.restore(world, tag);
        }
        return data;
    }
}
