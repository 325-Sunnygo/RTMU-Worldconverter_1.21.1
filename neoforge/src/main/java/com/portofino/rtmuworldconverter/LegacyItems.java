package com.portofino.rtmuworldconverter;

import com.mojang.serialization.Dynamic;
import com.portofino.realtrainmodunofficial.installedobject.InstalledObjectCategory;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * アイテムの変換。
 * バニラの変換は知らないアイテムを消すので、RTM のアイテムは先に紙へ包み ({@link #hide})、変換の後で取り出す ({@link #restore})。
 */
final class LegacyItems {
    private static final String CARRIER = "rtmwcItem";
    private static final int PAPER_ID = 339;
    private static final String CUSTOM_DATA = "minecraft:custom_data";

    private static final InstalledObjectCategory[] OBJECTS = {
            InstalledObjectCategory.FLUORESCENT, InstalledObjectCategory.PLANT, null, InstalledObjectCategory.INSULATOR,
            InstalledObjectCategory.PIPE, InstalledObjectCategory.CROSSING, InstalledObjectCategory.RAILROAD_SIGN,
            InstalledObjectCategory.SIGNAL, InstalledObjectCategory.CONNECTOR_INPUT, InstalledObjectCategory.CONNECTOR_OUTPUT,
            InstalledObjectCategory.ATC, InstalledObjectCategory.TRAIN_DETECTOR, InstalledObjectCategory.TICKET_GATE,
            InstalledObjectCategory.BUMPING_POST, InstalledObjectCategory.OVERHEAD_LINE_POLE, null,
            InstalledObjectCategory.POINT, InstalledObjectCategory.SIGNBOARD, InstalledObjectCategory.TICKET_VENDOR,
            InstalledObjectCategory.LIGHT, InstalledObjectCategory.FLAG, InstalledObjectCategory.STAIR,
            InstalledObjectCategory.SCAFFOLD, InstalledObjectCategory.SPEAKER, InstalledObjectCategory.TRANSPONDER};

    private static final Map<InstalledObjectCategory, String> OBJECT_ITEMS = Map.of(
            InstalledObjectCategory.CROSSING, "crossing_gate",
            InstalledObjectCategory.POINT, "point_machine");

    /** 名前が変わっただけのアイテム (ブロックのアイテムも含む) */
    private static final Map<String, String> SIMPLE = Map.ofEntries(
            Map.entry("crowbar", "crowbar"), Map.entry("wrench", "wrench"), Map.entry("painttool", "painter"),
            Map.entry("camera", "camera"), Map.entry("nvd", "nvd"), Map.entry("bogie", "bogie"),
            Map.entry("handgun", "handgun"), Map.entry("rifle", "rifle"), Map.entry("autoloadingrifle", "autoloading_rifle"),
            Map.entry("sniperrifle", "sniper_rifle"), Map.entry("smg", "smg"), Map.entry("amr", "amr"),
            Map.entry("magazinehandgun", "magazine_handgun"), Map.entry("magazinerifle", "magazine_rifle"),
            Map.entry("magazinealr", "magazine_alr"), Map.entry("magazinesr", "magazine_sr"),
            Map.entry("magazinesmg", "magazine_smg"), Map.entry("magazineamr", "magazine_amr"),
            Map.entry("ironhacksaw", "iron_hacksaw"), Map.entry("ingotsteel", "ingot_steel"), Map.entry("paddle", "paddle"),
            Map.entry("coke", "coke"), Map.entry("bellows", "bellows"),
            Map.entry("marker", "marker"), Map.entry("markerslope", "marker"), Map.entry("markerswitch", "marker_switch"),
            Map.entry("markerstraight", "marker_straight"), Map.entry("ironpillar", "iron_pillar"),
            Map.entry("firebrick", "fire_brick"), Map.entry("hotstovebrick", "hot_stove_brick"), Map.entry("slot", "slot"),
            Map.entry("steelslab", "steel_slab"), Map.entry("steelmaterial", "steel_material"),
            Map.entry("brickslab", "brick_slab"), Map.entry("mirror", "mirror"), Map.entry("mirrorcube", "mirror_cube"),
            Map.entry("stationcore", "station_core"), Map.entry("movingmachine", "moving_machine"),
            Map.entry("effect", "effect"), Map.entry("framework", "framework"), Map.entry("scaffold", "scaffold"),
            Map.entry("scaffoldstairs", "stair"));

    private static final String[] MATERIALS = {"shaft", "wheel", "engine", "motor", "powder", null, null, null, "sheet_steel"};
    private static final String[] CONVERTERS = {"signal_converter", "signal_converter_rs", "signal_converter_increment",
            "signal_converter_decrement", "signal_converter_wireless"};

    private LegacyItems() {
    }

    // ---- バニラの変換の前後 ----

    private static boolean isStack(CompoundTag tag) {
        return tag.contains("Count", Tag.TAG_ANY_NUMERIC) && tag.contains("Damage", Tag.TAG_ANY_NUMERIC)
                && (tag.contains("id", Tag.TAG_ANY_NUMERIC) || tag.contains("id", Tag.TAG_STRING));
    }

    /** RTM のアイテムを紙に包み、変換先の無いアイテムを消す */
    static void hide(LegacyWorld world, CompoundTag tag) {
        for (String key : new ArrayList<>(tag.getAllKeys())) {
            Tag child = tag.get(key);
            if (child instanceof CompoundTag compound) {
                if (isStack(compound) && !hideStack(world, compound)) {
                    tag.remove(key);
                } else {
                    hide(world, compound);
                }
            } else if (child instanceof ListTag list) {
                hide(world, list);
            }
        }
    }

    private static void hide(LegacyWorld world, ListTag list) {
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i) instanceof CompoundTag compound) {
                if (isStack(compound) && !hideStack(world, compound)) {
                    list.remove(i);
                } else {
                    hide(world, compound);
                }
            } else if (list.get(i) instanceof ListTag inner) {
                hide(world, inner);
            }
        }
    }

    /** @return 残さないなら false */
    private static boolean hideStack(LegacyWorld world, CompoundTag stack) {
        String name = world.itemName(stack);
        if (name == null || LegacyNames.isVanilla(name) || !name.contains(":")) {
            return true;
        }
        if (LegacyNames.own(name) == null) {
            world.report.lost("item", name);
            return false;
        }
        CompoundTag tag = stack.getCompound("tag");
        CompoundTag inner = new CompoundTag();
        inner.putString("name", name);
        inner.putInt("Damage", stack.getInt("Damage"));
        inner.put("tag", tag.copy());
        CompoundTag wrapper = new CompoundTag();
        wrapper.put(CARRIER, inner);
        // 名前とエンチャントは紙に付けておけばバニラが変換する
        LegacyNames.copy(tag, wrapper, "display", "ench", "RepairCost");
        if (stack.contains("id", Tag.TAG_STRING)) {
            stack.putString("id", "minecraft:paper");
        } else {
            stack.putShort("id", (short) PAPER_ID);
        }
        stack.putShort("Damage", (short) 0);
        stack.put("tag", wrapper);
        return true;
    }

    /** 包んだアイテムを RTMU のアイテムにして戻す */
    static void restore(LegacyWorld world, CompoundTag tag) {
        for (String key : new ArrayList<>(tag.getAllKeys())) {
            Tag child = tag.get(key);
            if (child instanceof CompoundTag compound) {
                if (isCarrier(compound) && !restoreStack(world, compound)) {
                    tag.remove(key);
                } else {
                    restore(world, compound);
                }
            } else if (child instanceof ListTag list) {
                restore(world, list);
            }
        }
    }

    private static void restore(LegacyWorld world, ListTag list) {
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i) instanceof CompoundTag compound) {
                if (isCarrier(compound) && !restoreStack(world, compound)) {
                    list.remove(i);
                } else {
                    restore(world, compound);
                }
            } else if (list.get(i) instanceof ListTag inner) {
                restore(world, inner);
            }
        }
    }

    private static boolean isCarrier(CompoundTag stack) {
        return stack.getCompound("components").getCompound(CUSTOM_DATA).contains(CARRIER);
    }

    private static boolean restoreStack(LegacyWorld world, CompoundTag stack) {
        CompoundTag components = stack.getCompound("components");
        CompoundTag old = components.getCompound(CUSTOM_DATA).getCompound(CARRIER);
        components.remove(CUSTOM_DATA);
        String item = toRtmu(world, old.getString("name"), old.getInt("Damage"), old.getCompound("tag"), components);
        if (item == null) {
            world.report.lost("item", old.getString("name") + "@" + old.getInt("Damage"));
            return false;
        }
        stack.putString("id", item);
        if (components.isEmpty()) {
            stack.remove("components");
        }
        return true;
    }

    /** 古いアイテム 1 つを今の形にする。空や変換できない物は null */
    static CompoundTag convert(LegacyWorld world, CompoundTag legacy) {
        CompoundTag holder = new CompoundTag();
        CompoundTag stack = legacy.copy();
        if (!isStack(stack)) {
            return null;
        }
        holder.put("item", stack);
        hide(world, holder);
        if (!holder.contains("item")) {
            return null;
        }
        Dynamic<Tag> fixed = DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, holder.get("item")),
                world.version(), SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        holder.put("item", fixed.getValue());
        restore(world, holder);
        CompoundTag result = holder.getCompound("item");
        return result.isEmpty() || result.getString("id").equals("minecraft:air") ? null : result;
    }

    /** Slot を持つアイテムのリスト。個数が 99 を超える貨物は StackCount に残す */
    static ListTag convertList(LegacyWorld world, ListTag legacy) {
        ListTag out = new ListTag();
        for (Tag tag : legacy) {
            CompoundTag old = (CompoundTag) tag;
            int count = old.getInt("Count");
            CompoundTag single = old.copy();
            single.putByte("Count", (byte) Math.clamp(count, 1, 64));
            CompoundTag stack = convert(world, single);
            if (stack != null && count > 0) {
                stack.putByte("Slot", old.getByte("Slot"));
                stack.putInt("StackCount", count);
                out.add(stack);
            }
        }
        return out;
    }

    // ---- RTM のアイテム ----

    /** @return RTMU の登録名。変換先が無ければ null */
    private static String toRtmu(LegacyWorld world, String name, int damage, CompoundTag tag, CompoundTag components) {
        String own = LegacyNames.own(name);
        String simple = SIMPLE.get(own);
        if (simple != null) {
            if (damage > 0 && (simple.startsWith("magazine_") || simple.endsWith("rifle") || simple.equals("handgun")
                    || simple.equals("smg") || simple.equals("amr"))) {
                components.putInt("minecraft:damage", damage);
            }
            if (tag.contains("MarkerHeight")) {
                custom(components, "MarkerHeight", tag.get("MarkerHeight"));
            }
            if (simple.equals("framework") || simple.equals("scaffold") || simple.equals("stair")) {
                InstalledObjectCategory category = switch (simple) {
                    case "scaffold" -> InstalledObjectCategory.SCAFFOLD;
                    case "stair" -> InstalledObjectCategory.STAIR;
                    default -> InstalledObjectCategory.OVERHEAD_LINE_POLE;
                };
                object(category, tag, components);
            }
            return LegacyNames.RTMU + simple;
        }
        return switch (own) {
            case "installedobject" -> {
                InstalledObjectCategory category = damage >= 0 && damage < OBJECTS.length ? OBJECTS[damage] : null;
                if (category == InstalledObjectCategory.TRANSPONDER && name.contains("_")) {
                    category = InstalledObjectCategory.MECHANISM;   // 24 番は 1.12.2 では機構部品
                }
                yield category == null ? null : object(category, tag, components);
            }
            case "itemsignal" -> object(InstalledObjectCategory.SIGNAL, tag, components);
            case "itempipe" -> object(InstalledObjectCategory.PIPE, tag, components);
            case "itemrailroadsign" -> object(InstalledObjectCategory.RAILROAD_SIGN, tag, components);
            case "itemwire" -> object(InstalledObjectCategory.WIRE, tag, components);
            case "itemlinepole" -> {
                if (LegacyNames.model(tag, "").isEmpty()) {
                    String[] poles = {"LinePole01", "LinePoleFrame01", "LinePole02", "SignalPole01"};
                    tag.putString("ModelName", poles[Math.clamp(damage, 0, 3)]);
                }
                yield object(InstalledObjectCategory.OVERHEAD_LINE_POLE, tag, components);
            }
            case "itemtrain", "itemartpetrain" -> {
                ListTag formation = tag.getList("formations", Tag.TAG_COMPOUND);
                String model = LegacyNames.model(tag, "");
                if (!formation.isEmpty()) {
                    // AppleExtended の編成アイテム。RTMU はカンマ区切りで持つ
                    List<String> cars = new ArrayList<>();
                    formation.forEach(car -> cars.add(((CompoundTag) car).getString("model")));
                    model = String.join(",", cars);
                }
                select(components, model, tag);
                yield LegacyNames.RTMU + switch (damage) {
                    case 0 -> "diesel_train";
                    case 2 -> "freight_train";
                    case 3 -> "tanker_train";
                    case 127 -> "test_train";
                    default -> "train";
                };
            }
            case "itemvehicle" -> {
                select(components, LegacyNames.model(tag, ""), tag);
                yield LegacyNames.RTMU + "car";
            }
            case "itemmotorman" -> {
                if (damage == 0) {
                    yield LegacyNames.RTMU + "motorman";
                }
                CompoundTag data = new CompoundTag();
                data.putString("NpcModelId", LegacyNames.model(tag, ""));
                components.put(LegacyNames.RTMU + "cargo_data", data);
                yield LegacyNames.RTMU + "npc";
            }
            case "itemcargo" -> {
                components.putInt(LegacyNames.RTMU + "item_variant", damage);
                CompoundTag data = new CompoundTag();
                data.putString("ModelId", LegacyNames.model(tag, ""));
                data.put("State", LegacyNames.state(tag));
                data.put("Items", convertList(world, tag.getList("Items", Tag.TAG_COMPOUND)));
                components.put(LegacyNames.RTMU + "cargo_data", data);
                yield LegacyNames.RTMU + "item_cargo";
            }
            case "itemlargerail" -> {
                CompoundTag data = new CompoundTag();
                CompoundTag state = tag.getCompound("State");
                CompoundTag property = state.getString("ResourceName").isEmpty() ? tag.getCompound("Property") : state;
                if (!property.isEmpty()) {
                    data.put("Property", LegacyBlocks.railProperty(property));
                }
                for (String key : tag.getAllKeys()) {
                    if (key.startsWith("RP") || key.equals("Size") || key.equals("ShapeName")) {
                        LegacyNames.copy(tag, data, key);
                    }
                }
                components.put(CUSTOM_DATA, data);
                yield LegacyNames.RTMU + "rail";
            }
            case "itemdecoration" -> {
                components.putString(LegacyNames.RTMU + "decoration_model", tag.getString("ModelName"));
                yield LegacyNames.RTMU + "item_decoration";
            }
            case "itemmirror" -> LegacyNames.RTMU + (damage == 0 ? "mirror" : "mirror_cube");
            case "itemminiature", "miniature" -> {
                CompoundTag data = tag.copy();
                LegacyStructures.convertMiniature(world, data);
                components.put(CUSTOM_DATA, data);
                yield LegacyNames.RTMU + "miniature";
            }
            case "material" -> damage >= 0 && damage < MATERIALS.length && MATERIALS[damage] != null
                    ? LegacyNames.RTMU + "material_" + MATERIALS[damage] : null;
            case "money" -> damage >= 0 && damage <= 8 ? LegacyNames.RTMU + "money_" + damage : null;
            case "ticket", "ticketbook", "iccard" -> {
                CompoundTag data = new CompoundTag();
                data.putInt("Rides", damage);
                data.putBoolean("Entered", tag.getBoolean("Entered"));
                if (own.equals("iccard")) {
                    yield LegacyNames.RTMU + "ic_card";
                }
                components.put(CUSTOM_DATA, data);
                yield LegacyNames.RTMU + (own.equals("ticket") ? "ticket" : "ticket_book");
            }
            case "bullet" -> {
                components.putInt(LegacyNames.RTMU + "item_variant", damage);
                yield LegacyNames.RTMU + "bullet";
            }
            case "bucketliquid" -> {
                if (!tag.isEmpty()) {
                    components.put(LegacyNames.RTMU + "fluid_data", tag.copy());
                }
                yield LegacyNames.RTMU + "bucket_liquid";
            }
            case "signalconverter" -> LegacyNames.RTMU + CONVERTERS[Math.clamp(damage, 0, 4)];
            case "trainworkbench" -> LegacyNames.RTMU + (damage == 1 ? "rail_workbench" : "train_workbench");
            case "trainmodelblock" -> "appleextended:train_model_block";
            case "sounder" -> "arse:sounder";
            case "soundremover" -> "arse:sound_remover";
            case "trainplacerblock" -> "artpe:trainplacerblock";
            default -> null;
        };
    }

    private static String object(InstalledObjectCategory category, CompoundTag tag, CompoundTag components) {
        String model = LegacyNames.model(tag, "");
        if (!model.isEmpty()) {
            boolean texture = category == InstalledObjectCategory.SIGNBOARD || category == InstalledObjectCategory.RAILROAD_SIGN
                    || category == InstalledObjectCategory.FLAG;
            select(components, texture ? LegacyNames.textureId(category, model) : LegacyNames.objectId(category, model), tag);
        }
        if (tag.contains("yaw")) {
            // Ctrl + 中クリックで写した位置の微調整
            CompoundTag offset = new CompoundTag();
            LegacyNames.copy(tag, offset, "offsetX", "offsetY", "offsetZ", "roll", "pitch", "scale");
            offset.putFloat(LegacyBlocks.turnsByYaw(category) ? "rotation" : "yaw", tag.getFloat("yaw"));
            custom(components, "RtmOffset", offset);
        }
        return LegacyNames.RTMU + OBJECT_ITEMS.getOrDefault(category, category.name().toLowerCase(java.util.Locale.ROOT));
    }

    /** LegacyItemStackBridge が読む場所へモデルと State を入れる */
    private static void select(CompoundTag components, String model, CompoundTag tag) {
        if (model.isEmpty()) {
            return;
        }
        components.putString(LegacyNames.RTMU + "selected_model_id", model);
        custom(components, "ModelName", StringTag.valueOf(model));
        CompoundTag state = tag.getCompound("State");
        if (!state.isEmpty()) {
            custom(components, "State", state.copy());
        }
    }

    private static void custom(CompoundTag components, String key, Tag value) {
        CompoundTag data = components.getCompound(CUSTOM_DATA);
        data.put(key, value);
        components.put(CUSTOM_DATA, data);
    }
}
