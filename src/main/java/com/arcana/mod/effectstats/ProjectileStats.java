package com.arcana.mod.effectstats;

import com.arcana.mod.card.SpellModifier;
import com.arcana.mod.card.SpellStat;

// Stats a spell projectile is launched with, resolved from the modifiers its effect accepted.
// No stat can go below zero, and the lifetime is capped at MAX_LIFETIME_SECONDS.
public record ProjectileStats(float damage, float speed, float fireSeconds, float gravity, float lifetimeSeconds) {

    //> BASE VALUES
    // Stats of a projectile with no modifiers. Speed is in blocks per tick, gravity is the
    // downward acceleration per tick and the lifetime is how long it flies before it expires.

    public static final float BASE_DAMAGE = 4.0F;
    public static final float BASE_SPEED = 1.5F;
    public static final float BASE_FIRE_SECONDS = 0F;
    public static final float BASE_GRAVITY = 0.03F;

    // Upper bound of the lifetime, so projectiles that never hit anything do not pile up in the
    // air. It is also the base lifetime: without modifiers a projectile lasts as long as allowed.
    public static final float MAX_LIFETIME_SECONDS = 300F;
    public static final float BASE_LIFETIME_SECONDS = MAX_LIFETIME_SECONDS;


    //> RESOLUTION
    // Applies the modifiers to the base values.

    public static ProjectileStats from(SpellModifier mods) {
        return new ProjectileStats(
                Math.max(0F, mods.resolve(SpellStat.DAMAGE, BASE_DAMAGE)),
                Math.max(0F, mods.resolve(SpellStat.SPEED, BASE_SPEED)),
                Math.max(0F, mods.resolve(SpellStat.FIRE_SECONDS, BASE_FIRE_SECONDS)),
                Math.max(0F, mods.resolve(SpellStat.GRAVITY, BASE_GRAVITY)),
                Math.clamp(mods.resolve(SpellStat.LIFETIME, BASE_LIFETIME_SECONDS), 0F, MAX_LIFETIME_SECONDS)
        );
    }
}
