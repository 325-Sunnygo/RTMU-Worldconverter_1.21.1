package com.portofino.rtmuworldconverter;

import com.portofino.realtrainmodunofficial.installedobject.InstalledObjectCategory;
import com.portofino.realtrainmodunofficial.vehicle.VehicleRegistry;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.cfg.TrainConfigAdapter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** RTM のエンティティの変換。乗り降りの関係も、ここでほどいて組み直す。 */
final class LegacyEntities {
    /** バニラの乗客に付けておく目印。バニラの変換はこれを残す */
    static final String VEHICLE_MARK = "rtmwcVehicle";

    private static final Set<String> TRAINS = Set.of("train", "electriccar", "dieselcar", "freightcar", "tanker", "testcar");

    private LegacyEntities() {
    }

    /** RTM のエンティティの種類。違えば null。1.7.10 は RTM.RTM.E.Train、1.12.2 は rtm:electric_car */
    private static String kind(CompoundTag entity) {
        String id = entity.getString("id").toLowerCase(Locale.ROOT);
        if (id.startsWith("rtm.")) {
            return id.substring(id.lastIndexOf('.') + 1);
        }
        return id.startsWith("rtm:") ? id.substring(4).replace("_", "") : null;
    }

    static boolean isConvertible(CompoundTag entity) {
        return kind(entity) != null;
    }

    /**
     * エンティティ 1 体と、乗っている物・乗り物をすべて振り分ける。
     *
     * @param vanilla   バニラの変換に任せる物
     * @param converted RTMU の形にした物
     */
    static void split(LegacyWorld world, CompoundTag entity, ListTag vanilla, ListTag converted) {
        CompoundTag self = entity.copy();
        CompoundTag vehicle = null;
        if (self.contains("Riding", Tag.TAG_COMPOUND)) {
            // 1.7.10: 乗客の中に乗り物が入っている
            CompoundTag riding = self.getCompound("Riding");
            if (kind(riding) != null || kind(self) != null) {
                self.remove("Riding");
                vehicle = riding;
                split(world, riding, vanilla, converted);
            }
        }
        if (self.contains("Passengers", Tag.TAG_LIST)) {
            // 1.12.2: 乗り物の中に乗客が入っている
            ListTag passengers = self.getList("Passengers", Tag.TAG_COMPOUND);
            if (kind(self) != null || passengers.stream().anyMatch(p -> kind((CompoundTag) p) != null)) {
                self.remove("Passengers");
                for (Tag tag : passengers) {
                    CompoundTag passenger = (CompoundTag) tag;
                    int before = converted.size();
                    split(world, passenger, vanilla, converted);
                    mark(self, converted.size() > before ? converted.getCompound(converted.size() - 1)
                            : vanilla.isEmpty() ? null : vanilla.getCompound(vanilla.size() - 1));
                }
            }
        }
        if (kind(self) == null) {
            if (vehicle != null) {
                mark(vehicle, self);
            }
            LegacyItems.hide(world, self);
            vanilla.add(self);
            return;
        }
        String kind = kind(self);
        CompoundTag result = convert(world, kind, self, converted);
        if (result == null) {
            if (!kind.equals("floor")) {
                world.report.lost("entity", self.getString("id"));
            }
            return;
        }
        if (vehicle != null) {
            mark(vehicle, result);
        } else if (entity.contains(VEHICLE_MARK)) {
            LegacyNames.copy(entity, result, VEHICLE_MARK);
        }
        converted.add(result);
    }

    /** 列車に直接乗っていた物だけを覚える。座席 (床) は RTMU が作り直すので乗せられない */
    private static void mark(CompoundTag vehicle, CompoundTag passenger) {
        String kind = kind(vehicle);
        if (passenger != null && kind != null && !kind.equals("floor") && !kind.equals("bogie")) {
            passenger.putString(VEHICLE_MARK, uuid(vehicle).toString());
        }
    }

    /** 目印の付いた乗客を乗り物の中へ移す。entities はすべて今の形になっていること */
    static void seat(ListTag entities) {
        for (int i = entities.size() - 1; i >= 0; i--) {
            CompoundTag passenger = entities.getCompound(i);
            String wanted = passenger.getString(VEHICLE_MARK);
            if (wanted.isEmpty()) {
                continue;
            }
            passenger.remove(VEHICLE_MARK);
            for (Tag tag : entities) {
                CompoundTag vehicle = (CompoundTag) tag;
                if (vehicle != passenger && vehicle.hasUUID("UUID") && vehicle.getUUID("UUID").toString().equals(wanted)) {
                    ListTag passengers = vehicle.getList("Passengers", Tag.TAG_COMPOUND);
                    passengers.add(passenger);
                    vehicle.put("Passengers", passengers);
                    entities.remove(i);
                    break;
                }
            }
        }
    }

