package com.arcana.mod.debug;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.arcana.mod.effectstats.BlockStats;
import com.arcana.mod.effectstats.ExplosionStats;
import com.arcana.mod.effectstats.ProjectileKind;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.effectstats.SummonStats;
import com.arcana.mod.engine.SpellPayload;
import com.arcana.mod.interaction.SpellWorld;

// SpellWorld for tests: records every effect instead of touching the world, and lets the test set
// the answers to queries. Lets the game tests check which effects fired, with what stats and, for
// projectiles, with what payload.
public final class RecordingSpellWorld implements SpellWorld {

    //> RECORDED EFFECTS
    // Every effect in the order it fired: a ProjectileLaunch for each launch, the ExplosionStats of
    // each explosion, a BlockPlacement or BlockBreak for each block effect and a TurretSummon for
    // each turret.

    // A recorded launch: the projectile's kind, its stats and the payload it carries, if any.
    public record ProjectileLaunch(ProjectileKind kind, ProjectileStats stats, Optional<SpellPayload> payload) {}

    // A recorded Place cobblestone, with its stats.
    public record BlockPlacement(BlockStats stats) {}

    // A recorded Break block, with its stats.
    public record BlockBreak(BlockStats stats) {}

    // A recorded Summon: its stats, the payload the turret casts and the mana it starts with.
    public record TurretSummon(SummonStats stats, SpellPayload payload, float mana) {}

    private final List<Record> effects = new ArrayList<>();

    @Override
    public void launchProjectile(ProjectileKind kind, ProjectileStats stats, Optional<SpellPayload> payload) {
        effects.add(new ProjectileLaunch(kind, stats, payload));
    }

    @Override
    public void explode(ExplosionStats stats) {
        effects.add(stats);
    }

    @Override
    public void placeBlock(BlockStats stats) {
        effects.add(new BlockPlacement(stats));
    }

    @Override
    public void breakBlock(BlockStats stats) {
        effects.add(new BlockBreak(stats));
    }

    @Override
    public void summonTurret(SummonStats stats, SpellPayload payload, float mana) {
        effects.add(new TurretSummon(stats, payload, mana));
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
