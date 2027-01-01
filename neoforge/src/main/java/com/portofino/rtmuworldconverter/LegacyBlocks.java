package com.portofino.rtmuworldconverter;

import com.portofino.realtrainmodunofficial.installedobject.InstalledObjectCategory;
import com.portofino.realtrainmodunofficial.installedobject.InstalledObjectDefinition;
import com.portofino.realtrainmodunofficial.installedobject.InstalledObjectRegistry;
import jp.ngt.ngtlib.block.LegacyBlockStates;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.Map;

/** 古いブロック 1 つ (名前・メタデータ・タイルエンティティ) を RTMU のブロックにする。 */
final class LegacyBlocks {
    /** blockEntity は id まで入り、座標は入らない。無ければ null */
    record Converted(BlockState state, CompoundTag blockEntity) {
    }

    private record Machine(InstalledObjectCategory category, String defaultModel) {
    }

    private static final Map<String, Machine> MACHINES = Map.ofEntries(
            Map.entry("fluorescent", new Machine(InstalledObjectCategory.FLUORESCENT, "Fluorescent01")),
            Map.entry("insulator", new Machine(InstalledObjectCategory.INSULATOR, "Insulator01")),
            Map.entry("connector", new Machine(InstalledObjectCategory.CONNECTOR_INPUT, "Input01")),
            Map.entry("signal", new Machine(InstalledObjectCategory.SIGNAL, "4colorB")),
            Map.entry("crossing", new Machine(InstalledObjectCategory.CROSSING, "CrossingGate01R")),
            Map.entry("turnstile", new Machine(InstalledObjectCategory.TICKET_GATE, "Turnstile01")),
            Map.entry("point", new Machine(InstalledObjectCategory.POINT, "Point01A")),
            Map.entry("ticketvendor", new Machine(InstalledObjectCategory.TICKET_VENDOR, "Vendor01")),
            Map.entry("lightblock", new Machine(InstalledObjectCategory.LIGHT, "SearchLight01")),
            Map.entry("speaker", new Machine(InstalledObjectCategory.SPEAKER, "Speaker01")),
            Map.entry("linepole", new Machine(InstalledObjectCategory.OVERHEAD_LINE_POLE, "LinePole01")),
            Map.entry("framework", new Machine(InstalledObjectCategory.OVERHEAD_LINE_POLE, "IronFrame01")),
            Map.entry("pipe", new Machine(InstalledObjectCategory.PIPE, "Pipe01_Connectable")),
            Map.entry("scaffold", new Machine(InstalledObjectCategory.SCAFFOLD, "Scaffold01")),
            Map.entry("scaffoldstairs", new Machine(InstalledObjectCategory.STAIR, "ScaffoldStair01")),
            Map.entry("plantornament", new Machine(InstalledObjectCategory.PLANT, "Tree01")),
            Map.entry("mechanism", new Machine(InstalledObjectCategory.MECHANISM, "")),
            Map.entry("signboard", new Machine(InstalledObjectCategory.SIGNBOARD, "")),
            Map.entry("railroadsign", new Machine(InstalledObjectCategory.RAILROAD_SIGN, "")),
            Map.entry("rrs", new Machine(InstalledObjectCategory.RAILROAD_SIGN, "")),
            Map.entry("flag", new Machine(InstalledObjectCategory.FLAG, "")));

    /** 名前が変わっただけのブロック */
    private static final Map<String, String> SIMPLE = Map.ofEntries(
            Map.entry("ironpillar", "iron_pillar"),
            Map.entry("firebrick", "fire_brick"),
            Map.entry("hotstovebrick", "hot_stove_brick"),
            Map.entry("slot", "slot"),
            Map.entry("furnacefire", "furnace_fire"),
            Map.entry("exhaustgas", "exhaust_gas"),
            Map.entry("pigironl", "pig_iron_l"),
            Map.entry("steell", "steel_l"),
            Map.entry("steelslab", "steel_slab"),
            Map.entry("steelmaterial", "steel_material"),
            Map.entry("mirror", "mirror"),
            Map.entry("mirrorcube", "mirror_cube"),
            Map.entry("effect", "effect"));