    private static UUID uuid(CompoundTag entity) {
        return new UUID(entity.getLong("UUIDMost"), entity.getLong("UUIDLeast"));
    }

    private static CompoundTag convert(LegacyWorld world, String kind, CompoundTag old, ListTag siblings) {
        CompoundTag out = new CompoundTag();
        LegacyNames.copy(old, out, "Pos", "Motion", "Rotation", "FallDistance", "Fire", "Air", "OnGround", "Invulnerable", "PortalCooldown");
        out.putUUID("UUID", uuid(old));
        if (TRAINS.contains(kind)) {
            train(world, old, out, siblings);
            return out;
        }
        switch (kind) {
            case "bogie" -> {
                id(out, "rtm_bogie");
                LegacyNames.copy(old, out, "isFront", "bogieId", "trainUUID_Most", "trainUUID_Least");
                // 1.12.2 で保存された台車は使わない (列車と一緒に作る)
                return old.contains("bogieId") ? out : null;
            }
            case "floor" -> {
                if (!old.getBoolean("Independent")) {
                    return null;   // 座席は列車を読み込んだ時に RTMU が作る
                }
                id(out, "rtm_floor");
                part(old, out);
                LegacyNames.copy(old, out, "seatType");
            }
            case "container", "artillery", "tie" -> {
                id(out, "rtm_" + kind);
                part(old, out);
                cargo(world, kind, old, out);
            }
            case "motorman" -> {
                id(out, "rtm_motorman");
                living(old, out);
                CompoundTag diagram = LegacyItems.convert(world, old.getList("DiagramRTM", Tag.TAG_COMPOUND).getCompound(0));
                if (diagram != null) {
                    out.put("DiagramRTM", diagram);
                }
            }
            case "npc" -> {
                id(out, "rtm_npc");
                living(old, out);
                out.putString("ModelId", LegacyNames.model(old, ""));
                LegacyNames.copy(old, out, "Menu");
                if (old.contains("menu")) {
                    out.putString("Menu", old.getString("menu"));
                }
                out.put("State", LegacyNames.state(old));
                out.put("Inventory", LegacyItems.convertList(world, old.getList("Inventory", Tag.TAG_COMPOUND)));
            }
            case "atc" -> installed(old, out, "atc", InstalledObjectCategory.ATC, "ATC_01");
            case "traindetector" -> installed(old, out, "train_detector_entity", InstalledObjectCategory.TRAIN_DETECTOR, "TrainDetector_01");
            case "transponder" -> installed(old, out, "transponder", InstalledObjectCategory.TRANSPONDER, "");
            case "bumpingpost" -> installed(old, out, "bumping_post_entity", InstalledObjectCategory.BUMPING_POST, "BumpingPost_Type2");
            case "car", "ship", "plane", "trolley", "lift" -> {
                if (old.contains("NGTO")) {
                    CompoundTag vehicle = old.getCompound("NGTO").copy();
                    if (vehicle.contains("NGTO")) {
                        vehicle.put("NGTO", LegacyStructures.convertNgto(world, vehicle.getCompound("NGTO")));
                    }
                    id(out, kind.equals("ship") || kind.equals("plane") ? "rtm_ngto_" + kind : "rtm_ngto_car");
                    out.put("VehicleNGTO", vehicle);
                } else {
                    id(out, "car");
                    out.putString("VehicleId", LegacyNames.model(old, ""));
                    out.put("State", LegacyNames.state(old));
                }
            }
            case "fluid" -> {
                id(out, "rtm_fluid");
                LegacyNames.copy(old, out, "type", "temperture");
            }
            case "bullet" -> {
                id(out, "rtm_bullet");
                LegacyNames.copy(old, out, "life", "canBreak", "bulletType");
            }
            default -> {
                return null;
            }
        }
        return out;
    }

    private static void id(CompoundTag out, String name) {
        out.putString("id", LegacyNames.RTMU + name);
    }

    private static void living(CompoundTag old, CompoundTag out) {
        float health = old.contains("HealF") ? old.getFloat("HealF") : old.getFloat("Health");
        out.putFloat("Health", health <= 0.0F ? 20.0F : health);
        out.putBoolean("PersistenceRequired", true);
    }

    private static void part(CompoundTag old, CompoundTag out) {
        LegacyNames.copy(old, out, "Independent", "vecX", "vecY", "vecZ", "trainUUID_Most", "trainUUID_Least");
    }

