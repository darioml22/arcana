package com.arcana.mod.registry;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.world.level.block.Block;

// Blocks that count for the Arcana table's environment scan (see TableBlockEntity). Decorations
// add arcane capacity and relics unlock features by id. No block is registered yet.
public final class TableRegistry {

    //> TYPES
    // What a registered block is and what it contributes.

    public enum Type {
        DECORATION,
        RELIC
    }

    // capacityValue is only used by decorations and relicId only by relics.
    public record TableInfo(Type type, int capacityValue, String relicId) {}


    //> REGISTRY
    // Block lookup used by the scan.

    private static final Map<Block, TableInfo> BLOCKS = new HashMap<>();

    public static void registerDecorBlock(Block block, int value) {
        BLOCKS.put(block, new TableInfo(Type.DECORATION, value, null));
    }

    public static void registerRelic(Block block, String relicId) {
        BLOCKS.put(block, new TableInfo(Type.RELIC, 0, relicId));
    }

    // The block's entry, or null if it does not count for the table.
    public static TableInfo get(Block block) {
        return BLOCKS.get(block);
    }

    private TableRegistry() {}
}
