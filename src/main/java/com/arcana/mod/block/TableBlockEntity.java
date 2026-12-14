package com.arcana.mod.block;

import com.arcana.mod.registry.ModBlockEntities;
import com.arcana.mod.registry.TableRegistry;

import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import java.util.HashSet;
import java.util.Collections;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

// Block entity of the Arcana table. Once per second it scans a sphere around the table and looks
// every block up in TableRegistry: decorations add arcane capacity and relics unlock features.
// The results are kept in memory only (not saved) and recomputed by the next scan.
public class TableBlockEntity extends BlockEntity {

    //> STATE
    // Scan settings and the results of the last scan.

    // Radius in blocks of the sphere scanned around the table.
    private static final int SCAN_RADIUS = 5;
    // Ticks between two scans (20 ticks = 1 second).
    private static final int SCAN_INTERVAL = 20;

    private int arcaneCapacity = 0;
    private Map<Block, Integer> nearbyBlocks = new HashMap<>();
    private Set<String> unlockedFeatures = new HashSet<>();
    private int tickCounter = 0;

    public TableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ARCANA_TABLE.get(), pos, state);
    }


    //> ENVIRONMENT SCAN
    // Recomputes capacity, block counts and unlocked features. Server only.

    // Scans every block within SCAN_RADIUS (a sphere, about 515 blocks) and replaces the
    // previous results.
    public void refreshEnvironment() {

        if (level == null || level.isClientSide()) {
            return;
        }

        int capacity = 0;

        Map<Block, Integer> countedBlocks = new HashMap<>();
        Set<String> unlocked = new HashSet<>();

        for (int x = -SCAN_RADIUS; x <= SCAN_RADIUS; x++) {
            for (int y = -SCAN_RADIUS; y <= SCAN_RADIUS; y++) {
                for (int z = -SCAN_RADIUS; z <= SCAN_RADIUS; z++) {

                    if (x * x + y * y + z * z > SCAN_RADIUS * SCAN_RADIUS) {
                        continue;
                    }

                    BlockPos checkPos = worldPosition.offset(x, y, z);
                    Block block = level.getBlockState(checkPos).getBlock();

                    TableRegistry.TableInfo info = TableRegistry.get(block);

                    if (info == null) {
                        continue;
                    }

                    switch (info.type()) {

                        case DECORATION -> {
                            countedBlocks.merge(block, 1, Integer::sum);
                            capacity += info.capacityValue();
                        }

                        case RELIC -> {
                            unlocked.add(info.relicId());
                        }
                    }
                }
            }
        }

        this.arcaneCapacity = capacity;
        this.nearbyBlocks = countedBlocks;
        this.unlockedFeatures = unlocked;

        setChanged();
    }

    // Ticker registered by TableBlock: runs a scan every SCAN_INTERVAL ticks.
    public static void serverTick(
            Level level,
            BlockPos pos,
            BlockState state,
            TableBlockEntity blockEntity
    ) {
        blockEntity.tickCounter++;

        if (blockEntity.tickCounter >= SCAN_INTERVAL) {
            blockEntity.tickCounter = 0;
            blockEntity.refreshEnvironment();
        }
    }


    //> QUERIES
    // Results of the last scan, for the table's menu to check card requirements.

    public int getArcaneCapacity() {
        return arcaneCapacity;
    }

    // How many blocks of this decoration type surround the table.
    public int getBlockCount(Block block) {
        return nearbyBlocks.getOrDefault(block, 0);
    }

    // Whether a relic with this id surrounds the table.
    public boolean hasFeature(String feature) {
        return unlockedFeatures.contains(feature);
    }

    public Set<String> getUnlockedFeatures() {
        return Collections.unmodifiableSet(unlockedFeatures);
    }

    public Map<Block, Integer> getNearbyBlocks() {
        return Collections.unmodifiableMap(nearbyBlocks);
    }
}