    /** 塗装できる枠は、モデル名が無い時代はメタデータで色を持っていた (1.7.10 の MapColor の並び) */
    private static final int[] FRAME_COLORS = {
            0x191919, 0x993333, 0x667F33, 0x664C33, 0x334CB2, 0x7F3FB2, 0x4C7F99, 0x999999,
            0x4C4C4C, 0xF27FA5, 0x7FCC19, 0xE5E533, 0x6699D8, 0xB24CD8, 0xD87F33, 0xFFFFFF};

    private LegacyBlocks() {
    }

    /** 変換できなければ null。tile は無ければ空 */
    static Converted convert(LegacyWorld world, String name, int meta, CompoundTag tile) {
        BlockState mapped = world.mapping.get(name, meta);
        if (mapped != null) {
            return new Converted(mapped, null);
        }
        String own = LegacyNames.own(name);
        if (own == null) {
            return LegacyNames.isVanilla(name) ? new Converted(LegacyBlockStates.toState(name, meta), null)
                    : LegacyAddons.convert(world, name, meta, tile);
        }
        Machine machine = MACHINES.get(own);
        if (machine != null) {
            return entity("installed_object", "installed_object", installedObject(world, own, machine, meta, tile));
        }
        if (own.startsWith("lr") || own.startsWith("largerail") || own.equals("turntablecore")) {
            return rail(own, tile);
        }
        String simple = SIMPLE.get(own);
        if (simple != null) {
            BlockState state = block(LegacyNames.RTMU + simple);
            state = with(state, "heat", meta);
            state = with(state, "temperature", meta);
            state = with(state, "amount", meta);
            state = with(state, "alpha", meta);
            if (state.hasProperty(BlockStateProperties.FACING) && meta < 6) {
                state = state.setValue(BlockStateProperties.FACING, Direction.from3DDataValue(meta));
            }
            return switch (simple) {
                case "slot", "effect" -> new Converted(state, tag(simple));
                case "mirror", "mirror_cube" -> new Converted(state, tag("mirror"));
                default -> new Converted(state, null);
            };
        }
        return switch (own) {
            case "marker", "markerslope" -> marker("marker", meta, tile);
            case "markerswitch" -> marker("marker_switch", meta, tile);
            case "markerstraight" -> marker("marker_straight", meta, tile);
            case "brickslab" -> new Converted(block(LegacyNames.RTMU + "brick_slab")
                    .setValue(BlockStateProperties.SLAB_TYPE, (meta & 8) != 0 ? SlabType.TOP : SlabType.BOTTOM), null);
            case "brickdoubleslab" -> new Converted(block(LegacyNames.RTMU + "brick_slab")
                    .setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE), null);
            case "signalconverter" -> {
                CompoundTag out = tag("signal_converter");
                LegacyNames.copy(tile, out, "comparatorIndex", "signal_0", "signal_1");
                yield new Converted(with(block(LegacyNames.RTMU + "signal_converter"), "type", meta), out);
            }
            case "trainworkbench" -> {
                CompoundTag out = tag("train_workbench");
                out.put("Items", LegacyItems.convertList(world, tile.getList("Items", Tag.TAG_COMPOUND)));
                yield new Converted(block(LegacyNames.RTMU + (meta == 1 ? "rail_workbench" : "train_workbench")), out);
            }
            case "stationcore" -> {
                CompoundTag out = tag("station_core");
                out.putString("station_name", tile.contains("station_name") ? tile.getString("station_name") : tile.getString("StationName"));
                LegacyNames.copy(tile, out, "Width", "Height", "Depth");
                yield new Converted(block(LegacyNames.RTMU + "station_core"), out);
            }
            case "movingmachine" -> new Converted(block(LegacyNames.RTMU + "moving_machine"), movingMachine(world, tile));
            case "decoration" -> {
                CompoundTag out = tag("decoration");
                LegacyNames.copy(tile, out, "ModelName");
                yield new Converted(block(LegacyNames.RTMU + "decoration"), out);
            }
            case "miniature" -> {
                CompoundTag out = tag("miniature");
                CompoundTag content = tile.copy();
                for (String key : new String[]{"id", "x", "y", "z", "Yaw", "AttachSide"}) {
                    content.remove(key);
                }
                LegacyStructures.convertMiniature(world, content);
                out.put("Miniature", content);
                out.putFloat("Rotation", tile.getFloat("Yaw"));
                out.putByte("AttachSide", tile.contains("AttachSide") ? tile.getByte("AttachSide") : 1);
                yield new Converted(block(LegacyNames.RTMU + "miniature"), out);
            }
            case "trainmodelblock", "sounder", "soundremover", "trainplacerblock" -> apple(name, own, tile);
            default -> null;
        };
    }

    // ---- 設置物 ----

    private static CompoundTag installedObject(LegacyWorld world, String own, Machine machine, int meta, CompoundTag tile) {
        InstalledObjectCategory category = machine.category();
        String model = LegacyNames.model(tile, "");
        CompoundTag state = LegacyNames.state(tile);
        CompoundTag out = new CompoundTag();
        if (category == InstalledObjectCategory.CONNECTOR_INPUT) {
            // メタデータ 0-5 が入力、6-11 が出力。1.12.2 はタイルエンティティも別
            boolean output = tile.getString("id").endsWith("ConnectorOut") || tile.getString("id").endsWith("connectorout") || meta >= 6;
            if (output) {
                category = InstalledObjectCategory.CONNECTOR_OUTPUT;
            }
            if (model.isEmpty()) {
                model = output ? "Output01" : "Input01";
            }
        }
        if (model.isEmpty()) {
            model = switch (own) {
                case "fluorescent" -> meta == 2 ? "Fluorescent01Broken" : meta > 2 ? "FluorescentCovered01" : "Fluorescent01";
                case "linepole" -> meta == 1 ? "LinePoleFrame01" : meta == 2 ? "LinePole02" : meta == 3 ? "SignalPole01" : "LinePole01";
                default -> machine.defaultModel();
            };
            if (own.equals("framework") || own.startsWith("scaffold")) {
                state.putInt("Color", FRAME_COLORS[meta & 15]);
            }
        } else if (category == InstalledObjectCategory.TICKET_VENDOR && model.equals("Turnstile01")) {
            model = "Vendor01";
        }

        String id = switch (category) {
            case SIGNBOARD -> LegacyNames.textureId(category, texture(tile, "name"));
            case RAILROAD_SIGN -> LegacyNames.textureId(category, texture(tile, "textureName"));
            case FLAG -> LegacyNames.textureId(category, texture(tile, "TextureName"));
            default -> LegacyNames.objectId(category, model);
        };
        out.putString("DefinitionId", id);
        out.putString("Category", category.name());
        out.put("State", state);
        out.putInt("Color", state.getInt("Color"));

        // 位置の微調整。1.7.10 と AppleExtended でキーが違う
        LegacyNames.copy(tile, out, "offsetX", "offsetY", "offsetZ");
        // 本家の Yaw は、機械と植木では向きそのもの、それ以外では向きに足す微調整
        out.putFloat(turnsByYaw(category) ? "Yaw" : "AdjustYaw", tile.getFloat("Yaw"));
        out.putFloat("AdjustRoll", tile.getFloat(tile.contains("apRotZ") ? "apRotZ" : "RotationRoll"));
        out.putFloat("AdjustPitch", tile.getFloat(tile.contains("apRotX") ? "apRotX" : "RotationPitch"));
        String scale = tile.contains("apScale") ? "apScale" : "Scale";
        out.putFloat("AdjustScale", tile.contains(scale) ? tile.getFloat(scale) : 1.0F);
        out.putBoolean("Powered", tile.getBoolean("isGettingPower"));

        if (tile.contains("connections", Tag.TAG_LIST)) {
            out.put("Connections", connections(tile, true));
        }
        switch (category) {
            case INSULATOR -> out.putInt("MountFace", meta % 6);
            case LIGHT -> {
                InstalledObjectDefinition definition = InstalledObjectRegistry.getById(id);
                if (definition != null && definition.isRotateByMetadata()) {
                    out.putInt("MountFace", meta % 6);
                }
            }
            case CONNECTOR_INPUT, CONNECTOR_OUTPUT -> {
                out.putInt("MountFace", meta % 6);
                for (Tag tag : out.getList("Connections", Tag.TAG_COMPOUND)) {
                    CompoundTag connection = (CompoundTag) tag;
                    if (connection.getByte("Type") == 3) {
                        out.putInt("DirectX", connection.getInt("X"));
                        out.putInt("DirectY", connection.getInt("Y"));
                        out.putInt("DirectZ", connection.getInt("Z"));
                    }
                }
            }
            case SIGNBOARD -> {
                out.putInt("MountFace", meta % 6);
                out.putByte("SignDir", tile.getByte("dir"));
                LegacyNames.copy(tile.getCompound("State"), out, "Texts", "TimeTableSetting");
            }
            case RAILROAD_SIGN -> {
                if (!tile.contains("Yaw")) {
                    out.putFloat("Yaw", -meta * 90.0F);
                }
            }
            case FLUORESCENT -> out.putByte("FluorescentDir", tile.getByte("dir"));
            case SCAFFOLD, STAIR -> out.putFloat("Yaw", tile.getByte("direction") * 90.0F);
            case PIPE -> out.putInt("MountFace", tile.contains("AttachedSide") ? tile.getByte("AttachedSide")
                    : tile.contains("dir") ? switch (tile.getByte("dir")) {
                        case 0 -> 4;
                        case 2 -> 2;
                        default -> 0;
                    } : meta % 6);
            case POINT -> {
                out.putBoolean("PointActivated", tile.getBoolean("Activated"));
                if (tile.contains("Move")) {
                    out.putFloat("PointMove", tile.getFloat("Move"));
                }
            }
            case MECHANISM -> {
                CompoundTag lower = new CompoundTag();
                lower.put("State", tile.getCompound("state"));
                out.putString("DefinitionId", LegacyNames.objectId(category, LegacyNames.model(lower, "")));
                out.put("State", LegacyNames.state(lower));
                out.putFloat("Yaw", tile.getByte("dir") * 90.0F);
            }
            case SIGNAL -> signal(world, out, meta, tile);
            default -> {
            }
        }
        if (own.equals("framework")) {
            out.putBoolean("Framework", true);
        }
        return out;
    }

    static boolean turnsByYaw(InstalledObjectCategory category) {
        return switch (category) {
            case CROSSING, LIGHT, POINT, TICKET_GATE, SPEAKER, TICKET_VENDOR, PLANT, RAILROAD_SIGN -> true;
            default -> false;
        };
    }

    private static String texture(CompoundTag tile, String oldKey) {
        String name = tile.getCompound("State").getString("ResourceName");
        return name.isEmpty() ? tile.getString(oldKey) : name;
    }

    /** 信号機は、置く前のブロック (架線柱など) を中に持っている */
    private static void signal(LegacyWorld world, CompoundTag out, int meta, CompoundTag tile) {
        out.putFloat("Yaw", tile.getInt("blockDir") * 90.0F);
        out.putFloat("AdjustYaw", 0.0F);
        out.putFloat("SignalBodyYaw", tile.getFloat("Yaw"));
        out.putInt("Electricity", tile.getInt("Signal"));
        CompoundTag state = tile.getCompound("State");
        boolean inState = state.contains("BlockName");
        String base = inState ? state.getString("BlockName") : tile.getString("blockName");
        int baseMeta = inState ? state.getByte("BlockMetadata") : meta;
        if (base.isEmpty()) {
            return;
        }
        Converted converted = convert(world, base, baseMeta, tile.getCompound("BaseBlockData"));
        if (converted == null) {
            world.report.lost("block", base);
            return;
        }
        out.put("SignalOrigBlock", NbtUtils.writeBlockState(converted.state()));
        if (converted.blockEntity() != null) {
            CompoundTag inner = converted.blockEntity();
            LegacyNames.copy(tile, inner, "x", "y", "z");
            out.put("SignalOrigTile", inner);
        }
    }

    /** ブロックは RTMU のキー、エンティティは本家のキーで配線を保存する */
    static ListTag connections(CompoundTag tile, boolean block) {
        ListTag out = new ListTag();
        for (Tag tag : tile.getList("connections", Tag.TAG_COMPOUND)) {
            CompoundTag old = (CompoundTag) tag;
            int type = old.getInt("type");
            if (type == 50 || type == 51) {
                continue;   // プレイヤーが持っている途中の電線
            }
            String wire = LegacyNames.model(old, "");
            if (type == 2) {
                type = 1;
                wire = wire.isEmpty() ? "SimpleCatenary" : wire;
            } else if (type == 1 && wire.isEmpty()) {
                wire = "BasicWireBlack";
            }
            if (!wire.isEmpty()) {
                wire = LegacyNames.objectId(InstalledObjectCategory.WIRE, wire);
            }
            CompoundTag connection = new CompoundTag();
            boolean root = !old.contains("IsRoot") || old.getBoolean("IsRoot");
            connection.putBoolean(block ? "Root" : "IsRoot", root);
            connection.putInt(block ? "X" : "x", old.getInt("x"));
            connection.putInt(block ? "Y" : "y", old.getInt("y"));
            connection.putInt(block ? "Z" : "z", old.getInt("z"));
            if (block) {
                connection.putByte("Type", (byte) type);
            } else {
                connection.putInt("type", type);
            }
            connection.putString(block ? "Wire" : "ModelName", wire);
            out.add(connection);
        }
        return out;
    }

    // ---- レール ----

    private static Converted rail(String own, CompoundTag tile) {
        // 末尾の数字 (LRBase_0 など) は使われていない見た目の番号
        String type = own.replaceFirst("[0-9]+$", "").replaceFirst("^largerail", "lr");
        String target = switch (type) {
            case "lrbase" -> "large_rail_base";
            case "lrcore" -> "large_rail_normal_core";
            case "lrsbase", "lrswitchbase" -> "large_rail_switch_base";
            case "lrscore", "lrswitchcore" -> "large_rail_switch_core";
            case "lrlbase", "lrslopebase" -> "large_rail_slope_base";
            case "lrlcore", "lrslopecore" -> "large_rail_slope_core";
            case "turntablecore" -> "turntable_core";
            default -> null;
        };
        if (target == null) {
            return null;
        }
        CompoundTag out = tile.copy();
        for (String key : new String[]{"x", "y", "z", "State"}) {
            out.remove(key);
        }
        out.putString("id", LegacyNames.RTMU + target);
        BlockState state = block(LegacyNames.RTMU + target);
        if (target.endsWith("core")) {
            CompoundTag old = tile.getCompound("State");
            if (!old.getString("ResourceName").isEmpty()) {
                out.put("Property", railProperty(old));
                out.put("State", old.getCompound("DataMap").copy());
            }
            ListTag subRails = new ListTag();
            for (Tag tag : tile.getList("SubRails", Tag.TAG_COMPOUND)) {
                subRails.add(railProperty((CompoundTag) tag));
            }
            out.put("SubRails", subRails);
            if (tile.contains("RailSection")) {
                state = with(state, "sectioned", 1);
            }
        }
        return new Converted(state, out);
    }

    /** 1.12.2 は State と同じ書き方、1.7.10 は RailModel */
    static CompoundTag railProperty(CompoundTag old) {
        CompoundTag out = old.copy();
        if (!old.getString("ResourceName").isEmpty()) {
            out = new CompoundTag();
            out.putString("RailModel", old.getString("ResourceName"));
            LegacyNames.copy(old, out, "BlockName", "BlockHeight", "AutoSplit");
            out.putInt("BlockMetadata", old.getInt("BlockMetadata"));
        }
        return out;
    }

    private static Converted marker(String block, int meta, CompoundTag tile) {
        CompoundTag out = tag("marker");
        LegacyNames.copy(tile, out, "RP", "MarkerState");
        return new Converted(with(block(LegacyNames.RTMU + block), "facing", meta & 7), out);
    }

    // ---- その他 ----

    private static CompoundTag movingMachine(LegacyWorld world, CompoundTag tile) {
        CompoundTag out = tag("moving_machine");
        putArray(out, tile.getIntArray("Range"), "width", "height", "depth");
        putArray(out, tile.getIntArray("Offset"), "offsetX", "offsetY", "offsetZ");
        putArray(out, tile.getIntArray("PairBlock"), "pairX", "pairY", "pairZ");
        out.putBoolean("isCore", tile.getBoolean("IsCore"));
        out.putFloat("speed", tile.getFloat("Speed"));
        out.putBoolean("guide", tile.getBoolean("GuideVisibility"));
        out.putDouble("posX", tile.getDouble("PosX"));
        out.putDouble("posY", tile.getDouble("PosY"));
        out.putDouble("posZ", tile.getDouble("PosZ"));
        out.putByte("moveDir", tile.getByte("MoveDir"));
        out.putInt("vehicleType", tile.getCompound("VNGTO").getInt("Type"));
        if (tile.contains("NGTO")) {
            out.put("blocks", LegacyStructures.convertNgto(world, tile.getCompound("NGTO")));
        }
        return out;
    }

    private static void putArray(CompoundTag out, int[] values, String... keys) {
        for (int i = 0; i < Math.min(values.length, keys.length); i++) {
            out.putInt(keys[i], values[i]);
        }
    }

    /** AppleExtended の追加ブロック。RTMU も同じ名前で登録している */
    private static Converted apple(String name, String own, CompoundTag tile) {
        String id = switch (own) {
            case "trainmodelblock" -> "appleextended:train_model_block";
            case "sounder" -> "arse:sounder";
            case "soundremover" -> "arse:sound_remover";
            default -> "artpe:trainplacerblock";
        };
        CompoundTag out = new CompoundTag();
        out.putString("id", id);
        switch (own) {
            case "trainmodelblock" -> {
                CompoundTag state = tile.contains("State") ? tile.getCompound("State") : tile;
                out.putString("Model", state.getString("ResourceName"));
                LegacyNames.copy(tile, out, "offsetX", "offsetY", "offsetZ", "rotationX", "rotationY", "rotationZ", "scale");
                LegacyNames.copy(state, out, "offsetX", "offsetY", "offsetZ", "rotationX", "rotationY", "rotationZ", "scale");
            }
            case "sounder" -> LegacyNames.copy(tile, out, "SelectedSound", "SelectedSound2", "UseRSIF", "Loop");
            case "soundremover" -> LegacyNames.copy(tile, out, "UseRS");
            default -> {
                ListTag models = tile.getList("SelectedModels", Tag.TAG_STRING);
                ListTag dirs = tile.getList("SelectedDirs", Tag.TAG_INT);
                ListTag cars = new ListTag();
                for (int i = 0; i < models.size(); i++) {
                    CompoundTag car = new CompoundTag();
                    car.putString("model", models.getString(i));
                    car.putInt("index", i);
                    car.putInt("dir", i < dirs.size() ? dirs.getInt(i) : 0);
                    cars.add(car);
                }
                out.put("formations", cars);
            }
        }
        return new Converted(block(id), out);
    }

    // ---- 共通 ----

    private static Converted entity(String block, String type, CompoundTag tag) {
        tag.putString("id", LegacyNames.RTMU + type);
        return new Converted(block(LegacyNames.RTMU + block), tag);
    }

    private static CompoundTag tag(String type) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", LegacyNames.RTMU + type);
        return tag;
    }

    private static BlockState block(String id) {
        Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
        return block.defaultBlockState();
    }

    /** その状態を持つブロックなら値を入れる。範囲の外の値は無視する */
    static BlockState with(BlockState state, String name, int value) {
        Property<?> property = state.getBlock().getStateDefinition().getProperty(name);
        if (property == null) {
            return state;
        }
        return with(state, property, property.getValueClass() == Boolean.class ? String.valueOf(value != 0) : String.valueOf(value));
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(v -> state.setValue(property, v)).orElse(state);
    }
}
