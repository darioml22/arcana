package com.arcana.mod.effectstats;

// Potion effects a spell can give to what it hits, one per potion tag. Kept free of Minecraft
// types so the engine and the tests can use it; MinecraftSpellWorld maps each one to its vanilla
// effect.
public enum SpellPotion {

    //> POTIONS
    // POISON: damage over time, never below half a heart.
    // SLOWNESS: slower movement.
    // BLINDNESS: limited sight. It has no levels: any level does the same.
    // REGENERATION: healing over time.

    POISON,
    SLOWNESS,
    BLINDNESS,
    REGENERATION
}
