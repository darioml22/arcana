package com.arcana.mod.effectstats;

import java.util.EnumMap;
import java.util.Map;

import com.arcana.mod.card.SpellModifier;
import com.arcana.mod.card.SpellTag;

// Potion effects an effect gives to what it hits, resolved from the copies of the potion tags it
// accepted: one level per copy, up to the tag's limit. Every effect lasts the same fixed time.
//
// levels: the level of each potion given, from 1 up (a potion that is not given is not in the map)
public record PotionStats(Map<SpellPotion, Integer> levels) {

    //> DURATION
    // How long every potion effect lasts.

    public static final float DURATION_SECONDS = 5F;


    //> CONSTRUCTION
    // The base of every effect, and the resolution from tag copies.

    // No potion effect.
    public static final PotionStats NONE = new PotionStats(Map.of());

    // Potion of each potion tag.
    private static final Map<SpellTag, SpellPotion> POTION_TAGS = Map.of(
            SpellTag.POISON, SpellPotion.POISON,
            SpellTag.SLOWNESS, SpellPotion.SLOWNESS,
            SpellTag.BLINDNESS, SpellPotion.BLINDNESS,
            SpellTag.REGENERATION, SpellPotion.REGENERATION);

    public PotionStats {
        levels = Map.copyOf(levels);
    }

    // Each potion tag with copies gives its potion at that many levels. The tag's limit already
    // caps the copies.
    public static PotionStats from(SpellModifier mods) {
        Map<SpellPotion, Integer> levels = new EnumMap<>(SpellPotion.class);
        for (Map.Entry<SpellTag, SpellPotion> potion : POTION_TAGS.entrySet()) {
            int copies = mods.tagCount(potion.getKey());
            if (copies > 0) {
                levels.put(potion.getValue(), copies);
            }
        }
        return new PotionStats(levels);
    }

    public boolean isEmpty() {
        return levels.isEmpty();
    }
}
