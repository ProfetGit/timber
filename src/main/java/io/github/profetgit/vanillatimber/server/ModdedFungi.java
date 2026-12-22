package io.github.profetgit.vanillatimber.server;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Huge nether fungi from other mods (config {@code modded_fungi}), told by their block names because no common tag marks
 * them: a stem in {@code #minecraft:logs} whose wood has no leaves block, under a hat of wart blocks, caps or shroomlights.
 */
final class ModdedFungi {
    private ModdedFungi() {}

    static final TreeType TYPE = new TreeType(BlockTags.LOGS, Optional.of(tag("fungus_crowns")), TreeType.Rule.CONNECTED,
        Optional.of(tag("fungus_decor")), 1);
    private static final String[] HAT = {"wart", "shroomlight", "_cap", "_hat", "flesh"};
    private static final Map<Block, Boolean> STEMS = new ConcurrentHashMap<>(), CROWNS = new ConcurrentHashMap<>();

    private static TagKey<Block> tag(String path) {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("timber", path));
    }

    static boolean stem(BlockState s) {
        return s.is(BlockTags.LOGS) && STEMS.computeIfAbsent(s.getBlock(), ModdedFungi::stemName);
    }

    static boolean crown(BlockState s) {
        return !s.isAir() && !s.is(BlockTags.LOGS) && CROWNS.computeIfAbsent(s.getBlock(), ModdedFungi::crownName);
    }

    private static boolean stemName(Block b) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(b);
        String path = id.getPath();
        if (id.getNamespace().equals("minecraft")) return false;
        boolean named = path.contains("fung") || path.contains("mushroom") || path.contains("wart");
        if (!named && !path.endsWith("_stem") && !path.endsWith("_hyphae")) return false;
        String wood = path.replaceFirst("^stripped_", "").replaceFirst("_(stem|hyphae|log|wood)$", "");
        return !BuiltInRegistries.BLOCK.containsKey(Identifier.fromNamespaceAndPath(id.getNamespace(), wood + "_leaves"));
    }

    private static boolean crownName(Block b) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(b);
        if (id.getNamespace().equals("minecraft")) return false;
        String path = id.getPath();
        if (path.endsWith("_stairs") || path.endsWith("_slab") || path.endsWith("_wall")) return false;
        for (String h : HAT) if (path.contains(h)) return true;
        return false;
    }
}
