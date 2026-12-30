package com.portofino.rtmuworldconverter;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.storage.ChunkStorage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 古いチャンク 1 つ。mod のブロックとエンティティを抜き出し、残りをバニラの変換に渡し、終わったら RTMU の形で戻す。
 * 1.7.10 の mod は 256 未満の番号も使うので、残しておくと今のバニラの別のブロックに化ける。
 */
public final class LegacyChunk {
    private static final int CELLS = 4096;

    private record Cell(int index, BlockState state) {
    }

    private final LegacyWorld world;
    private final CompoundTag vanilla;
    /** 16 ブロックごとの高さ → 戻すブロック */
    private final Map<Integer, List<Cell>> sections = new HashMap<>();
    private final ListTag blockEntities = new ListTag();
    private final ListTag entities = new ListTag();

    private LegacyChunk(LegacyWorld world, CompoundTag vanilla) {
        this.world = world;
        this.vanilla = vanilla;
    }

    /** 変換の要らないチャンクなら null */
    public static LegacyChunk extract(ResourceKey<Level> dimension, CompoundTag tag) {
        LegacyWorld world = LegacyWorld.current();
        if (world == null || ChunkStorage.getVersion(tag) >= LegacyWorld.FLATTENED_VERSION || !tag.contains("Level", Tag.TAG_COMPOUND)) {
            return null;
        }
        LegacyChunk chunk = new LegacyChunk(world, tag.copy());
        chunk.extract(dimension.location().toString());
        return chunk;
    }

    public CompoundTag vanillaPart() {
        return this.vanilla;
    }

    // ---- 前 ----

    private void extract(String dimension) {
        CompoundTag level = this.vanilla.getCompound("Level");
        int baseX = level.getInt("xPos") << 4;
        int baseZ = level.getInt("zPos") << 4;
        Map<Long, CompoundTag> tiles = new HashMap<>();
        ListTag keptTiles = new ListTag();
        for (Tag tag : level.getList("TileEntities", Tag.TAG_COMPOUND)) {
            CompoundTag tile = (CompoundTag) tag;
            tiles.put(key(tile.getInt("x"), tile.getInt("y"), tile.getInt("z")), tile);
        }
        for (Tag tag : level.getList("Sections", Tag.TAG_COMPOUND)) {
            this.extractSection((CompoundTag) tag, baseX, baseZ, tiles);
        }
        for (CompoundTag tile : tiles.values()) {
            LegacyItems.hide(this.world, tile);
            keptTiles.add(tile);
        }
        level.put("TileEntities", keptTiles);

        ListTag keptEntities = new ListTag();
        for (Tag tag : level.getList("Entities", Tag.TAG_COMPOUND)) {
            LegacyEntities.split(this.world, (CompoundTag) tag, keptEntities, this.entities);
        }
        for (CompoundTag vehicle : this.world.riddenIn(dimension, baseX >> 4, baseZ >> 4)) {
            LegacyEntities.split(this.world, vehicle, keptEntities, this.entities);
        }
        level.put("Entities", keptEntities);
    }

