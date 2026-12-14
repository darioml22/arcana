package com.arcana.mod.card;

// Spell stats that modifier cards can change. Each effect card declares the ones it supports.
public enum SpellStat {

    //> STATS
    // RANGE is declared but no effect supports it yet. LIFETIME is the maximum time a spell lasts
    // before it expires, in seconds. SPREAD is how far each projectile of a volley may stray from
    // the aim, and ACCELERATION how much speed a projectile gains per tick.

    DAMAGE, SPEED, FIRE_SECONDS, GRAVITY, RADIUS, RANGE, LIFETIME, SPREAD, ACCELERATION
}
