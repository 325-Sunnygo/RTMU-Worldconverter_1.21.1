package com.portofino.rtmuworldconverter;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** RTM 以外の mod のブロックを何に置き換えるか。利用者がワールドごとに書ける。 */
final class BlockMapping {
    private static final List<String> TEMPLATE = List.of(
            "# RTM 以外の mod のブロックの置き換え先を書くファイルです。書かれていない物は空気になります。",
            "# 名前は report.txt に出ている物を使います。最初に開く前に書いてください (変換済みの場所には効きません)。",
            "# Replacements for blocks of other mods. Blocks not listed here become air.",
            "#",
            "# examplemod:concrete = minecraft:light_gray_concrete",
            "# examplemod:slab@8 = minecraft:stone_slab[type=top]    (@ の後ろはメタデータ / metadata)");

    private final Map<String, BlockState> states = new HashMap<>();

    static BlockMapping load(Path file) {
        BlockMapping mapping = new BlockMapping();
        try {
            if (!Files.exists(file)) {
                Files.write(file, TEMPLATE);
                return mapping;
            }
            for (String line : Files.readAllLines(file)) {
                int split = line.indexOf('=');
                if (split > 0 && !line.startsWith("#")) {
                    mapping.put(line.substring(0, split).trim(), line.substring(split + 1).trim());
                }
            }
        } catch (IOException e) {
            WorldConverterMod.LOGGER.warn("[RTMU Worldconverter] block_mapping.txt を読めませんでした", e);
        }
        return mapping;
    }

    private void put(String name, String state) {
        try {
            this.states.put(name, BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), state, false).blockState());
        } catch (CommandSyntaxException e) {
            WorldConverterMod.LOGGER.warn("[RTMU Worldconverter] block_mapping.txt: {} は使えません", state);
        }
    }

    BlockState get(String name, int meta) {
        BlockState state = this.states.get(name + "@" + meta);
        return state != null ? state : this.states.get(name);
    }
}
