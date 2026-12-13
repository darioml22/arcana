package com.arcana.mod.debug;

import java.util.ArrayList;
import java.util.List;

import com.arcana.mod.effectstats.ExplosionStats;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.interaction.SpellWorld;

// SpellWorld for tests: records every effect instead of touching the world, and lets the test set
// the answers to queries. Lets the game tests check which effects fired and with what stats.
public final class RecordingSpellWorld implements SpellWorld {

    //> RECORDED EFFECTS
    // The stats of every effect, in the order they fired: ProjectileStats for each launch and
    // ExplosionStats for each explosion.

    private final List<Record> effects = new ArrayList<>();

    @Override
    public void launchProjectile(ProjectileStats stats) {
        effects.add(stats);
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
