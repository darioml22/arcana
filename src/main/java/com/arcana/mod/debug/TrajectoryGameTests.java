package com.arcana.mod.debug;

import static com.arcana.mod.debug.SpellTestKit.launch;
import static com.arcana.mod.debug.SpellTestKit.projectileWith;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.arcana.mod.card.Card;
import com.arcana.mod.card.SpellModifier;
import com.arcana.mod.debug.RecordingSpellWorld.ProjectileLaunch;
import com.arcana.mod.debug.SpellTestKit.Wand;
import com.arcana.mod.effectstats.ExplosionStats;
import com.arcana.mod.effectstats.HomingTarget;
import com.arcana.mod.effectstats.ProjectileKind;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.effectstats.TrajectoryStats;
import com.arcana.mod.engine.CastResult;
import com.arcana.mod.engine.SpellPayload;
import com.arcana.mod.registry.ModCards;

import net.minecraft.gametest.framework.GameTestHelper;

// Game tests of the trajectory tags, with a recording world: how tag copies add up into the
// trajectory each projectile is launched with, the caps, and the limit that keeps Trigger at one.
final class TrajectoryGameTests {

    //> COPIES
    // Copies of a tag add strength; homing tags of different kinds also add their targets.

    private TrajectoryGameTests() {}

    // Two Homing (undead): 2 x 4 = 8 degrees per tick (10 + 10 + 5 paid).
    static void copiesAddUp(GameTestHelper helper) {
        Card homing = ModCards.HOMING_UNDEAD.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, homing, homing, projectile);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 75F,
                spellWith(new TrajectoryStats(8F, Set.of(HomingTarget.UNDEAD), 0F, 0F, 0F)));
        helper.succeed();
    }

    // Homing (undead) and Homing (animals) share one strength (8) and both kinds of target.
    static void homingKindsCombine(GameTestHelper helper) {
        Card undead = ModCards.HOMING_UNDEAD.get();
        Card animals = ModCards.HOMING_ANIMALS.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, undead, animals, projectile);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 75F,
                spellWith(new TrajectoryStats(8F, Set.of(HomingTarget.UNDEAD, HomingTarget.ANIMALS), 0F, 0F, 0F)));
        helper.succeed();
    }

    // Two Orbit on Shotgun: each of the three pellets orbits 2 x 10 = 20 s (10 + 10 + 15 paid).
    static void orbitOnShotgun(GameTestHelper helper) {
        Card orbit = ModCards.ORBIT.get();
        Card shotgun = ModCards.SHOTGUN.get();

        Wand wand = new Wand(helper, 100F, orbit, orbit, shotgun);
        ProjectileLaunch pellet = launch(ProjectileKind.PELLET,
                ProjectileStats.PELLET_BASE.withTrajectory(new TrajectoryStats(0F, Set.of(), 0F, 0F, 20F)),
                Optional.empty());
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 65F, pellet, pellet, pellet);
        helper.succeed();
    }

    // Wave and Boomerang on Missile: amplitude 0.5 and 6 degrees per tick (5 + 10 + 20 paid).
    static void waveAndBoomerangOnMissile(GameTestHelper helper) {
        Card wave = ModCards.WAVE.get();
        Card boomerang = ModCards.BOOMERANG.get();
        Card missile = ModCards.MISSILE.get();

        Wand wand = new Wand(helper, 100F, wave, boomerang, missile);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 65F, launch(ProjectileKind.MISSILE,
                ProjectileStats.MISSILE_BASE.withTrajectory(new TrajectoryStats(0F, Set.of(), 0.5F, 6F, 0F)),
                Optional.empty()));
        helper.succeed();
    }


    //> LIMITS
    // Caps on strength for the trajectory tags, and a limit of one copy for Trigger.

    // Nine Homing (armor stands) would turn 36 degrees, capped at 30; seven Wave would sway 3.5,
    // capped at 3; six Boomerang would turn 36, capped at 30. All copies are paid:
    // 45 + 35 + 60 + 5 = 145 of 300.
    static void trajectoryCaps(GameTestHelper helper) {
        Card stands = ModCards.HOMING_ARMOR_STANDS.get();
        Card wave = ModCards.WAVE.get();
        Card boomerang = ModCards.BOOMERANG.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 300F,
                stands, stands, stands, stands, stands, stands, stands, stands, stands,
                wave, wave, wave, wave, wave, wave, wave,
                boomerang, boomerang, boomerang, boomerang, boomerang, boomerang,
                projectile);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 155F,
                spellWith(new TrajectoryStats(30F, Set.of(HomingTarget.ARMOR_STANDS), 3F, 30F, 0F)));
        helper.succeed();
    }

    // Two Trigger count as one, but both are paid (10 + 10 + 5): a single payload, with the next
    // Projectile (budget 5).
    static void triggerCountsOnce(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, trigger, trigger, projectile, projectile);
        SpellPayload payload = new SpellPayload(List.of(trigger, trigger, projectile, projectile), 3, false, 100F, 5F,
                wand.mirror);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 70F, projectileWith(payload));
        helper.succeed();
    }

    // Explosion supports no trajectory tag: they are discarded, but paid (5 + 10 + 25).
    static void tagsOnExplosion(GameTestHelper helper) {
        Card wave = ModCards.WAVE.get();
        Card orbit = ModCards.ORBIT.get();
        Card explosion = ModCards.EXPLOSION.get();

        Wand wand = new Wand(helper, 100F, wave, orbit, explosion);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 60F, ExplosionStats.from(new SpellModifier()));
        helper.succeed();
    }


    //> HELPERS
    // Expected launches.

    // A Projectile launch with base stats and the given trajectory, without payload.
    private static ProjectileLaunch spellWith(TrajectoryStats trajectory) {
        return launch(ProjectileKind.SPELL, ProjectileStats.PROJECTILE_BASE.withTrajectory(trajectory), Optional.empty());
    }
}
