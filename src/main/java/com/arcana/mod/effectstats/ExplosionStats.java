package com.arcana.mod.effectstats;

import com.arcana.mod.card.SpellModifier;
import com.arcana.mod.card.SpellStat;

// Stats an explosion is created with, resolved from the modifiers its effect accepted.
// No stat can go below zero.
public record ExplosionStats(float radius, float fireSeconds) {

    //> BASE VALUES
    // Stats of an explosion with no modifiers. Radius is in blocks.

    public static final float BASE_RADIUS = 2.0F;
    public static final float BASE_FIRE_SECONDS = 0F;


    //> RESOLUTION
    // Applies the modifiers to the base values.

    public static ExplosionStats from(SpellModifier mods) {
        return new ExplosionStats(
                Math.max(0F, mods.resolve(SpellStat.RADIUS, BASE_RADIUS)),
                Math.max(0F, mods.resolve(SpellStat.FIRE_SECONDS, BASE_FIRE_SECONDS))
        );
    }
}
