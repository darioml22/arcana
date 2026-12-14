package com.arcana.mod;

import com.arcana.mod.entity.TurretRenderer;
import com.arcana.mod.registry.ModEntities;

import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

// Client-only entry point of the mod, loaded on the physical client.
@Mod(value = Arcanamod.MODID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = Arcanamod.MODID, value = Dist.CLIENT)
public class ArcanamodClient {

    //> RENDERERS
    // How the mod's entities are drawn.

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        // Spell projectiles render as their item (a fire charge for now)
        event.registerEntityRenderer(ModEntities.PROJECTILE.get(), ThrownItemRenderer::new);
        // Turrets render as a pink vex
        event.registerEntityRenderer(ModEntities.TURRET.get(), TurretRenderer::new);
    }
}
