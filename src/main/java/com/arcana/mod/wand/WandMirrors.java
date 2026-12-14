package com.arcana.mod.wand;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentMap;

import com.google.common.collect.MapMaker;

// Server-side registry of live wand mirrors, one per wand id, shared by every payload of that wand.
// Values are weak references: a mirror lives as long as some payload holds it, and disappears on
// its own once every payload has expired or been unloaded, so nothing has to unregister it. The
// whole registry is cleared when the server stops.
//
// Copies of a wand with the same id (creative pick block, cloned stacks) share one mirror: the
// last one to change pushes its values.
public final class WandMirrors {

    //> REGISTRY
    // Wand id to mirror, with weakly held values.

    private static final ConcurrentMap<UUID, LiveWandMirror> MIRRORS = new MapMaker().weakValues().makeMap();

    private WandMirrors() {}

    // The mirror of the wand with this id, created from the given values if no payload holds one.
    public static LiveWandMirror getOrCreate(UUID wandId, WandState state, WandStats stats) {
        Objects.requireNonNull(wandId);
        return MIRRORS.computeIfAbsent(wandId, id -> new LiveWandMirror(state, stats));
    }

    // Updates the mirror of the wand with this id, if any payload still holds it.
    public static void push(UUID wandId, WandState state, WandStats stats) {
        LiveWandMirror mirror = MIRRORS.get(wandId);
        if (mirror != null) {
            mirror.update(state, stats);
        }
    }

    // Forgets every mirror. Called when the server stops.
    public static void clear() {
        MIRRORS.clear();
    }
}
