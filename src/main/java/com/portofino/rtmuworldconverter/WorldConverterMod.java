package com.portofino.rtmuworldconverter;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

/** NeoForge の入口。変換はすべて mixin から呼ばれる。 */
@Mod(WorldConverterMod.MODID)
public final class WorldConverterMod {
    public static final String MODID = "rtmu_worldconverter";
    static final Logger LOGGER = LogUtils.getLogger();
}
