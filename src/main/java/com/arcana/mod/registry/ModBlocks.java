package com.arcana.mod.registry;

import com.arcana.mod.Arcanamod;
import com.arcana.mod.block.TableBlock;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

// Registers the mod's blocks. Their block items are registered in Arcanamod.
public final class ModBlocks {

    //> BLOCKS
    // Every block of the mod.

    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(Arcanamod.MODID);

    public static final DeferredBlock<TableBlock> ARCANA_TABLE =
            BLOCKS.registerBlock(
                    "arcana_table",
                    TableBlock::new,
                    properties -> properties.mapColor(MapColor.STONE).strength(2.0F)
            );

    private ModBlocks() {}
}
