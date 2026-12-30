package com.portofino.rtmuworldconverter.mixin;

import com.portofino.rtmuworldconverter.LegacyWorld;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** level.dat から古い番号表を読み、1.21 の形で保存する時も中に残す。 */
@Mixin(LevelStorageSource.LevelStorageAccess.class)
public abstract class LevelStorageAccessMixin {
    @Shadow
    @Final
    LevelStorageSource.LevelDirectory levelDirectory;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void rtmuwc$open(CallbackInfo ci) {
        LegacyWorld.open(this.levelDirectory.path());
    }

    @Inject(method = "saveLevelData", at = @At("HEAD"))
    private void rtmuwc$keepIds(CompoundTag tag, CallbackInfo ci) {
        LegacyWorld.keep(this.levelDirectory.path(), tag);
    }
}
