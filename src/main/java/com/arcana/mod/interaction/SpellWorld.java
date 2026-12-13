package com.arcana.mod.interaction;

import java.util.Optional;

import com.arcana.mod.effectstats.ExplosionStats;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.engine.SpellPayload;

// Everything a spell can do to the world or ask about it. Cards and the engine only reach the world
// through this interface, so the engine does not depend on Minecraft's world API and tests can
// replace the world with a recording fake. Every operation acts from the spell's origin: the
// caster for a wand use, or the point where a spell expired for a payload.
public interface SpellWorld {

    //> EFFECTS
    // One operation per kind of effect, with the stats already resolved from the modifiers.

    // Launches a spell projectile from the origin, in the origin's direction. If it carries a
    // payload, the payload is cast where the projectile expires.
    void launchProjectile(ProjectileStats stats, Optional<SpellPayload> payload);

    // Creates an explosion at the origin. It never destroys blocks.
    void explode(ExplosionStats stats);


    //> QUERIES
    // Facts about the caster that conditional cards depend on: the player for a wand use, the
    // expiring spell for a payload.

    boolean isCasterOnFire();
}
