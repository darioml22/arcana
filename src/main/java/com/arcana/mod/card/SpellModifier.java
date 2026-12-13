package com.arcana.mod.card;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

// The stat changes and tags one effect accepted from the modifier stack, and the formula that turns
// the changes into final stat values.
public class SpellModifier {

    //> CHANGES
    // Collected in the order the modifiers were read.

    private final List<StatChange> changes = new ArrayList<>();

    public void add(StatChange change) {
        changes.add(change);
    }

    public boolean isEmpty() {
        return changes.isEmpty() && tags.isEmpty();
    }


    //> TAGS
    // Behaviours the effect accepted. A tag applied twice counts once.

    private final Set<SpellTag> tags = EnumSet.noneOf(SpellTag.class);

    public void addTag(SpellTag tag) {
        tags.add(tag);
    }

    public boolean hasTag(SpellTag tag) {
        return tags.contains(tag);
    }


    //> RESOLUTION
    // Final value of a stat from its base value.

    // Resolves a stat as (base + flat) * (1 + sum of percentage increases) * product of multipliers.
    // ADD and REMOVE form the flat part, MULTIPLY_ADDITIVE the increases and MULTIPLY the
    // multipliers. SET replaces the base value. Changes to other stats are ignored.
    public float resolve(SpellStat stat, float base) {
        float effectiveBase = base;
        float flat = 0F;
        float additiveSum = 0F;
        float product = 1F;

        for (StatChange c : changes) {
            if (c.stat() != stat) continue;

            switch (c.op()) {
                case ADD, REMOVE -> flat += c.value(); // REMOVE is stored negated
                case MULTIPLY_ADDITIVE -> additiveSum += c.value();
                case MULTIPLY -> product *= c.value();
                case SET -> effectiveBase = c.value(); // last SET wins
            }
        }

        return (effectiveBase + flat) * (1F + additiveSum) * product;
    }
}
