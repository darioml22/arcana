package com.arcana.mod.engine;

// The real wand as seen from a payload or a turret: lets wand cards read its current mana when the
// payload is cast, wherever the wand is by then, gives a turret the stats to simulate a copy of
// it, and holds the lock a wand gets while a turret it summoned lives. Kept free of Minecraft
// types so the engine does not depend on the game; the implementations are wand/LiveWandMirror
// (a real wand) and wand/TurretWand (a turret's own wand).
public interface WandMirror {

    //> MANA
    // The wand's mana at a given game time, regeneration included.

    float manaAt(long gameTime);


    //> STATS
    // What a turret needs to simulate a copy of the wand, besides its max mana.

    // Mana regained per second.
    float manaRegenPerSecond();

    // Ticks between spell blocks.
    int castDelayTicks();

    // Ticks to recharge when the loop ends or the wand fails.
    int rechargeTicks();


    //> LOCK
    // While a turret the wand summoned lives, the wand is locked: it cannot be used and summons no
    // other turret.

    boolean isLockedAt(long gameTime);

    // Locks the wand until the given game time, replacing any earlier lock: a wand only has one live
    // turret, which locks it when summoned and unlocks it (with the current time) when it ends.
    void lockUntil(long gameTime);
}
