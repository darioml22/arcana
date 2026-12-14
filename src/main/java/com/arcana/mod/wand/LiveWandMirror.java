package com.arcana.mod.wand;

import java.util.Objects;

import com.arcana.mod.engine.WandMirror;

// The real wand as payloads and turrets see it: the last state and stats the wand pushed. Since
// mana is lazy, that is enough to know its exact current mana, even while the wand sits in a chest:
// only a cast or a direct change of the wand alters the stored values, and those always push (see
// WandData.update). It also holds the wand's turret lock, which pushes leave alone.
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


    //> STATS
    // The pushed stats, for a turret that simulates the wand.

    @Override
    public float manaRegenPerSecond() { return stats.manaRegen(); }

    @Override
    public int castDelayTicks() { return stats.castDelay(); }

    @Override
    public int rechargeTicks() { return stats.rechargeTime(); }


    //> LOCK
    // Game time until which a turret of this wand lives. Only kept in memory, like the mirror: a
    // turret is not saved either.

    private volatile long lockedUntil = Long.MIN_VALUE;

    @Override
    public boolean isLockedAt(long gameTime) {
        return gameTime < lockedUntil;
    }

    @Override
    public void lockUntil(long gameTime) {
        lockedUntil = gameTime;
    }

    // Game time at which the lock ends (in the past if the wand is not locked).
    public long lockedUntil() { return lockedUntil; }
}
