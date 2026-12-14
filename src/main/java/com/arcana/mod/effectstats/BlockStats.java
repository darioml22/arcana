package com.arcana.mod.effectstats;

import com.arcana.mod.card.SpellModifier;

// Stats the block effects (Place cobblestone, Break block) act with, resolved from the modifiers
// they accepted.
//
// range: how far ahead of its starting point the effect happens, in blocks (see Reach)
public record BlockStats(float range) {

    //> RESOLUTION
    // Applies the modifiers to the base values.

    public static BlockStats from(SpellModifier mods) {
        return new BlockStats(Reach.from(mods));
    }
}
