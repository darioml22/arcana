package com.arcana.mod.interaction;

import com.arcana.mod.effectstats.ExplosionStats;
import com.arcana.mod.effectstats.ProjectileStats;

// Everything a spell can do to the world or ask about it. Cards and the engine only reach the world
// through this interface, so the engine does not depend on Minecraft's world API and tests can
// replace the world with a recording fake. Every operation acts from the caster.
public interface SpellWorld {

    //> EFFECTS
    // One operation per kind of effect, with the stats already resolved from the modifiers.

    // Launches a spell projectile from the caster, in the direction it is looking.
    void launchProjectile(ProjectileStats stats);

    // Creates an explosion at the caster's position. It never destroys blocks.
    void explode(ExplosionStats stats);


    //> QUERIES
    // Facts about the world that conditional cards depend on.

    boolean isCasterOnFire();
}
