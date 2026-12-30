package com.portofino.rtmuworldconverter;

import com.mojang.serialization.Dynamic;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/** ミニチュアや移動機械の中に入っているブロックのかたまり (NGTObject)。 */
final class LegacyStructures {
    private record Cell(String name, int meta, CompoundTag tag) {
    }

    private LegacyStructures() {
    }

    /** ミニチュアのタグをその場で書き換える */
    static void convertMiniature(LegacyWorld world, CompoundTag miniature) {
        if (miniature.contains("BlocksData", Tag.TAG_COMPOUND)) {
            miniature.put("BlocksData", convertNgto(world, miniature.getCompound("BlocksData")));
        }
    }

    static CompoundTag convertNgto(LegacyWorld world, CompoundTag compressed) {
        CompoundTag data = decompress(compressed);
        int[] ids = cellIds(data);
        CompoundTag out = new CompoundTag();
        LegacyNames.copy(data, out, "ObjId", "SizeX", "SizeY", "SizeZ", "OrigX", "OrigY", "OrigZ");
        Map<Integer, Cell> palette = new HashMap<>();
        for (Tag tag : data.getList("IdList", Tag.TAG_COMPOUND)) {
            CompoundTag set = ((CompoundTag) tag).getCompound("Set");
            palette.put(((CompoundTag) tag).getInt("Id"),
                    new Cell(set.getString("Block"), set.getInt("Meta"), set.getCompound("TagData")));
        }
        CompoundTag tags = data.getCompound("NBTs");
        int sizeZ = Math.max(data.getInt("SizeZ"), 1);
        int plane = Math.max(data.getInt("SizeY"), 1) * sizeZ;
        ListTag blocks = new ListTag();
        for (int i = 0; i < ids.length; i++) {
            Cell cell = palette.get(ids[i]);
            if (cell == null || cell.name().isEmpty() || cell.name().endsWith(":air")) {
                continue;
            }
            String key = String.valueOf(i);
            CompoundTag tile = tags.contains(key) ? tags.getCompound(key) : cell.tag();
            LegacyBlocks.Converted converted = LegacyBlocks.convert(world, cell.name(), cell.meta(), tile);
            if (converted == null) {
                world.report.lost("block", cell.name());
                continue;
            }
            if (converted.state().isAir()) {
                continue;
            }
            CompoundTag block = new CompoundTag();
            block.putInt("X", i / plane);
            block.putInt("Y", i % plane / sizeZ);
            block.putInt("Z", i % plane % sizeZ);
            block.put("State", NbtUtils.writeBlockState(converted.state()));
            CompoundTag entity = converted.blockEntity();
            if (entity == null && !tile.isEmpty()) {
                entity = vanillaTile(world, tile);
            }
            if (entity != null) {
                block.put("NBT", entity);
            }
            blocks.add(block);
        }
        out.put("BlocksData", blocks);
        return out;
    }

    private static CompoundTag vanillaTile(LegacyWorld world, CompoundTag tile) {
        CompoundTag copy = tile.copy();
        LegacyItems.hide(world, copy);
        Dynamic<Tag> fixed = DataFixers.getDataFixer().update(References.BLOCK_ENTITY, new Dynamic<>(NbtOps.INSTANCE, copy),
                world.version(), SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        CompoundTag result = (CompoundTag) fixed.getValue();
        LegacyItems.restore(world, result);
        return result;
    }

    private static int[] cellIds(CompoundTag data) {
        if (data.contains("IData", Tag.TAG_INT_ARRAY)) {
            return data.getIntArray("IData");
        }
        if (data.contains("Blocks", Tag.TAG_INT_ARRAY)) {
            return data.getIntArray("Blocks");
        }
        byte[] bytes = data.getByteArray("BData");
        int[] ids = new int[bytes.length];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = bytes[i] + 128;
        }
        return ids;
    }

    private static CompoundTag decompress(CompoundTag tag) {
        if (!tag.contains("ByteData", Tag.TAG_BYTE_ARRAY)) {
            return tag;
        }
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(tag.getByteArray("ByteData"))))) {
            return NbtIo.read(in, NbtAccounter.unlimitedHeap());
        } catch (IOException e) {
            WorldConverterMod.LOGGER.warn("[RTMU Worldconverter] ミニチュアの中身を読めませんでした", e);
            return tag;
        }
    }
}
