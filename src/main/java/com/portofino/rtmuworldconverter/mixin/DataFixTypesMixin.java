package com.portofino.rtmuworldconverter.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.datafixers.DataFixer;
import com.mojang.serialization.Dynamic;
import com.portofino.rtmuworldconverter.LegacyPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import org.spongepowered.asm.mixin.Mixin;

/** プレイヤーの持ち物。level.dat と playerdata のどちらもここを通る。 */
@Mixin(DataFixTypes.class)
public abstract class DataFixTypesMixin {
    @WrapMethod(method = "update(Lcom/mojang/datafixers/DataFixer;Lcom/mojang/serialization/Dynamic;II)Lcom/mojang/serialization/Dynamic;")
    private <T> Dynamic<T> rtmuwc$convertPlayer(DataFixer fixer, Dynamic<T> data, int from, int to, Operation<Dynamic<T>> original) {
        if ((Object) this != DataFixTypes.PLAYER || !LegacyPlayer.isLegacy(from)) {
            return original.call(fixer, data, from, to);
        }
        return LegacyPlayer.after(original.call(fixer, LegacyPlayer.before(data), from, to));
    }
}
