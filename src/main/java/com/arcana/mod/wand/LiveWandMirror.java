package com.arcana.mod.wand;

import java.util.Objects;

import com.arcana.mod.engine.WandMirror;

// The real wand as payloads see it: the last state and stats the wand pushed. Since mana is lazy,
// that is enough to know its exact current mana, even while the wand sits in a chest: only a cast
// or a direct change of the wand alters the stored values, and those always push (see
// WandData.update).
public final class LiveWandMirror implements WandMirror {

    //> PUSHED VALUES
    // Replaced together on every push. Volatile so a push is seen by any thread that reads it.

    private volatile WandState state;
    private volatile WandStats stats;

    LiveWandMirror(WandState state, WandStats stats) {
        update(state, stats);
    }

    void update(WandState state, WandStats stats) {
        this.state = Objects.requireNonNull(state);
        this.stats = Objects.requireNonNull(stats);
    }


    //> MANA
    // Same lazy computation as the wand itself.

    @Override
    public float manaAt(long gameTime) {
        return state.manaAt(gameTime, stats);
    }
}