    private void extractSection(CompoundTag section, int baseX, int baseZ, Map<Long, CompoundTag> tiles) {
        byte[] blocks = section.getByteArray("Blocks");
        byte[] data = section.getByteArray("Data");
        byte[] add = section.getByteArray("Add");
        if (blocks.length != CELLS || data.length != CELLS / 2) {
            return;
        }
        int sectionY = section.getByte("Y");
        for (int i = 0; i < CELLS; i++) {
            int id = blocks[i] & 255 | (add.length == CELLS / 2 ? nibble(add, i) << 8 : 0);
            if (id == 0) {
                continue;
            }
            String name = this.world.blockName(id);
            if (name == null && id < 256 || name != null && LegacyNames.isVanilla(name)) {
                continue;
            }
            int meta = nibble(data, i);
            blocks[i] = 0;
            clear(data, i);
            if (add.length == CELLS / 2) {
                clear(add, i);
            }
            int x = baseX + (i & 15);
            int y = (sectionY << 4) + (i >> 8);
            int z = baseZ + (i >> 4 & 15);
            CompoundTag tile = tiles.remove(key(x, y, z));
            LegacyBlocks.Converted converted = name == null ? null
                    : LegacyBlocks.convert(this.world, name, meta, tile == null ? new CompoundTag() : tile);
            if (converted == null) {
                this.world.report.lost("block", name == null ? "#" + id : name);
                continue;
            }
            this.sections.computeIfAbsent(sectionY, k -> new ArrayList<>()).add(new Cell(i, converted.state()));
            if (converted.blockEntity() != null) {
                CompoundTag entity = converted.blockEntity();
                entity.putInt("x", x);
                entity.putInt("y", y);
                entity.putInt("z", z);
                this.blockEntities.add(entity);
            }
        }
    }

    private static long key(int x, int y, int z) {
        return (long) (x & 15) << 40 | (long) (z & 15) << 32 | y & 0xFFFFFFFFL;
    }

    private static int nibble(byte[] array, int index) {
        return array[index >> 1] >> ((index & 1) << 2) & 15;
    }

    private static void clear(byte[] array, int index) {
        array[index >> 1] &= (byte) ((index & 1) == 0 ? 0xF0 : 0x0F);
    }

    // ---- 後 ----

    public CompoundTag insertInto(CompoundTag chunk) {
        LegacyItems.restore(this.world, chunk);
        if (!this.sections.isEmpty()) {
            ListTag list = chunk.getList("sections", Tag.TAG_COMPOUND);
            this.sections.forEach((y, cells) -> insertCells(section(list, y), cells));
            chunk.put("sections", list);
            // 高さの表は戻したブロックを知らないので、読み込み時に作り直させる
            chunk.remove("Heightmaps");
        }
        append(chunk, "block_entities", this.blockEntities);
        append(chunk, "entities", this.entities);
        LegacyEntities.seat(chunk.getList("entities", Tag.TAG_COMPOUND));
        return chunk;
    }

    private static void append(CompoundTag chunk, String key, ListTag values) {
        if (!values.isEmpty()) {
            ListTag list = chunk.getList(key, Tag.TAG_COMPOUND);
            list.addAll(values);
            chunk.put(key, list);
        }
    }

    private static CompoundTag section(ListTag sections, int y) {
        for (Tag tag : sections) {
            if (((CompoundTag) tag).getByte("Y") == y) {
                return (CompoundTag) tag;
            }
        }
        CompoundTag section = new CompoundTag();
        section.putByte("Y", (byte) y);
        sections.add(section);
        return section;
    }

    private static void insertCells(CompoundTag section, List<Cell> cells) {
        CompoundTag states = section.getCompound("block_states");
        ListTag palette = states.getList("palette", Tag.TAG_COMPOUND);
        int[] values = new int[CELLS];
        if (palette.isEmpty()) {
            CompoundTag air = new CompoundTag();
            air.putString("Name", "minecraft:air");
            palette.add(air);
        } else if (palette.size() > 1) {
            new SimpleBitStorage(bits(palette.size()), CELLS, states.getLongArray("data")).unpack(values);
        }
        Map<BlockState, Integer> added = new HashMap<>();
        for (Cell cell : cells) {
            values[cell.index()] = added.computeIfAbsent(cell.state(), state -> {
                palette.add(NbtUtils.writeBlockState(state));
                return palette.size() - 1;
            });
        }
        states.put("palette", palette);
        states.putLongArray("data", new SimpleBitStorage(bits(palette.size()), CELLS, values).getRaw());
        section.put("block_states", states);
    }

    private static int bits(int paletteSize) {
        return Math.max(4, Mth.ceillog2(paletteSize));
    }
}