    private static void installed(CompoundTag old, CompoundTag out, String id, InstalledObjectCategory category, String fallback) {
        id(out, id);
        String model = LegacyNames.model(old, fallback);
        out.putString("ModelName", model.isEmpty() ? "" : LegacyNames.objectId(category, model));
        out.put("State", LegacyNames.state(old));
        LegacyNames.copy(old, out, "RotationRoll", "PositionX", "PositionY", "PositionZ", "RotationYaw", "RotationPitch");
        if (old.contains("connections")) {
            out.put("connections", LegacyBlocks.connections(old, false));
        }
    }

    private static void cargo(LegacyWorld world, String kind, CompoundTag old, CompoundTag out) {
        CompoundTag item = old.getCompound("ContainerItem").copy();
        if (kind.equals("artillery")) {
            LegacyNames.copy(old, out, "barrelYaw", "barrelPitch", "ammo");
        }
        CompoundTag tag = item.getCompound("tag");
        // 1.7.10 の大砲はモデル名をアイテムではなくエンティティの側に持つことがある
        if (LegacyNames.model(tag, "").isEmpty() && !LegacyNames.model(old, "").isEmpty()) {
            tag.putString("ModelName", LegacyNames.model(old, ""));
        }
        if (!tag.contains("State") && old.contains("State")) {
            LegacyNames.copy(old, tag, "State");
        }
        item.put("tag", tag);
        CompoundTag stack = LegacyItems.convert(world, item);
        if (stack != null) {
            out.put("ContainerItem", stack);
        }
        LegacyNames.copy(old, out, "cargoId");
    }

    private static void train(LegacyWorld world, CompoundTag old, CompoundTag out, ListTag siblings) {
        id(out, "rtm_train");
        String model = LegacyNames.model(old, "");
        out.putString("modelName", model);
        out.put("State", LegacyNames.state(old));
        LegacyNames.copy(old, out, "trainDir", "byteArray", "cabDir");
        CompoundTag entry = old.getCompound("FormationEntry").copy();
        boolean modern = !entry.contains("FormationSize");
        if (entry.contains("FormationId") && modern) {
            int size = Math.max(world.formationSize(entry.getLong("FormationId")), entry.getByte("EntryPos") + 1);
            entry.putInt("FormationSize", size);
        }
        out.put("FormationEntry", entry);
        out.put("Items", LegacyItems.convertList(world, old.getList("Items", Tag.TAG_COMPOUND)));
        if (world.version() > 0) {
            // 1.12.2 は台車を保存しない。RTMU は台車が無いと走れないので作る
            siblings.add(bogie(old, model, 0));
            siblings.add(bogie(old, model, 1));
        }
    }

    /** BogieController.setupBogiePos と同じ位置に置く */
    private static CompoundTag bogie(CompoundTag train, String model, int index) {
        TrainConfig config = TrainConfigAdapter.get(VehicleRegistry.getById(model) == null ? "" : model);
        float[][] positions = config == null ? null : config.getBogiePos();
        float distance = positions == null || positions.length < 2 ? (index == 0 ? 5.0F : -5.0F) : positions[index][2];
        ListTag pos = train.getList("Pos", Tag.TAG_DOUBLE);
        float yaw = Mth.wrapDegrees(train.getList("Rotation", Tag.TAG_FLOAT).getFloat(0));
        double radians = Math.toRadians(yaw);
        UUID owner = uuid(train);

        CompoundTag out = new CompoundTag();
        id(out, "rtm_bogie");
        // 同じ列車をもう一度変換しても同じ台車になるようにする
        out.putUUID("UUID", UUID.nameUUIDFromBytes(("rtmwc:" + owner + ":" + index).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        ListTag position = new ListTag();
        position.addAll(List.of(DoubleTag.valueOf(pos.getDouble(0) + Math.sin(radians) * distance), DoubleTag.valueOf(pos.getDouble(1)),
                DoubleTag.valueOf(pos.getDouble(2) + Math.cos(radians) * distance)));
        out.put("Pos", position);
        ListTag rotation = new ListTag();
        rotation.addAll(List.of(FloatTag.valueOf(index == 0 ? yaw : Mth.wrapDegrees(yaw + 180.0F)), FloatTag.valueOf(0.0F)));
        out.put("Rotation", rotation);
        out.putByte("bogieId", (byte) index);
        // 進行方向の側の台車が前 (EntityTrainBase.setTrainDirection)
        out.putBoolean("isFront", (train.getInt("trainDir") == 1) == (index == 1));
        out.putLong("trainUUID_Most", owner.getMostSignificantBits());
        out.putLong("trainUUID_Least", owner.getLeastSignificantBits());
        return out;
    }
}
