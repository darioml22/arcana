package com.arcana.mod.interaction;

import java.util.Optional;

import com.arcana.mod.effectstats.BlockStats;
import com.arcana.mod.effectstats.ExplosionStats;
import com.arcana.mod.effectstats.ProjectileKind;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.effectstats.SummonStats;
import com.arcana.mod.engine.SpellPayload;

// Everything a spell can do to the world or ask about it. Cards and the engine only reach the world
// through this interface, so the engine does not depend on Minecraft's world API and tests can
// replace the world with a recording fake. Every operation acts from the spell's origin: the
// caster for a wand use, or the point where a spell expired for a payload, moved ahead by the
// effect's range.
public interface SpellWorld {

    //> EFFECTS
    // One operation per kind of effect, with the stats already resolved from the modifiers.

    // Launches a spell projectile of the given kind from the origin, in the origin's direction,
    // strayed by its spread. If it carries a payload, the payload is cast where it expires.
    void launchProjectile(ProjectileKind kind, ProjectileStats stats, Optional<SpellPayload> payload);

    // Creates an explosion at the origin. It never destroys blocks, and gives its potion effects to
    // every living entity it reaches.
    void explode(ExplosionStats stats);

    // Places a cobblestone block at the origin, if the block there can be replaced, even with an
    // entity inside it.
    void placeBlock(BlockStats stats);

    // Breaks the block at the origin, dropping its items, unless it is air, a liquid or unbreakable.
    // A payload of a spell that expired against a block, with no range, breaks that block.
    void breakBlock(BlockStats stats);

    // Summons a turret at the origin, looking in the origin's direction, that casts the payload's
    // block again and again with a copy of the summoning wand: the given mana and the wand's stats.
    // The summoning wand (the payload's) is locked while the turret lives; if it is already locked,
    // nothing is summoned.
    void summonTurret(SummonStats stats, SpellPayload payload, float mana);


    //> QUERIES
    // Facts about the caster that conditional cards depend on: the player for a wand use, the
    // expiring spell for a payload.

    boolean isCasterOnFire();
}
