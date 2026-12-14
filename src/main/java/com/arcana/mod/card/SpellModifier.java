package com.arcana.mod.card;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

// The stat changes and tag copies one effect accepted from the modifier stack, and the formula
// that turns the changes into final stat values.
public class SpellModifier {

    //> CHANGES
    // Collected in the order the modifiers were read.

    private final List<StatChange> changes = new ArrayList<>();

    public void add(StatChange change) {
        changes.add(change);
    }

    public boolean isEmpty() {
        return changes.isEmpty() && tagCopies.isEmpty();
    }


    //> TAGS
    // Behaviours the effect accepted, with how many copies of each. Copies over a tag's limit are
    // not counted.

    private final Map<SpellTag, Integer> tagCopies = new EnumMap<>(SpellTag.class);

    // Counts one more copy of the tag, up to its limit. Returns false if the copy was over it.
    public boolean addTag(SpellTag tag) {
        int copies = tagCount(tag);
        if (copies >= tag.maxCopies()) return false;

        tagCopies.put(tag, copies + 1);
        return true;
    }

    public int tagCount(SpellTag tag) {
        return tagCopies.getOrDefault(tag, 0);
    }

    public boolean hasTag(SpellTag tag) {
        return tagCount(tag) > 0;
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
