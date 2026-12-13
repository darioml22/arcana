package com.arcana.mod.debug;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.arcana.mod.effectstats.ExplosionStats;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.engine.SpellPayload;
import com.arcana.mod.interaction.SpellWorld;

// SpellWorld for tests: records every effect instead of touching the world, and lets the test set
// the answers to queries. Lets the game tests check which effects fired, with what stats and, for
// projectiles, with what payload.
public final class RecordingSpellWorld implements SpellWorld {

    //> RECORDED EFFECTS
    // Every effect in the order it fired: a ProjectileLaunch for each launch and the
    // ExplosionStats of each explosion.

    // A recorded launch: the projectile's stats and the payload it carries, if any.
    public record ProjectileLaunch(ProjectileStats stats, Optional<SpellPayload> payload) {}

    private final List<Record> effects = new ArrayList<>();

    @Override
    public void launchProjectile(ProjectileStats stats, Optional<SpellPayload> payload) {
        effects.add(new ProjectileLaunch(stats, payload));
    }

    @Override
    public void explode(ExplosionStats stats) {
        effects.add(stats);
    }

    public List<Record> effects() {
        return List.copyOf(effects);
    }

    // Forgets the recorded effects, so each cast can be checked on its own.
    public void clear() {
        effects.clear();
    }


    //> QUERIES
    // Answers chosen by the test.

    private boolean casterOnFire = false;

    public void setCasterOnFire(boolean onFire) {
        this.casterOnFire = onFire;
    }

    @Override
    public boolean isCasterOnFire() {
        return casterOnFire;
    }
}
