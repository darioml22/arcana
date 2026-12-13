package com.arcana.mod.entity;

import com.arcana.mod.card.SpellModifier;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.registry.ModEntities;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

// Spell projectile launched by the Projectile effect through MinecraftSpellWorld, so it is part of
// the interaction module. It flies with the resolved speed and
// gravity, damages and ignites the entity it hits, and disappears on any hit. It is drawn as its
// default item.
public class Projectile extends ThrowableItemProjectile {

    //> CREATION
    // Constructors. Positioning and launching is done by MinecraftSpellWorld.

    // Base stats unless the projectile is created with resolved ones. Not saved: the entity type is
    // registered with noSave() (see ModEntities).
    private ProjectileStats stats = ProjectileStats.from(new SpellModifier());

    public Projectile(EntityType<? extends Projectile> type, Level level) {
        super(type, level);
    }

    // A projectile of the registered type with the given stats, not yet positioned nor added.
    public Projectile(Level level, ProjectileStats stats) {
        this(ModEntities.PROJECTILE.get(), level);
        this.stats = stats;
    }


    //> APPEARANCE AND PHYSICS
    // Vanilla hooks for how the projectile looks and falls.

    @Override
    protected Item getDefaultItem() {
        return Items.FIRE_CHARGE; // visual placeholder
    }

    @Override
    protected double getDefaultGravity() {
        return stats.gravity();
    }


    //> HITS
    // Server-side effects of hitting an entity or a block.

    // Damages the target, attributed to the caster, and sets it on fire if the stats say so.
    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (this.level().isClientSide()) return;

        Entity target = result.getEntity();
        target.hurt(this.damageSources().thrown(this, this.getOwner()), stats.damage());
        if (stats.fireSeconds() > 0F) {
            target.igniteForSeconds(stats.fireSeconds());
        }
    }

    // Any hit, on an entity or a block, removes the projectile.
    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!this.level().isClientSide()) {
            this.discard();
        }
    }
}
