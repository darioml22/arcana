package com.arcana.mod.card;

// Behaviours a modifier can give to the next effect, as opposed to the numeric changes of a
// StatChange. Like stats, each effect card declares the tags it supports; the rest are discarded.
// Copies of a tag add up to its limit: the copies over it are discarded, but their cards are paid.
public enum SpellTag {

    //> TAGS
    // TRIGGER: when the spell expires, it casts the next spell block of the wand. A single copy
    // counts.
    // HOMING_*: the projectile turns towards a target of that kind. All of them add up to one
    // homing strength, and a target is valid if it matches any of them. CASTER is the caster of
    // the spell; the rest leave out the spell's owner.
    // WAVE: the projectile sways from side to side around its path.
    // BOOMERANG: after a while, the projectile turns back towards its caster.
    // ORBIT: the projectile circles its caster for a while, then leaves along the tangent.
    // POISON, SLOWNESS, BLINDNESS, REGENERATION: the effect gives that potion effect to what it
    // hits, one level per copy.

    TRIGGER(1),
    HOMING_UNDEAD(SpellTag.UNLIMITED),
    HOMING_PLAYERS(SpellTag.UNLIMITED),
    HOMING_CASTER(SpellTag.UNLIMITED),
    HOMING_ANIMALS(SpellTag.UNLIMITED),
    HOMING_ALL(SpellTag.UNLIMITED),
    HOMING_ARMOR_STANDS(SpellTag.UNLIMITED),
    WAVE(SpellTag.UNLIMITED),
    BOOMERANG(SpellTag.UNLIMITED),
    ORBIT(SpellTag.UNLIMITED),
    POISON(SpellTag.MAX_POTION_LEVEL),
    SLOWNESS(SpellTag.MAX_POTION_LEVEL),
    BLINDNESS(SpellTag.MAX_POTION_LEVEL),
    REGENERATION(SpellTag.MAX_POTION_LEVEL);


    //> LIMIT
    // How many copies of the tag one effect keeps.

    // Limit of the tags whose strength is bounded by the caps of their stats instead.
    private static final int UNLIMITED = Integer.MAX_VALUE;
    // Limit of the potion tags: each copy is one level of the potion effect.
    private static final int MAX_POTION_LEVEL = 100;

    private final int maxCopies;

    SpellTag(int maxCopies) {
        this.maxCopies = maxCopies;
    }

    public int maxCopies() { return maxCopies; }
}
