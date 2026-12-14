package com.arcana.mod.engine;

import java.util.Objects;
import java.util.Optional;

import com.arcana.mod.effectstats.BlockStats;
import com.arcana.mod.effectstats.ExplosionStats;
import com.arcana.mod.effectstats.ProjectileKind;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.effectstats.SummonStats;
import com.arcana.mod.interaction.SpellWorld;

// World used while a payload is being captured during a cast. The block is only read there to
// validate it and pay for it, so its effects are dropped: they happen later, when the payload is
// cast. Queries still reach the world outside, so conditions see the caster of the cast.
final class SilentSpellWorld implements SpellWorld {

    //> OUTER WORLD
    // The world the capture started from, which answers the queries.

    private final SpellWorld outer;

    SilentSpellWorld(SpellWorld outer) {
        this.outer = Objects.requireNonNull(outer);
    }


    //> EFFECTS
    // Dropped.

    @Override
    public void launchProjectile(ProjectileKind kind, ProjectileStats stats, Optional<SpellPayload> payload) {}

    @Override
    public void explode(ExplosionStats stats) {}

    @Override
    public void placeBlock(BlockStats stats) {}

    @Override
    public void breakBlock(BlockStats stats) {}

    @Override
    public void summonTurret(SummonStats stats, SpellPayload payload, float mana) {}


    //> QUERIES
    // Answered by the outer world.

    @Override
    public boolean isCasterOnFire() {
        return outer.isCasterOnFire();
    }
}
