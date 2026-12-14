package com.arcana.mod.engine;

// The real wand as seen from a payload: lets wand cards read its current mana when the payload is
// cast, wherever the wand is by then. Kept free of Minecraft types so the engine does not depend
// on the game; the live implementation is wand/LiveWandMirror.
@FunctionalInterface
public interface WandMirror {

    //> MANA
    // The wand's mana at a given game time, regeneration included.

    float manaAt(long gameTime);
}
