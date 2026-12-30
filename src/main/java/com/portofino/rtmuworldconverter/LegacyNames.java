package com.portofino.rtmuworldconverter;

import com.portofino.realtrainmodunofficial.installedobject.InstalledObjectCategory;
import com.portofino.realtrainmodunofficial.installedobject.InstalledObjectDefinition;
import com.portofino.realtrainmodunofficial.installedobject.InstalledObjectRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.Locale;
import java.util.Set;

/** 登録名とモデル名の読み替え。版ごとの書き方の違い (RTM:rtm:LRBase / RTM:LRBase / rtm:large_rail_base) をここで吸収する。 */
final class LegacyNames {
    static final String RTMU = "realtrainmodunofficial:";
    private static final Set<String> OWN_MODS = Set.of("rtm", "mcte", "arse", "artpe", "appleextended", "applelib");

    private LegacyNames() {
    }

    /** RTM 系の名前なら、小文字で _ の無い形。他の mod なら null */
    static String own(String name) {
        int split = name.indexOf(':');
        if (split < 0 || !OWN_MODS.contains(name.substring(0, split).toLowerCase(Locale.ROOT))) {
            return null;
        }
        String path = name.substring(split + 1).toLowerCase(Locale.ROOT);
        return (path.startsWith("rtm:") ? path.substring(4) : path).replace("_", "");
    }

    static boolean isVanilla(String name) {
        return name.startsWith("minecraft:");
    }

    /** モデル名は State.ResourceName (1.12.2)、ModelName (1.7.10)、modelName (信号機) のどれか */
    static String model(CompoundTag tag, String fallback) {
        String name = tag.getCompound("State").getString("ResourceName");
        for (String key : new String[]{"trainName", "ModelName", "modelName", "name"}) {
            if (name.isEmpty()) {
                name = tag.getString(key);
            }
        }
        return name.isEmpty() ? fallback : name;
    }

    /** パック名は元のデータに無い。RTMU は種類と名前が合えばパックを問わず探す */
    static String objectId(InstalledObjectCategory category, String model) {
        InstalledObjectDefinition definition = InstalledObjectRegistry.getByBareName(model, category);
        return definition != null && definition.getCategory() == category
                ? definition.getId() : category.name().toLowerCase(Locale.ROOT) + ":legacy:" + model;
    }

    /** 看板・標識・旗は、モデルの名前ではなくテクスチャのパスで保存されている */
    static String textureId(InstalledObjectCategory category, String texture) {
        String wanted = texture.toLowerCase(Locale.ROOT);
        String leaf = wanted.substring(wanted.lastIndexOf('/') + 1);
        String sameLeaf = null;
        for (InstalledObjectDefinition definition : InstalledObjectRegistry.getByCategory(category)) {
            String own = definition.getButtonTexture().toLowerCase(Locale.ROOT);
            if (own.equals(wanted) || own.endsWith("/" + wanted) || wanted.endsWith("/" + own)) {
                return definition.getId();
            }
            if (sameLeaf == null && own.substring(own.lastIndexOf('/') + 1).equals(leaf)) {
                sameLeaf = definition.getId();
            }
        }
        String name = texture.substring(texture.lastIndexOf('/') + 1).replaceFirst("\\.(png|json)$", "");
        return sameLeaf != null ? sameLeaf : objectId(category, name);
    }

    /** 本家の State を RTMU の ResourceState が読む形にする */
    static CompoundTag state(CompoundTag tag) {
        CompoundTag old = tag.getCompound("State");
        CompoundTag state = new CompoundTag();
        state.put("DataMap", old.getCompound("DataMap").copy());
        state.putInt("Color", old.contains("Color", Tag.TAG_ANY_NUMERIC) ? old.getInt("Color") : 0xFFFFFF);
        String name = old.getString("Name");
        if (!name.isEmpty() && !name.equals("no_name")) {
            state.putString("CustomName", name);
        }
        return state;
    }

    static void copy(CompoundTag from, CompoundTag to, String... keys) {
        for (String key : keys) {
            Tag value = from.get(key);
            if (value != null) {
                to.put(key, value.copy());
            }
        }
    }
}
