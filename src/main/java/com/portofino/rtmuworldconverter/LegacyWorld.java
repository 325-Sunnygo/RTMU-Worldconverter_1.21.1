package com.portofino.rtmuworldconverter;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 開いているワールドの古いデータの読み方。
 * ワールドは複製しない。ブロックとアイテムの番号表は level.dat にあるが、1.21 の保存では書かれず消えるので、
 * 保存のたびに同じ level.dat の中へ書き戻す。
 */
public final class LegacyWorld {
    /** これより古いデータは番号でブロックを持つ (1.13 の平坦化より前) */
    public static final int FLATTENED_VERSION = 1451;
    private static final String FOLDER = "rtmu_worldconverter";
    /** level.dat の中の置き場所 */
    private static final String KEY = "RTMUWorldconverter";

    private static volatile LegacyWorld current;

    private final Map<Integer, String> blocks = new HashMap<>();
    private final Map<Integer, String> items = new HashMap<>();
    /** 1.12.2 の列車は編成の両数を持たないので、別ファイルから補う */
    private final Map<Long, Integer> formationSizes = new HashMap<>();
    /** プレイヤーが乗ったまま保存された車両。プレイヤーのデータにしか残っていない */
    private final ListTag riddenVehicles = new ListTag();
    private final Path path;
    private final CompoundTag data;
    private int version;
    final BlockMapping mapping;
    final ConversionReport report;

    private LegacyWorld(Path world, CompoundTag data) throws IOException {
        this.path = world;
        this.data = data;
        Path folder = Files.createDirectories(world.resolve(FOLDER));
        this.report = new ConversionReport(folder.resolve("report.txt"));
        this.mapping = BlockMapping.load(folder.resolve("block_mapping.txt"));
    }

    /** 変換の対象でないワールドでは null */
    public static LegacyWorld current() {
        return current;
    }

    /** ワールドを開くたびに呼ぶ */
    public static void open(Path world) {
        current = null;
        try {
            current = load(world);
        } catch (IOException | RuntimeException e) {
            WorldConverterMod.LOGGER.error("[RTMU Worldconverter] 古いワールドの情報を読めませんでした", e);
        }
    }

    /** level.dat を書く直前に呼ぶ。まだ開いていない場所のチャンクを後で読めるように、番号表を残す */
    public static void keep(Path world, CompoundTag level) {
        LegacyWorld legacy = current;
        if (legacy != null && legacy.path.equals(world)) {
            level.put(KEY, legacy.data);
        }
    }

    private static LegacyWorld load(Path world) throws IOException {
        CompoundTag data = find(world, "level.dat");
        if (data == null) {
            data = find(world, "level.dat_old");
        }
        if (data == null) {
            return null;
        }
        LegacyWorld result = new LegacyWorld(world, data);
        result.apply();
        WorldConverterMod.LOGGER.info("[RTMU Worldconverter] 古いワールドを検出しました (ブロック {} 種類)", result.blocks.size());
        return result;
    }

    private static CompoundTag find(Path world, String file) {
        CompoundTag level = read(world.resolve(file));
        if (level.contains(KEY, Tag.TAG_COMPOUND)) {
            return level.getCompound(KEY);
        }
        return hasIds(level) ? collect(world, level) : null;
    }

    private static CompoundTag read(Path file) {
        if (!Files.isRegularFile(file)) {
            return new CompoundTag();
        }
        try {
            return NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        } catch (IOException | RuntimeException e) {
            WorldConverterMod.LOGGER.warn("[RTMU Worldconverter] {} を読めませんでした", file.getFileName());
            return new CompoundTag();
        }
    }

    private static CompoundTag fml(CompoundTag level) {
        return level.getCompound("FML");
    }

    private static boolean hasIds(CompoundTag level) {
        CompoundTag fml = fml(level);
        return fml.contains("ItemData", Tag.TAG_LIST)
                || fml.getCompound("Registries").contains("minecraft:blocks", Tag.TAG_COMPOUND);
    }

    private static CompoundTag collect(Path world, CompoundTag level) {
        CompoundTag out = new CompoundTag();
        CompoundTag blocks = new CompoundTag();
        CompoundTag items = new CompoundTag();
        CompoundTag fml = fml(level);
        if (fml.contains("ItemData", Tag.TAG_LIST)) {
            // 1.7.10: 名前の先頭 1 文字が種類
            for (Tag tag : fml.getList("ItemData", Tag.TAG_COMPOUND)) {
                CompoundTag entry = (CompoundTag) tag;
                String key = entry.getString("K");
                if (key.isEmpty()) {
                    continue;
                }
                (key.charAt(0) == '\u0001' ? blocks : items).putInt(key.substring(1), entry.getInt("V"));
            }
        } else {
            readRegistry(fml.getCompound("Registries").getCompound("minecraft:blocks"), blocks);
            readRegistry(fml.getCompound("Registries").getCompound("minecraft:items"), items);
        }
        // 1.7.10 には DataVersion が無い
        out.putInt("Version", fml.contains("ItemData", Tag.TAG_LIST) ? -1 : 1343);
        out.put("Blocks", blocks);
        out.put("Items", items);
        out.put("Formations", read(world.resolve("data").resolve("rtm_formations.dat"))
                .getCompound("data").getList("Formations", Tag.TAG_COMPOUND));
        out.put("Ridden", collectRidden(world, level));
        return out;
    }

