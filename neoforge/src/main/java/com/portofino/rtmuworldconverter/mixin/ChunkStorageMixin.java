package com.portofino.rtmuworldconverter.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.serialization.MapCodec;
import com.portofino.rtmuworldconverter.LegacyChunk;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.storage.ChunkStorage;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.spongepowered.asm.mixin.Mixin;

import java.util.Optional;
import java.util.function.Supplier;

/** バニラの変換は知らないブロックを空気にするので、先に抜き出して後で戻す。 */
@Mixin(ChunkStorage.class)
public abstract class ChunkStorageMixin {
    @WrapMethod(method = "upgradeChunkTag")
    private CompoundTag rtmuwc$convert(ResourceKey<Level> dimension, Supplier<DimensionDataStorage> storage, CompoundTag tag,
                                       Optional<ResourceKey<MapCodec<? extends ChunkGenerator>>> generator,
                                       Operation<CompoundTag> original) {
        LegacyChunk legacy = LegacyChunk.extract(dimension, tag);
        CompoundTag upgraded = original.call(dimension, storage, legacy == null ? tag : legacy.vanillaPart(), generator);
        return legacy == null ? upgraded : legacy.insertInto(upgraded);
    }
}
