package com.arcana.mod.registry;

import java.util.List;
import java.util.UUID;

import com.arcana.mod.Arcanamod;
import com.arcana.mod.wand.WandState;
import com.arcana.mod.wand.WandStats;
import com.mojang.serialization.Codec;

import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// Data components stored on wand stacks. Each one has a Codec to save it with the item and a
// StreamCodec to sync it to the client (needed for the tooltip).
public class ModDataComponents {

    //> COMPONENTS
    // The parts of a wand: its cards, its base stats, its execution state and its identity.

    public static final DeferredRegister.DataComponents COMPONENTS =
        DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Arcanamod.MODID);

    // Ordered card loadout of a wand: card item ids, with "" marking an empty slot.
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<String>>> SPELLS =
        COMPONENTS.registerComponentType("spells", builder -> builder
            .persistent(Codec.STRING.listOf())
            .networkSynchronized(ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list())));

    // Capacity, mana and cooldowns of the wand.
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<WandStats>> WAND_STATS =
        COMPONENTS.registerComponentType("wand_stats", builder -> builder
            .persistent(WandStats.CODEC)
            .networkSynchronized(WandStats.STREAM_CODEC));

    // Focus, reading direction and mana, persisted between casts.
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<WandState>> WAND_STATE =
        COMPONENTS.registerComponentType("wand_state", builder -> builder
            .persistent(WandState.CODEC)
            .networkSynchronized(WandState.STREAM_CODEC));

    // Identity of the wand, given on its first use. Payloads use it to follow the real wand (see
    // WandMirrors). Synced too: in creative mode the client sends whole stacks back to the server,
    // which would drop a component it does not know.
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<UUID>> WAND_ID =
        COMPONENTS.registerComponentType("wand_id", builder -> builder
            .persistent(UUIDUtil.CODEC)
            .networkSynchronized(UUIDUtil.STREAM_CODEC));
}
