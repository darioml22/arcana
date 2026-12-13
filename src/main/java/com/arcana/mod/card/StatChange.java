package com.arcana.mod.card;

// A single change a modifier applies to a spell stat. See SpellModifier.resolve() for how
// they combine: (base + ADD/REMOVE) * (1 + sum of MULTIPLY_ADDITIVE) * product of MULTIPLY,
// where SET replaces the base. Built through the static factories below.
public record StatChange(SpellStat stat, Operation op, float value) {

    //> OPERATIONS
    // The ways a change can combine with the others.

    public enum Operation { ADD, REMOVE, MULTIPLY, MULTIPLY_ADDITIVE, SET }


    //> FACTORIES
    // One per operation. They hide how each value is stored.

    // Flat amount added to the base value.
    public static StatChange add(SpellStat stat, float value) {
        return new StatChange(stat, Operation.ADD, value);
    }

    // Stored negated, so it resolves as a flat addition.
    public static StatChange remove(SpellStat stat, float value) {
        return new StatChange(stat, Operation.REMOVE, -value);
    }

    // Value is the increment: 0.1 means "+10%". Several of these are summed before multiplying.
    public static StatChange multiplyAdditive(SpellStat stat, float value) {
        return new StatChange(stat, Operation.MULTIPLY_ADDITIVE, value);
    }

    // Factor applied on top of everything else: 0.5 halves the stat, 2 doubles it.
    public static StatChange multiply(SpellStat stat, float value) {
        return new StatChange(stat, Operation.MULTIPLY, value);
    }

    // Replaces the base value. If several apply, the last one read wins.
    public static StatChange set(SpellStat stat, float value) {
        return new StatChange(stat, Operation.SET, value);
    }
}
