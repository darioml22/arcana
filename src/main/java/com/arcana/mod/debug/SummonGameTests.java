package com.arcana.mod.debug;

import static com.arcana.mod.debug.SpellTestKit.assertMana;
import static com.arcana.mod.debug.SpellTestKit.castPayloadExpect;
import static com.arcana.mod.debug.SpellTestKit.projectile;
import static com.arcana.mod.debug.SpellTestKit.projectileWith;

import java.util.List;

import com.arcana.mod.card.Card;
import com.arcana.mod.debug.RecordingSpellWorld.TurretSummon;
import com.arcana.mod.debug.SpellTestKit.FixedWandMirror;
import com.arcana.mod.debug.SpellTestKit.Wand;
import com.arcana.mod.effectstats.SummonStats;
import com.arcana.mod.engine.CastResult;
import com.arcana.mod.engine.SpellPayload;
import com.arcana.mod.registry.ModCards;
import com.arcana.mod.wand.TurretWand;

import net.minecraft.gametest.framework.GameTestHelper;

// Game tests of Summon and the turret's wand, with a recording world: what the wand pays, the
// payload and mana the turret gets, and how the turret's wand casts.
final class SummonGameTests {

    //> SUMMON
    // The wand pays only Summon; the captured block becomes the turret's payload.

    private SummonGameTests() {}

