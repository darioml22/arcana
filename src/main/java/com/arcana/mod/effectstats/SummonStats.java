package com.arcana.mod.effectstats;

import com.arcana.mod.card.SpellModifier;

// Stats a turret is summoned with, resolved from the modifiers Summon accepted.
//
// range: how far ahead of the summoning point the turret appears, in blocks (see Reach)
public record SummonStats(float range) {

    //> LIFETIME
    // How long a turret lives, and so how long the wand that summoned it stays locked.

    public static final float LIFETIME_SECONDS = 10F;


    //> RESOLUTION
    // Applies the modifiers to the base values.

    public static SummonStats from(SpellModifier mods) {
        return new SummonStats(Reach.from(mods));
    }
}
