package com.arcana.mod.debug;

import static com.arcana.mod.debug.SpellTestKit.castPayloadExpect;
import static com.arcana.mod.debug.SpellTestKit.launch;
import static com.arcana.mod.debug.SpellTestKit.projectile;
import static com.arcana.mod.debug.SpellTestKit.projectileWith;

import java.util.List;
import java.util.Optional;

import com.arcana.mod.card.Card;
import com.arcana.mod.debug.RecordingSpellWorld.ProjectileLaunch;
import com.arcana.mod.debug.SpellTestKit.Wand;
import com.arcana.mod.effectstats.ProjectileKind;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.engine.CastResult;
import com.arcana.mod.engine.SpellPayload;
import com.arcana.mod.registry.ModCards;

import net.minecraft.gametest.framework.GameTestHelper;

// Game tests of the Shotgun and Missile effects and Narrow shot, with a recording world: which
// projectiles are launched, with what stats, and how Trigger is paid once per pellet.
final class ProjectileGameTests {

    //> SHOTGUN
    // Three pellets per cast, and the spread that Narrow shot halves.

    private ProjectileGameTests() {}

    // Three pellets with the pellet base stats (15 paid).
    static void shotgun(GameTestHelper helper) {
        Card shotgun = ModCards.SHOTGUN.get();

        Wand wand = new Wand(helper, 100F, shotgun);
        ProjectileLaunch pellet = launch(ProjectileKind.PELLET, ProjectileStats.PELLET_BASE, Optional.empty());
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 85F, pellet, pellet, pellet);
        helper.succeed();
    }

    // Narrow shot halves the spread (10 -> 5); 5 + 15 paid.
    static void narrowShot(GameTestHelper helper) {
        Card narrow = ModCards.NARROW_SHOT.get();
        Card shotgun = ModCards.SHOTGUN.get();

        Wand wand = new Wand(helper, 100F, narrow, shotgun);
        ProjectileStats base = ProjectileStats.PELLET_BASE;
        ProjectileLaunch pellet = launch(ProjectileKind.PELLET, new ProjectileStats(base.damage(), base.speed(),
                base.fireSeconds(), base.gravity(), base.lifetimeSeconds(), base.acceleration(),
                base.launchSpeedRatio(), 5F, base.trajectory(), base.range(), base.potions()),
                Optional.empty());
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 80F, pellet, pellet, pellet);
        helper.succeed();
    }

    // Projectile has no spread: Narrow shot is discarded but paid (5 + 5).
    static void narrowShotOnProjectile(GameTestHelper helper) {
        Card narrow = ModCards.NARROW_SHOT.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, narrow, projectile);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 90F,
                projectile(4F, 1.5F, 0F, 0.03F));
        helper.succeed();
    }


    //> TRIGGER ON A VOLLEY
    // The wand pays the payload once per pellet, card by card; each pellet carries a budget of one.

    // Trigger + Shotgun (25), then the payload's Projectile paid 3 times (15). The three pellets
    // carry the same payload, with a budget of 5, which casts a projectile on expiry.
    static void shotgunTrigger(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card shotgun = ModCards.SHOTGUN.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, trigger, shotgun, projectile);
        SpellPayload payload = new SpellPayload(List.of(trigger, shotgun, projectile), 2, false, 100F, 5F, wand.mirror);
        ProjectileLaunch pellet = launch(ProjectileKind.PELLET, ProjectileStats.PELLET_BASE, Optional.of(payload));
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 60F, pellet, pellet, pellet);
        castPayloadExpect(helper, payload, false, CastResult.CAST_END_OF_WAND, 0F,
                projectile(4F, 1.5F, 0F, 0.03F));
        helper.succeed();
    }

    // After Trigger + Shotgun (25) the wand keeps 65, less than Explosion paid 3 times (75): the
    // wand fails on reading Explosion and nothing is launched.
    static void shotgunTriggerNoMana(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card shotgun = ModCards.SHOTGUN.get();
        Card explosion = ModCards.EXPLOSION.get();

        Wand wand = new Wand(helper, 90F, trigger, shotgun, explosion);
        wand.castExpect(CastResult.FAILURE_NO_MANA, 0, false, 0F);
        helper.succeed();
    }

    // Nested volleys multiply: the outer block (25) once, the inner Trigger + Shotgun (25) 3 times
    // and the last Projectile (5) 9 times: 25 + 75 + 45 = 145. The outer payload's budget is what
    // one copy pays for its block: 25 + 5 x 3 = 40; the inner one's, 5. On expiry the outer
    // payload launches three pellets carrying the inner payload.
    static void nestedShotgunTrigger(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card shotgun = ModCards.SHOTGUN.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 1000F, trigger, shotgun, trigger, shotgun, projectile);
        List<Card> slots = List.of(trigger, shotgun, trigger, shotgun, projectile);
        SpellPayload outer = new SpellPayload(slots, 2, false, 1000F, 40F, wand.mirror);
        SpellPayload inner = new SpellPayload(slots, 4, false, 1000F, 5F, wand.mirror);
        ProjectileLaunch outerPellet = launch(ProjectileKind.PELLET, ProjectileStats.PELLET_BASE, Optional.of(outer));
        ProjectileLaunch innerPellet = launch(ProjectileKind.PELLET, ProjectileStats.PELLET_BASE, Optional.of(inner));
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 855F, outerPellet, outerPellet, outerPellet);
        castPayloadExpect(helper, outer, false, CastResult.CAST_END_OF_WAND, 0F, innerPellet, innerPellet, innerPellet);
        helper.succeed();
    }


    //> MISSILE
    // One accelerating projectile, which carries payloads like Projectile.

    // A missile with the missile base stats (20 paid).
    static void missile(GameTestHelper helper) {
        Card missile = ModCards.MISSILE.get();

        Wand wand = new Wand(helper, 100F, missile);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 80F,
                launch(ProjectileKind.MISSILE, ProjectileStats.MISSILE_BASE, Optional.empty()));
        helper.succeed();
    }

    // Trigger + Missile (30), then the payload's Projectile (5), carried by the missile.
    static void missileTrigger(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card missile = ModCards.MISSILE.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, trigger, missile, projectile);
        SpellPayload payload = new SpellPayload(List.of(trigger, missile, projectile), 2, false, 100F, 5F, wand.mirror);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 65F,
                launch(ProjectileKind.MISSILE, ProjectileStats.MISSILE_BASE, Optional.of(payload)));
        castPayloadExpect(helper, payload, false, CastResult.CAST_END_OF_WAND, 0F,
                projectile(4F, 1.5F, 0F, 0.03F));
        helper.succeed();
    }
}