    // The block after Summon is captured but not paid: the wand only pays Summon (100 - 30), and
    // the turret gets the block from slot 1 with no budget and the wand's 70 mana.
    static void basic(GameTestHelper helper) {
        Card summon = ModCards.SUMMON.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, summon, projectile);
        SpellPayload payload = new SpellPayload(List.of(summon, projectile), 1, false, 100F, 0F, wand.mirror);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 70F,
                new TurretSummon(new SummonStats(0F), payload, 70F));
        helper.succeed();
    }

    // Summon with no block after it summons nothing, but is paid.
    static void noNextBlock(GameTestHelper helper) {
        Card summon = ModCards.SUMMON.get();

        Wand wand = new Wand(helper, 100F, summon);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 70F);
        helper.succeed();
    }

    // A Trigger inside the turret's block is not paid by the wand either, nor the block it
    // captures in turn: only Summon (100 - 30).
    static void blockNotPaid(GameTestHelper helper) {
        Card summon = ModCards.SUMMON.get();
        Card trigger = ModCards.TRIGGER.get();
        Card projectile = ModCards.PROJECTILE.get();
        Card explosion = ModCards.EXPLOSION.get();

        Wand wand = new Wand(helper, 100F, summon, trigger, projectile, explosion);
        SpellPayload payload = new SpellPayload(List.of(summon, trigger, projectile, explosion), 1, false, 100F, 0F,
                wand.mirror);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 70F,
                new TurretSummon(new SummonStats(0F), payload, 70F));
        helper.succeed();
    }

    // Reach moves the turret one block ahead (5 + 30 paid).
    static void withReach(GameTestHelper helper) {
        Card reach = ModCards.REACH.get();
        Card summon = ModCards.SUMMON.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, reach, summon, projectile);
        SpellPayload payload = new SpellPayload(List.of(reach, summon, projectile), 2, false, 100F, 0F, wand.mirror);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 65F,
                new TurretSummon(new SummonStats(1F), payload, 65F));
        helper.succeed();
    }

    // Summon in a Trigger payload: the wand pays Summon as part of the payload (budget 30) but
    // not the block after it (100 - 10 - 5 - 30). On expiry the turret is summoned with the real
    // wand's mana (100), not what is left of the budget.
    static void inPayload(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card projectile = ModCards.PROJECTILE.get();
        Card summon = ModCards.SUMMON.get();
        List<Card> slots = List.of(trigger, projectile, summon, projectile);

        Wand wand = new Wand(helper, 100F, trigger, projectile, summon, projectile);
        SpellPayload payload = new SpellPayload(slots, 2, false, 100F, 30F, wand.mirror);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 55F, projectileWith(payload));
        castPayloadExpect(helper, payload, false, CastResult.CAST_END_OF_WAND, 0F,
                new TurretSummon(new SummonStats(0F), new SpellPayload(slots, 3, false, 100F, 0F, wand.mirror), 100F));
        helper.succeed();
    }


    //> TURRET WAND
    // The turret's copy of the wand: its pace, its mana and when it stops.

    // The turret casts only its block, from its start, every time. Stopping before the end of the
    // wand still counts as the end of a loop, so the next cast waits for the recharge (30 ticks),
    // not the cast delay (10). Mana: 70 - 5, then 65 + 20 x 1.5 s - 5.
    static void turretRhythm(GameTestHelper helper) {
        Card summon = ModCards.SUMMON.get();
        Card projectile = ModCards.PROJECTILE.get();
        Card explosion = ModCards.EXPLOSION.get();
        SpellPayload payload = new SpellPayload(List.of(summon, projectile, explosion), 1, false, 100F, 0F,
                new FixedWandMirror(100F));
        TurretWand turret = TurretWand.of(payload, 70F, 0L);
        RecordingSpellWorld world = new RecordingSpellWorld();

        assertTurretCast(helper, turret, world, 0L, CastResult.CAST, 65F);
        helper.assertFalse(turret.isReadyAt(29L), "the turret is ready before its recharge is over");
        helper.assertTrue(turret.isReadyAt(30L), "the turret is not ready once its recharge is over");
        assertTurretCast(helper, turret, world, 30L, CastResult.CAST, 90F);
        assertEffects(helper, world, projectile(4F, 1.5F, 0F, 0.03F), projectile(4F, 1.5F, 0F, 0.03F));
        helper.succeed();
    }

    // The turret's first failure stops it for good.
    static void turretStopsOnFailure(GameTestHelper helper) {
        SpellPayload payload = new SpellPayload(List.of(ModCards.FAILURE.get()), 0, false, 100F, 0F,
                new FixedWandMirror(100F));
        TurretWand turret = TurretWand.of(payload, 100F, 0L);

        assertTurretCast(helper, turret, new RecordingSpellWorld(), 0L, CastResult.FAILURE_CARD, 0F);
        helper.assertTrue(turret.hasStopped(), "the turret did not stop after a failure");
        helper.assertFalse(turret.isReadyAt(1000L), "a stopped turret is ready to cast");
        helper.succeed();
    }

    // A turret whose block summons another one is the mirror of that payload, so the new turret
    // would lock it. The new turret gets what the first one has left after Summon (70 - 30).
    static void turretSummons(GameTestHelper helper) {
        Card summon = ModCards.SUMMON.get();
        Card projectile = ModCards.PROJECTILE.get();
        List<Card> slots = List.of(summon, summon, projectile);
        SpellPayload payload = new SpellPayload(slots, 1, false, 100F, 0F, new FixedWandMirror(100F));
        TurretWand turret = TurretWand.of(payload, 70F, 0L);
        RecordingSpellWorld world = new RecordingSpellWorld();

        assertTurretCast(helper, turret, world, 0L, CastResult.CAST_END_OF_WAND, 40F);
        assertEffects(helper, world,
                new TurretSummon(new SummonStats(0F), new SpellPayload(slots, 2, false, 100F, 0F, turret), 40F));
        helper.succeed();
    }

    // A locked turret does not cast until its lock is over.
    static void turretLocked(GameTestHelper helper) {
        SpellPayload payload = new SpellPayload(List.of(ModCards.PROJECTILE.get()), 0, false, 100F, 0F,
                new FixedWandMirror(100F));
        TurretWand turret = TurretWand.of(payload, 100F, 0L);

        turret.lockUntil(100L);
        helper.assertFalse(turret.isReadyAt(50L), "a locked turret is ready to cast");
        helper.assertTrue(turret.isReadyAt(100L), "the turret is still locked when its lock is over");
        helper.succeed();
    }

    // Casts the turret once at the given game time and checks the result and its mana after it.
    private static void assertTurretCast(GameTestHelper helper, TurretWand turret, RecordingSpellWorld world,
                                         long gameTime, CastResult expected, float expectedMana) {
        CastResult result = turret.cast(world, gameTime);
        helper.assertTrue(result == expected, "turret cast at " + gameTime + ": expected " + expected + " but got " + result
                + "\n" + String.join("\n", turret.lastTrace()));
        assertMana(helper, "turret after the cast at " + gameTime, turret.manaAt(gameTime), expectedMana);
    }

    // Checks every effect the turret fired so far, in order.
    private static void assertEffects(GameTestHelper helper, RecordingSpellWorld world, Record... expected) {
        helper.assertTrue(world.effects().equals(List.of(expected)),
                "turret effects: expected " + List.of(expected) + " but got " + world.effects());
    }
}
