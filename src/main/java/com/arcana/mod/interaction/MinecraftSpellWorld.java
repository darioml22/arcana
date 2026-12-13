package com.arcana.mod.interaction;

import java.util.Objects;

import com.arcana.mod.effectstats.ExplosionStats;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.entity.Projectile;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

// SpellWorld backed by a real level: the only place where spell effects call Minecraft's world API.
// One instance is created for each wand use, bound to the level and the caster.
public class MinecraftSpellWorld implements SpellWorld {

    //> CONTEXT
    // The level the spell runs in and the entity casting it.

    private final Level level;
    private final LivingEntity caster;

    public MinecraftSpellWorld(Level level, LivingEntity caster) {
        this.level = Objects.requireNonNull(level);
        this.caster = Objects.requireNonNull(caster);
    }


    //> EFFECTS
    // Spawning entities and explosions in the level.

    // Launch point below the caster's eye height, in blocks.
    private static final double LAUNCH_OFFSET_BELOW_EYES = 0.1;
    // Random spread of the launch direction (same scale as vanilla throwables).
    private static final float LAUNCH_INACCURACY = 1.0F;

    // Spawns a projectile just below the caster's eyes, flying where the caster is looking.
    @Override
    public void launchProjectile(ProjectileStats stats) {
        Projectile projectile = new Projectile(level, stats);
        projectile.setOwner(caster);
        projectile.setPos(caster.getX(), caster.getEyeY() - LAUNCH_OFFSET_BELOW_EYES, caster.getZ());
        projectile.shootFromRotation(caster, caster.getXRot(), caster.getYRot(), 0.0F, stats.speed(), LAUNCH_INACCURACY);

        level.addFreshEntity(projectile);
    }

    // Explodes at the caster's position, which also hits the caster. Blocks are never destroyed
    // (ExplosionInteraction.NONE), and fires are set if the explosion has fire seconds.
    @Override
    public void explode(ExplosionStats stats) {
        level.explode(caster, caster.getX(), caster.getY(), caster.getZ(),
                stats.radius(), stats.fireSeconds() > 0F, Level.ExplosionInteraction.NONE);
    }


    //> QUERIES
    // Read straight from the caster.

    @Override
    public boolean isCasterOnFire() {
        return caster.isOnFire();
    }
}
