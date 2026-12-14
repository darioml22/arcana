package com.arcana.mod.effectstats;

import com.arcana.mod.card.SpellModifier;
import com.arcana.mod.card.SpellStat;

// Stats a spell projectile is launched with, resolved from the modifiers its effect accepted on
// top of that effect's base stats. No stat can go below zero, the speed is capped at MAX_SPEED and
// the lifetime at MAX_LIFETIME_SECONDS.
//
// speed: top speed, in blocks per tick
// gravity: downward acceleration per tick
// lifetimeSeconds: how long it flies before it expires
// acceleration: speed gained per tick, along its direction, until it reaches the top speed
// launchSpeedRatio: share of the top speed it is launched with (not a stat: fixed by each effect)
// spreadDegrees: how far it may stray from the aim when launched, in the same units as vanilla's
// inaccuracy (roughly degrees of standard deviation)
// trajectory: how its path bends (homing, wave, boomerang, orbit), from the trajectory tags
// range: how far ahead of the launch point it leaves, in blocks (see Reach)
// potions: the potion effects it gives to the entity it hits
public record ProjectileStats(float damage, float speed, float fireSeconds, float gravity, float lifetimeSeconds,
                              float acceleration, float launchSpeedRatio, float spreadDegrees,
                              TrajectoryStats trajectory, float range, PotionStats potions) {

    //> LIMITS
    // Safety bounds that hold whatever the modifiers do.

    // Upper bound of the lifetime, so projectiles that never hit anything do not pile up in the air.
    public static final float MAX_LIFETIME_SECONDS = 300F;
    // Upper bound of the speed, so no modifier can make a projectile absurdly fast.
    public static final float MAX_SPEED = 5F;


    //> BASE VALUES
    // Stats of each effect's projectile with no modifiers.

    // Projectile: lasts as long as allowed, flies at a constant speed.
    public static final ProjectileStats PROJECTILE_BASE =
            new ProjectileStats(4F, 1.5F, 0F, 0.03F, MAX_LIFETIME_SECONDS, 0F, 1F, 0F, TrajectoryStats.NONE,
                    Reach.BASE_RANGE, PotionStats.NONE);
    // Each of Shotgun's pellets: weaker, short-lived and spread out.
    public static final ProjectileStats PELLET_BASE =
            new ProjectileStats(3F, 1.5F, 0F, 0.03F, 5F, 0F, 1F, 10F, TrajectoryStats.NONE,
                    Reach.BASE_RANGE, PotionStats.NONE);
    // Missile: launched slowly, it accelerates forwards up to a high top speed, barely falling.
    public static final ProjectileStats MISSILE_BASE =
            new ProjectileStats(8F, 3F, 0F, 0.01F, 10F, 0.08F, 0.1F, 0F, TrajectoryStats.NONE,
                    Reach.BASE_RANGE, PotionStats.NONE);


    //> RESOLUTION
    // Applies the modifiers to an effect's base values.

    public static ProjectileStats from(SpellModifier mods, ProjectileStats base) {
        return new ProjectileStats(
                Math.max(0F, mods.resolve(SpellStat.DAMAGE, base.damage())),
                Math.clamp(mods.resolve(SpellStat.SPEED, base.speed()), 0F, MAX_SPEED),
                Math.max(0F, mods.resolve(SpellStat.FIRE_SECONDS, base.fireSeconds())),
                Math.max(0F, mods.resolve(SpellStat.GRAVITY, base.gravity())),
                Math.clamp(mods.resolve(SpellStat.LIFETIME, base.lifetimeSeconds()), 0F, MAX_LIFETIME_SECONDS),
                Math.max(0F, mods.resolve(SpellStat.ACCELERATION, base.acceleration())),
                base.launchSpeedRatio(),
                Math.max(0F, mods.resolve(SpellStat.SPREAD, base.spreadDegrees())),
                TrajectoryStats.from(mods),
                Reach.from(mods),
                PotionStats.from(mods)
        );
    }

    // Speed the projectile leaves with.
    public float launchSpeed() {
        return speed * launchSpeedRatio;
    }

    // The same stats with another trajectory.
    public ProjectileStats withTrajectory(TrajectoryStats newTrajectory) {
        return new ProjectileStats(damage, speed, fireSeconds, gravity, lifetimeSeconds, acceleration,
                launchSpeedRatio, spreadDegrees, newTrajectory, range, potions);
    }
}