    private static void readRegistry(CompoundTag registry, CompoundTag out) {
        for (Tag tag : registry.getList("ids", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) tag;
            out.putInt(entry.getString("K"), entry.getInt("V"));
        }
    }

    /** 運転中に保存すると、列車はチャンクではなくプレイヤーのデータに入る */
    private static ListTag collectRidden(Path world, CompoundTag level) {
        ListTag out = new ListTag();
        List<String> seen = new ArrayList<>();
        List<CompoundTag> players = new ArrayList<>();
        // シングルプレイでは level.dat の方が playerdata より新しい
        players.add(level.getCompound("Data").getCompound("Player"));
        Path folder = world.resolve("playerdata");
        if (Files.isDirectory(folder)) {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.dat")) {
                files.forEach(file -> players.add(read(file)));
            } catch (IOException e) {
                WorldConverterMod.LOGGER.warn("[RTMU Worldconverter] playerdata を読めませんでした", e);
            }
        }
        for (CompoundTag player : players) {
            CompoundTag vehicle = player.contains("Riding", Tag.TAG_COMPOUND)
                    ? player.getCompound("Riding")
                    : player.getCompound("RootVehicle").getCompound("Entity");
            String id = vehicle.getLong("UUIDMost") + ":" + vehicle.getLong("UUIDLeast");
            if (LegacyEntities.isConvertible(vehicle) && !seen.contains(id)) {
                seen.add(id);
                CompoundTag entry = new CompoundTag();
                entry.putInt("Dimension", player.getInt("Dimension"));
                entry.put("Entity", vehicle.copy());
                out.add(entry);
            }
        }
        return out;
    }

    private void apply() {
        CompoundTag data = this.data;
        this.version = data.getInt("Version");
        CompoundTag b = data.getCompound("Blocks");
        b.getAllKeys().forEach(name -> this.blocks.put(b.getInt(name), name));
        CompoundTag i = data.getCompound("Items");
        i.getAllKeys().forEach(name -> this.items.put(i.getInt(name), name));
        for (Tag tag : data.getList("Formations", Tag.TAG_COMPOUND)) {
            CompoundTag formation = (CompoundTag) tag;
            this.formationSizes.put(formation.getLong("FormationId"), formation.getInt("Size"));
        }
        this.riddenVehicles.addAll(data.getList("Ridden", Tag.TAG_COMPOUND));
    }

    /** 番号表に無ければ null */
    String blockName(int id) {
        return this.blocks.get(id);
    }

    /** アイテムの登録名。1.7.10 は番号、1.12.2 は名前で保存されている */
    String itemName(CompoundTag stack) {
        if (stack.contains("id", Tag.TAG_STRING)) {
            return stack.getString("id");
        }
        int id = stack.getInt("id");
        String name = this.items.get(id);
        return name != null ? name : this.blocks.get(id);
    }

    /** バニラの変換に渡す、元の DataVersion */
    int version() {
        return this.version;
    }

    int formationSize(long id) {
        return this.formationSizes.getOrDefault(id, 0);
    }

    /** このチャンクにいた、プレイヤーが乗ったままの車両 */
    List<CompoundTag> riddenIn(String dimension, int chunkX, int chunkZ) {
        List<CompoundTag> out = new ArrayList<>();
        for (Tag tag : this.riddenVehicles) {
            CompoundTag entry = (CompoundTag) tag;
            CompoundTag entity = entry.getCompound("Entity");
            ListTag pos = entity.getList("Pos", Tag.TAG_DOUBLE);
            if (dimensionName(entry.getInt("Dimension")).equals(dimension)
                    && (int) Math.floor(pos.getDouble(0)) >> 4 == chunkX
                    && (int) Math.floor(pos.getDouble(2)) >> 4 == chunkZ) {
                out.add(entity.copy());
            }
        }
        return out;
    }

    private static String dimensionName(int id) {
        return switch (id) {
            case 0 -> "minecraft:overworld";
            case -1 -> "minecraft:the_nether";
            case 1 -> "minecraft:the_end";
            default -> "";
        };
    }
}
