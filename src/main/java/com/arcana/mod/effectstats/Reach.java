package com.arcana.mod.effectstats;

import com.arcana.mod.card.SpellModifier;
import com.arcana.mod.card.SpellStat;

// How far ahead of its starting point an effect happens, shared by every effect that supports the
// RANGE stat. The effect is moved along the direction of its origin and goes through blocks.
public final class Reach {

    //> LIMITS
    // The base of every effect and the cap that holds whatever the modifiers do.

    // With no modifiers, an effect happens right at its starting point.
    public static final float BASE_RANGE = 0F;
    // Upper bound of the range, in blocks: loops can stack many copies of a range modifier.
    public static final float MAX_RANGE = 32F;

    private Reach() {}


    //> RESOLUTION
    // Applies the modifiers to the base range.

    public static float from(SpellModifier mods) {
        return Math.clamp(mods.resolve(SpellStat.RANGE, BASE_RANGE), 0F, MAX_RANGE);
    }
}
