package com.arcana.mod.entity;

import java.util.Optional;

import com.arcana.mod.card.SpellModifier;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.engine.CastResult;
import com.arcana.mod.engine.ExecutionContext;
import com.arcana.mod.engine.SpellEngine;
import com.arcana.mod.engine.SpellPayload;
import com.arcana.mod.interaction.MinecraftSpellWorld;
import com.arcana.mod.registry.ModEntities;
import com.arcana.mod.wand.SpellTrace;

import net.minecraft.SharedConstants;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// Spell projectile launched by the Projectile effect through MinecraftSpellWorld, so it is part of
// the interaction module. It flies with the resolved speed and gravity, damages and ignites the
// entity it hits, and expires on any hit or when its lifetime runs out. Expiring casts its
// payload, if it has one (Trigger). It is drawn as its default item.
public class Projectile extends ThrowableItemProjectile {

    //> CREATION
    // Constructors. Positioning and launching is done by MinecraftSpellWorld.

    // Base stats and no payload unless the projectile is created with them. Not saved: the entity
    // type is registered with noSave() (see ModEntities), so a payload is lost if its chunk unloads.
    private ProjectileStats stats = ProjectileStats.from(new SpellModifier());
    private Optional<SpellPayload> payload = Optional.empty();

    public Projectile(EntityType<? extends Projectile> type, Level level) {
        super(type, level);
    }

    // A projectile of the registered type with the given stats and payload, not yet positioned
    // nor added.
    public Projectile(Level level, ProjectileStats stats, Optional<SpellPayload> payload) {
        this(ModEntities.PROJECTILE.get(), level);
        this.stats = stats;
        this.payload = payload;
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


    //> LIFETIME
    // Server-side countdown to expiry, using the vanilla tick counter.

    // Expires in its current direction once it has lived its lifetime.
    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide() || this.isRemoved()) return;

        if (this.tickCount >= stats.lifetimeSeconds() * SharedConstants.TICKS_PER_SECOND) {
            expire(this.position(), this.getDeltaMovement());
        }
    }


    //> HITS
    // Server-side effects of hitting an entity or a block.

    // How far from a hit block's face a payload starts, so it is not born inside the block.
    private static final double BLOCK_FACE_OFFSET = 0.05;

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

    // Any hit expires the projectile. Against an entity the payload keeps the projectile's
    // direction; against a block it bounces off the face that was hit.
    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (this.level().isClientSide() || this.isRemoved()) return;

        Vec3 direction = this.getDeltaMovement();
        if (result instanceof BlockHitResult blockHit) {
            Vec3 normal = blockHit.getDirection().getUnitVec3();
            expire(result.getLocation().add(normal.scale(BLOCK_FACE_OFFSET)), reflect(direction, normal));
        } else {
            expire(result.getLocation(), direction);
        }
    }

    // Mirrors a direction off a surface with the given unit normal.
    private static Vec3 reflect(Vec3 direction, Vec3 normal) {
        return direction.subtract(normal.scale(2 * direction.dot(normal)));
    }


    //> EXPIRY
    // The single way the projectile ends, whatever the reason.

    // Casts the payload from the given position and direction, then removes the projectile. A
    // projectile with no speed has no direction of its own, so its rotation is used instead.
    private void expire(Vec3 position, Vec3 direction) {
        Vec3 aim = direction.lengthSqr() > 0 ? direction : this.getLookAngle();
        payload.ifPresent(p -> castPayload(p, position, aim));
        this.discard();
    }

    // Casts the payload with this projectile as the caster and sends its trace to the owner, if
    // the owner has the trace enabled.
    private void castPayload(SpellPayload payload, Vec3 position, Vec3 direction) {
        ExecutionContext ctx = payload.createContext(
                MinecraftSpellWorld.atExpiry(this.level(), this, this.getOwner(), position, direction));
        CastResult result = SpellEngine.cast(ctx);

        if (this.getOwner() instanceof ServerPlayer player) {
            SpellTrace.sendIfTracing(player, "Payload: " + result, ctx.getTrace());
        }
    }
}
