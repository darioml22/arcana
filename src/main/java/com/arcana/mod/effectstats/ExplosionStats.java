package com.arcana.mod.effectstats;

import com.arcana.mod.card.SpellModifier;
import com.arcana.mod.card.SpellStat;

// Stats an explosion is created with, resolved from the modifiers its effect accepted.
// No stat can go below zero.
//
// radius: in blocks
// fireSeconds: only matters if it is above zero, which makes the explosion set fires
// damage: multiplier of vanilla's explosion damage (0: it hurts no one, but still pushes)
// range: how far ahead of its starting point it happens, in blocks (see Reach)
// potions: the potion effects it gives to every living entity it reaches
public record ExplosionStats(float radius, float fireSeconds, float damage, float range, PotionStats potions) {

    //> BASE VALUES
    // Stats of an explosion with no modifiers.

    public static final float BASE_RADIUS = 2.0F;
    public static final float BASE_FIRE_SECONDS = 0F;
    public static final float BASE_DAMAGE = 1F;


    //> RESOLUTION
    // Applies the modifiers to the base values.

    public static ExplosionStats from(SpellModifier mods) {
        return new ExplosionStats(
                Math.max(0F, mods.resolve(SpellStat.RADIUS, BASE_RADIUS)),
                Math.max(0F, mods.resolve(SpellStat.FIRE_SECONDS, BASE_FIRE_SECONDS)),
                Math.max(0F, mods.resolve(SpellStat.DAMAGE, BASE_DAMAGE)),
                Reach.from(mods),
                PotionStats.from(mods)
        );
    }
}
