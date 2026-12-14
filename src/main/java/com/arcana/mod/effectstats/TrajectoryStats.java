package com.arcana.mod.effectstats;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import com.arcana.mod.card.SpellModifier;
import com.arcana.mod.card.SpellTag;

// How a projectile's path bends, resolved from the copies of the trajectory tags its effect
// accepted. Each copy adds strength, up to a cap; the shape of each movement (ranges, delays,
// radius) is fixed.
//
// homingDegreesPerTick: how far the projectile turns towards its target each tick (0: no homing)
// homingTargets: the kinds of entity it may turn towards
// waveAmplitude: how far it sways to each side of its path, in blocks (0: no wave)
// boomerangDegreesPerTick: how far it turns back towards its caster each tick, once it starts
// returning (0: no boomerang)
// orbitSeconds: how long it circles its caster before leaving along the tangent (0: no orbit)
public record TrajectoryStats(float homingDegreesPerTick, Set<HomingTarget> homingTargets, float waveAmplitude,
                              float boomerangDegreesPerTick, float orbitSeconds) {

    //> STRENGTH
    // What each copy of a tag adds, and the caps that hold however many copies there are.

    public static final float HOMING_DEGREES_PER_COPY = 4F;
    public static final float MAX_HOMING_DEGREES = 30F;
    public static final float WAVE_AMPLITUDE_PER_COPY = 0.5F;
    public static final float MAX_WAVE_AMPLITUDE = 3F;
    public static final float BOOMERANG_DEGREES_PER_COPY = 6F;
    public static final float MAX_BOOMERANG_DEGREES = 30F;
    // The orbit is also bounded by the projectile's lifetime, whose cap is used here.
    public static final float ORBIT_SECONDS_PER_COPY = 10F;


    //> SHAPE
    // Fixed geometry and timing of each movement.

    // Homing looks for the nearest valid target within this range and cone ahead of the
    // projectile (half angle, to each side), searching at most once every interval and only while
    // it has no valid target.
    public static final double HOMING_RANGE = 16.0;
    public static final double HOMING_CONE_HALF_ANGLE_DEGREES = 45.0;
    public static final int HOMING_SEARCH_INTERVAL_TICKS = 10;
    // Time of one full sway of the wave, side to side and back.
    public static final int WAVE_PERIOD_TICKS = 20;
    // Time a boomerang flies before it starts to turn back.
    public static final float BOOMERANG_DELAY_SECONDS = 3F;
    // Distance from the caster at which the projectile orbits.
    public static final double ORBIT_RADIUS = 3.0;


    //> CONSTRUCTION
    // The base trajectory of every projectile, and the resolution from tag copies.

    // A straight path: no tag bends it.
    public static final TrajectoryStats NONE = new TrajectoryStats(0F, Set.of(), 0F, 0F, 0F);

    // Kind of target of each homing tag.
    private static final Map<SpellTag, HomingTarget> HOMING_TAGS = Map.of(
            SpellTag.HOMING_UNDEAD, HomingTarget.UNDEAD,
            SpellTag.HOMING_PLAYERS, HomingTarget.PLAYERS,
            SpellTag.HOMING_CASTER, HomingTarget.CASTER,
            SpellTag.HOMING_ANIMALS, HomingTarget.ANIMALS,
            SpellTag.HOMING_ALL, HomingTarget.ALL,
            SpellTag.HOMING_ARMOR_STANDS, HomingTarget.ARMOR_STANDS);

    public TrajectoryStats {
        homingTargets = Set.copyOf(homingTargets);
    }

    // Every homing tag adds to the same strength, and adds its kind of target.
    public static TrajectoryStats from(SpellModifier mods) {
        int homingCopies = 0;
        Set<HomingTarget> targets = EnumSet.noneOf(HomingTarget.class);
        for (Map.Entry<SpellTag, HomingTarget> homing : HOMING_TAGS.entrySet()) {
            int copies = mods.tagCount(homing.getKey());
            if (copies > 0) {
                homingCopies += copies;
                targets.add(homing.getValue());
            }
        }

        return new TrajectoryStats(
                Math.min(homingCopies * HOMING_DEGREES_PER_COPY, MAX_HOMING_DEGREES),
                targets,
                Math.min(mods.tagCount(SpellTag.WAVE) * WAVE_AMPLITUDE_PER_COPY, MAX_WAVE_AMPLITUDE),
                Math.min(mods.tagCount(SpellTag.BOOMERANG) * BOOMERANG_DEGREES_PER_COPY, MAX_BOOMERANG_DEGREES),
                Math.min(mods.tagCount(SpellTag.ORBIT) * ORBIT_SECONDS_PER_COPY, ProjectileStats.MAX_LIFETIME_SECONDS));
    }
}
