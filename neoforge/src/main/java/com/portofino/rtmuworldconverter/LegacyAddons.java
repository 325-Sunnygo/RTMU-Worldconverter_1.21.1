package com.portofino.rtmuworldconverter;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** RTM の追加 mod (SignalControllerMod・ATSAssistMod) のブロック。RTMU 版が入っている時だけ、設定ごと変換する */
final class LegacyAddons {
    private static final String SIGNAL_CONTROLLER = "signalcontrollermod:signal_controller";
    private static final String GROUND_UNIT = "atsassistmod:ground_unit";
    private static final String IFTTT = "atsassistmod:ifttt";
    /** 本家 TrainProtectionType.ATACS */
    private static final int ATACS = 10;

    private LegacyAddons() {
    }

    /** 追加 mod のブロックでないか、RTMU 版が入っていなければ null */
    static LegacyBlocks.Converted convert(LegacyWorld world, String name, int meta, CompoundTag tile) {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "signalcontrollermod:atscontroller", "signalcontrollermod:signalcontroller" -> signalController(tile);
            case "atsassistmod:tile.atsassistmod:groundunit" -> groundUnit(meta, tile, true);
            case "atsassistmod:groundunit" -> groundUnit(meta, tile, false);
            case "atsassistmod:tile.atsassistmod:ifttt", "atsassistmod:ifttt" -> ifttt(world, tile);
            default -> null;
        };
    }

    private static BlockState block(String id) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).map(Block::defaultBlockState).orElse(null);
    }

    private static CompoundTag tag(String id) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        return tag;
    }

    // ---- SignalControllerMod ----

    private static LegacyBlocks.Converted signalController(CompoundTag tile) {
        BlockState state = block(SIGNAL_CONTROLLER);
        if (state == null) {
            return null;
        }
        CompoundTag out = tag(SIGNAL_CONTROLLER);
        LegacyNames.copy(tile, out, "signalType", "last", "repeat", "reducedSpeed", "above");
        out.put("nextSignalList", positions(tile, "nextSignal"));
        out.put("displayPosList", positions(tile, "displayPos"));
        return new LegacyBlocks.Converted(state, out);
    }

    /** 1.12.2 は long、1.7.10 は x y z の組、その前は番号付きの int 配列 */
    private static ListTag positions(CompoundTag tile, String key) {
        ListTag out = new ListTag();
        if (tile.contains(key + "List", Tag.TAG_LIST)) {
            ListTag list = tile.getList(key + "List", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag old = list.getCompound(i);
                if (old.contains("pos", Tag.TAG_LONG)) {
                    // 1.12.2 の BlockPos.toLong: x 26 ビット, y 12 ビット, z 26 ビット
                    long packed = old.getLong("pos");
                    out.add(position((int) (packed >> 38), (int) (packed << 26 >> 52), (int) (packed << 38 >> 38)));
                } else {
                    out.add(position(old.getInt("x"), old.getInt("y"), old.getInt("z")));
                }
            }
        } else {
            for (int i = 0; i < tile.getInt(key + "Size"); i++) {
                int[] old = tile.getIntArray(key + i);
                out.add(old.length < 3 ? position(0, 0, 0) : position(old[0], old[1], old[2]));
            }
        }
        return out;
    }

    private static CompoundTag position(int x, int y, int z) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("X", x);
        tag.putInt("Y", y);
        tag.putInt("Z", z);
        return tag;
    }

    // ---- ATSAssistMod ----

    /** 種類はメタデータ。old: 1.7.10 */
    private static LegacyBlocks.Converted groundUnit(int meta, CompoundTag tile, boolean old) {
        BlockState state = block(GROUND_UNIT);
        if (state == null) {
            return null;
        }
        CompoundTag out = tag(GROUND_UNIT);
        out.putInt("unitType", meta);
        LegacyNames.copy(tile, out, "linkRedStone", "redStoneOutput", "speedLimit", "distance", "autoBrake", "trainDistance",
                "lateCancel", "state", "tpType");
        // 版の印が無い頃のデータ。本家は読んだ後の最初の tick で同じ直しをする
        if (old && tile.getByte("version") == 0) {
            if (meta == 4 || meta == 6) {
                out.putDouble("distance", tile.getDouble("distance") - 2);
            } else if (meta == 14) {
                out.putInt("tpType", ATACS);
            }
        }
        return new LegacyBlocks.Converted(LegacyBlocks.with(state, "unit_type", meta), out);
    }

    private static LegacyBlocks.Converted ifttt(LegacyWorld world, CompoundTag tile) {
        BlockState state = block(IFTTT);
        if (state == null) {
            return null;
        }
        CompoundTag out = tag(IFTTT);
        out.putBoolean("AnyMatch", tile.getBoolean("anyMatch"));
        out.putBoolean("NotFirst", tile.getBoolean("notFirst"));
        out.putInt("RedStoneOutput", tile.getInt("redStoneOutput"));
        out.put("ThisList", containers(world, tile, "iftttThis"));
        out.put("ThatList", containers(world, tile, "iftttThat"));
        return new LegacyBlocks.Converted(state, out);
    }

    /** 条件か動作の並び。読めない物は飛ばす */
    private static ListTag containers(LegacyWorld world, CompoundTag tile, String key) {
        List<Object> read = new ArrayList<>();
        try {
            if (tile.contains(key, Tag.TAG_STRING)) {
                // Java の直列化を数の並びにした JSON (1.12.2 と古い 1.7.10)
                for (JsonElement element : JsonParser.parseString(tile.getString(key)).getAsJsonArray()) {
                    JsonArray numbers = element.getAsJsonArray();
                    byte[] bytes = new byte[numbers.size()];
                    for (int i = 0; i < bytes.length; i++) {
                        bytes[i] = numbers.get(i).getAsByte();
                    }
                    read.add(JavaObjects.read(bytes));
                }
            } else {
                // 欄の名前をそのまま書いた JSON (新しい 1.7.10)
                ListTag list = tile.getList(key + "List", Tag.TAG_COMPOUND);
                for (int i = 0; i < list.size(); i++) {
                    read.add(plain(JsonParser.parseString(new String(list.getCompound(i).getByteArray("data"), StandardCharsets.UTF_8))));
                }
            }
        } catch (IOException | RuntimeException broken) {
            WorldConverterMod.LOGGER.warn("[RTMU Worldconverter] IFTTT の設定を最後まで読めませんでした ({})", key, broken);
        }
        ListTag out = new ListTag();
        for (Object container : read) {
            CompoundTag converted = container instanceof JavaObjects.Instance known ? container(world, known) : null;
            if (converted != null) {
                out.add(converted);
            }
        }
        return out;
    }

    /** JSON を JavaObjects と同じ形にする。オブジェクトの型は @class */
    private static Object plain(JsonElement json) {
        if (json instanceof JsonObject object) {
            Map<String, Object> fields = new LinkedHashMap<>();
            object.entrySet().forEach(entry -> fields.put(entry.getKey(), plain(entry.getValue())));
            return new JavaObjects.Instance(String.valueOf(fields.remove("@class")), fields, List.of());
        }
        if (json instanceof JsonArray array) {
            List<Object> values = new ArrayList<>();
            array.forEach(value -> values.add(plain(value)));
            return values;
        }
        if (json instanceof JsonPrimitive value) {
            return value.isBoolean() ? (Object) value.getAsBoolean() : value.isNumber() ? value.getAsNumber() : value.getAsString();
        }
        return null;
    }

    /** 本家の IFTTTContainer 1 つを RTMU 版の書き方にする。知らない種類は null */
    private static CompoundTag container(LegacyWorld world, JavaObjects.Instance container) {
        Map<String, Object> old = container.fields();
        CompoundTag out = new CompoundTag();
        out.putBoolean("Once", Boolean.TRUE.equals(old.get("once")));
        int type;
        switch (container.type().substring(container.type().lastIndexOf('$') + 1)) {
            case "RedStoneInput" -> {
                type = 110;
                out.putString("Mode", text(old.get("mode")));
                out.putInt("Value", number(old.get("value")));
            }
            case "SimpleDetectTrain" -> {
                type = 120;
                out.putString("DetectMode", text(old.get("detectMode")));
            }
            case "Cars", "Speed" -> {
                type = container.type().endsWith("Cars") ? 121 : 122;
                out.putString("Comparison", text(old.get("comparisonType")));
                out.putInt("Value", number(old.get("value")));
            }
            case "TrainDataMap" -> {
                type = 124;
                out.putString("DataType", text(old.get("dataType")));
                out.putString("Key", text(old.get("key")));
                out.putString("Value", text(old.get("value")));
                out.putString("Comparison", text(old.get("comparisonType")));
            }
            case "TrainDirection" -> {
                type = 125;
                out.putString("Direction", text(old.get("direction")));
            }
            case "CrossingObstacleDetection" -> {
                type = 130;
                out.putIntArray("StartCC", numbers(old.get("startCC")));
                out.putIntArray("EndCC", numbers(old.get("endCC")));
            }
            case "RedStoneOutput" -> {
                type = 210;
                out.putBoolean("TrainCarsOutput", Boolean.TRUE.equals(old.get("trainCarsOutput")));
                out.putInt("OutputLevel", number(old.get("outputLevel")));
            }
            case "PlaySound" -> {
                type = 211;
                out.putString("SoundName", text(old.get("soundName")));
                out.putIntArray("Pos", numbers(old.get("pos")));
                out.putInt("Radius", number(old.get("radius")));
            }
            case "ExecuteCommand" -> {
                type = 212;
                out.putString("Command", text(old.get("command")));
                if (old.get("displayName") != null) {
                    out.putString("DisplayName", text(old.get("displayName")));
                }
            }
            case "SetBlock" -> {
                type = 213;
                ListTag list = new ListTag();
                if (old.get("posList") instanceof List<?> entries) {
                    for (Object entry : entries) {
                        // x y z ブロックの番号 メタデータ
                        int[] values = numbers(entry);
                        if (values.length >= 5) {
                            CompoundTag target = position(values[0], values[1], values[2]);
                            target.putString("Block", blockId(world, values[3], values[4]));
                            list.add(target);
                        }
                    }
                }
                out.put("PosList", list);
            }
            case "DataMap" -> {
                type = 221;
                out.putString("DataType", text(old.get("dataType")));
                out.putString("Key", text(old.get("key")));
                out.putString("Value", text(old.get("value")));
            }
            case "TrainSignal" -> {
                type = 223;
                out.putInt("Signal", number(old.get("signal")));
            }
            case "JavaScript" -> {
                type = 230;
                out.putString("JsText", text(old.get("jsText")));
                out.putBoolean("Error", Boolean.TRUE.equals(old.get("error")));
                out.putString("ScriptName", text(old.get("scriptName")));
                UUID uuid = uuid(old.get("uuid"));
                if (uuid != null) {
                    out.putUUID("Uuid", uuid);
                }
            }
            default -> {
                return null;
            }
        }
        out.putInt("TypeId", type);
        return out;
    }

    /** 置くブロックは番号とメタデータで保存されている。今の名前と状態にする */
    private static String blockId(LegacyWorld world, int id, int meta) {
        String name = world.blockName(id);
        LegacyBlocks.Converted converted = name == null ? null : LegacyBlocks.convert(world, name, meta, new CompoundTag());
        return converted == null ? "" : BlockStateParser.serialize(converted.state());
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static int number(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }

    private static int[] numbers(Object value) {
        if (value instanceof int[] array) {
            return array;
        }
        return value instanceof List<?> list ? list.stream().mapToInt(LegacyAddons::number).toArray() : new int[0];
    }

    private static UUID uuid(Object value) {
        if (value instanceof JavaObjects.Instance id && id.fields().get("mostSigBits") instanceof Number most
                && id.fields().get("leastSigBits") instanceof Number least) {
            return new UUID(most.longValue(), least.longValue());
        }
        try {
            return value instanceof String text && !text.isEmpty() ? UUID.fromString(text) : null;
        } catch (IllegalArgumentException broken) {
            return null;
        }
    }
}
