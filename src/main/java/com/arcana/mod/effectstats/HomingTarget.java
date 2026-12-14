package com.arcana.mod.effectstats;

// Kinds of entity a homing projectile may turn towards, one per homing tag. Every kind but CASTER
// leaves out the spell's owner.
public enum HomingTarget {

    //> KINDS
    // UNDEAD: entities of the vanilla undead tag.
    // PLAYERS: players that are not spectating.
    // CASTER: the caster of the spell (the player on a wand use; nothing in a payload, whose
    // caster is the spell that expired).
    // ANIMALS: vanilla animals (cows, pigs, wolves...), not fish nor villagers.
    // ALL: any living entity that can be attacked, except armor stands.
    // ARMOR_STANDS: armor stands only.

    UNDEAD,
    PLAYERS,
    CASTER,
    ANIMALS,
    ALL,
    ARMOR_STANDS
}
