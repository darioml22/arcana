package com.arcana.mod;

import com.arcana.mod.debug.ArcanaCommands;
import com.arcana.mod.debug.ArcanaGameTests;
import com.arcana.mod.entity.Turret;
import com.arcana.mod.item.WandItem;
import com.arcana.mod.registry.ModBlocks;
import com.arcana.mod.registry.ModBlockEntities;
import com.arcana.mod.registry.ModCards;
import com.arcana.mod.registry.ModDataComponents;
import com.arcana.mod.registry.ModEntities;
import com.arcana.mod.wand.WandData;
import com.arcana.mod.wand.WandMirrors;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

// Entry point of the mod. It only connects every DeferredRegister and listener to the event buses
// and builds the creative tab; game objects are declared in the registry package.
@Mod(Arcanamod.MODID)
public class Arcanamod {

    //> IDENTITY
    // Mod id shared by every register and resource location, and the mod-wide logger.

    public static final String MODID = "arcanamod";
    public static final Logger LOGGER = LogUtils.getLogger();


    //> ITEMS AND CREATIVE TAB
    // Items that are not cards (the wand and the table's block item) and the mod's creative tab,
    // which holds the wand, the preset wands, every card and the table.

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    // Referencing ModBlocks here forces it to be initialised in time
    public static final DeferredItem<BlockItem> ARCANA_TABLE_ITEM =
            ITEMS.registerSimpleBlockItem("arcana_table", ModBlocks.ARCANA_TABLE);

    public static final DeferredItem<WandItem> WAND = ITEMS.registerItem(
            "wand",
            WandItem::new,
            p -> p.stacksTo(1)
    );

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN_TAB =
            CREATIVE_MODE_TABS.register("main_tab", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.arcanamod"))
                    .withTabsBefore(CreativeModeTabs.COMBAT)
                    .icon(() -> WAND.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        output.accept(WAND.get());
                        WandData.presets().forEach(output::accept);
                        ModCards.all().forEach(output::accept);
                        output.accept(ARCANA_TABLE_ITEM.get());
                    }).build());


    //> SETUP
    // Wiring of registers and listeners, run once when the mod is loaded.

    public Arcanamod(IEventBus modEventBus) {
        ModBlocks.BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        CREATIVE_MODE_TABS.register(modEventBus);
        ModDataComponents.COMPONENTS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus);
        ModCards.CARDS.register(modEventBus);
        ModEntities.ENTITY_TYPES.register(modEventBus);
        modEventBus.addListener((EntityAttributeCreationEvent event) ->
                event.put(ModEntities.TURRET.get(), Turret.createAttributes().build()));
        ArcanaGameTests.TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(ArcanaGameTests::registerTests);

        NeoForge.EVENT_BUS.addListener(ArcanaCommands::register);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> WandMirrors.clear());

        modEventBus.addListener(this::addCreative);
    }

    // Also lists the table in the vanilla Building Blocks tab.
    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.BUILDING_BLOCKS) {
            event.accept(ARCANA_TABLE_ITEM);
        }
    }
}
