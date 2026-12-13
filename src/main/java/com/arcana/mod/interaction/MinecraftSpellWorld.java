package com.arcana.mod.interaction;

import java.util.Objects;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

import com.arcana.mod.effectstats.ExplosionStats;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.engine.SpellPayload;
import com.arcana.mod.entity.Projectile;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

// SpellWorld backed by a real level: the only place where spell effects call Minecraft's world API.
// One instance is created for each cast, bound to its origin: the caster of a wand use
// (fromCaster) or the point where a spell expired, for its payload (atExpiry).
public class MinecraftSpellWorld implements SpellWorld {

    //> ORIGIN
    // Where effects start and who they belong to. The source is the caster that queries look at;
    // the owner is the entity damage is attributed to (null if it is no longer loaded).

    // Sets the direction and speed of a projectile that has already been positioned.
    @FunctionalInterface
    private interface Aim {
        void shoot(Projectile projectile, float speed);
    }

    // Launch point below the caster's eye height, in blocks.
    private static final double LAUNCH_OFFSET_BELOW_EYES = 0.1;
    // Random spread of the launch direction (same scale as vanilla throwables).
    private static final float LAUNCH_INACCURACY = 1.0F;

    private final Level level;
    private final Entity source;
    private final @Nullable Entity owner;
    private final Vec3 launchPosition;
    private final Vec3 explosionPosition;
    private final Aim aim;

    private MinecraftSpellWorld(Level level, Entity source, @Nullable Entity owner,
                                Vec3 launchPosition, Vec3 explosionPosition, Aim aim) {
        this.level = Objects.requireNonNull(level);
        this.source = Objects.requireNonNull(source);
        this.owner = owner;
        this.launchPosition = Objects.requireNonNull(launchPosition);
        this.explosionPosition = Objects.requireNonNull(explosionPosition);
        this.aim = Objects.requireNonNull(aim);
    }

    // A wand use: projectiles leave just below the caster's eyes where it is looking, carrying
    // the caster's own movement, and explosions happen at its feet.
    public static MinecraftSpellWorld fromCaster(Level level, LivingEntity caster) {
        Vec3 launch = new Vec3(caster.getX(), caster.getEyeY() - LAUNCH_OFFSET_BELOW_EYES, caster.getZ());
        return new MinecraftSpellWorld(level, caster, caster, launch, caster.position(),
                (projectile, speed) -> projectile.shootFromRotation(
                        caster, caster.getXRot(), caster.getYRot(), 0.0F, speed, LAUNCH_INACCURACY));
    }

    // The payload of an expiring spell: every effect starts at the given position, projectiles fly
    // in the given direction, and the expiring spell is the caster. Damage stays attributed to the
    // spell's owner.
    public static MinecraftSpellWorld atExpiry(Level level, Entity expiringSpell, @Nullable Entity owner,
                                               Vec3 position, Vec3 direction) {
        return new MinecraftSpellWorld(level, expiringSpell, owner, position, position,
                (projectile, speed) -> projectile.shoot(direction.x, direction.y, direction.z, speed, LAUNCH_INACCURACY));
    }


    //> EFFECTS
    // Spawning entities and explosions in the level.

    @Override
    public void launchProjectile(ProjectileStats stats, Optional<SpellPayload> payload) {
        Projectile projectile = new Projectile(level, stats, payload);
        projectile.setOwner(owner);
        projectile.setPos(launchPosition);
        aim.shoot(projectile, stats.speed());

        level.addFreshEntity(projectile);
    }

    // Blocks are never destroyed (ExplosionInteraction.NONE), and fires are set if the explosion
    // has fire seconds. At the caster's feet it also hits the caster.
    @Override
    public void explode(ExplosionStats stats) {
        level.explode(owner, explosionPosition.x, explosionPosition.y, explosionPosition.z,
                stats.radius(), stats.fireSeconds() > 0F, Level.ExplosionInteraction.NONE);
    }


    //> QUERIES
    // Read straight from the caster.

    @Override
    public boolean isCasterOnFire() {
        return source.isOnFire();
    }
}
