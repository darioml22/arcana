package com.arcana.mod.debug;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import com.arcana.mod.Arcanamod;
import com.arcana.mod.card.Card;
import com.arcana.mod.debug.RecordingSpellWorld.ProjectileLaunch;
import com.arcana.mod.effectstats.ExplosionStats;
import com.arcana.mod.effectstats.PotionStats;
import com.arcana.mod.effectstats.ProjectileKind;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.effectstats.Reach;
import com.arcana.mod.engine.CastResult;
import com.arcana.mod.engine.ExecutionContext;
import com.arcana.mod.engine.SpellEngine;
import com.arcana.mod.engine.SpellPayload;
import com.arcana.mod.engine.WandMirror;
import com.arcana.mod.wand.WandCooldown;
import com.arcana.mod.wand.WandStats;

import net.minecraft.gametest.framework.GameTestHelper;

// Shared tools of the game tests: a wand that runs the engine the way WandItem does, payload
// casts, assertions and expected effects. Effects go to a RecordingSpellWorld, so every cast also
// checks which effects fired and with what stats. Every cast is logged with "[spell test]".
final class SpellTestKit {

    //> TOLERANCES
    // How close a float must be to its expected value.

    // Max difference accepted between the expected and the actual mana.
    static final float MANA_TOLERANCE = 0.01F;

    private SpellTestKit() {}


    //> EXPECTED EFFECTS
    // Records to compare with what the RecordingSpellWorld recorded.

    // A Projectile launch with the given stats, the rest of the Projectile base stats and no payload.
    static ProjectileLaunch projectile(float damage, float speed, float fireSeconds, float gravity) {
        ProjectileStats base = ProjectileStats.PROJECTILE_BASE;
        return new ProjectileLaunch(ProjectileKind.SPELL,
                new ProjectileStats(damage, speed, fireSeconds, gravity, base.lifetimeSeconds(),
                        base.acceleration(), base.launchSpeedRatio(), base.spreadDegrees(), base.trajectory(),
                        base.range(), base.potions()),
                Optional.empty());
    }

    // A Projectile launch with base stats carrying the given payload.
    static ProjectileLaunch projectileWith(SpellPayload payload) {
        return new ProjectileLaunch(ProjectileKind.SPELL, ProjectileStats.PROJECTILE_BASE, Optional.of(payload));
    }

    // An explosion with the given radius and fire, and the rest of the base stats.
    static ExplosionStats explosion(float radius, float fireSeconds) {
        return new ExplosionStats(radius, fireSeconds, ExplosionStats.BASE_DAMAGE, Reach.BASE_RANGE, PotionStats.NONE);
    }

    // A launch of the given kind with the given stats and payload.
    static ProjectileLaunch launch(ProjectileKind kind, ProjectileStats stats, Optional<SpellPayload> payload) {
        return new ProjectileLaunch(kind, stats, payload);
    }


    //> WAND
    // Runs the engine the way WandItem does, without an item stack and with a recording world.

    // A real wand that always has the same mana, standing in for the live mirror. Being a record,
    // two with the same mana are equal, so expected payloads can be compared with the real ones.
    // Its stats are WandStats.DEFAULT, and it is never locked: locking it does nothing, since the
    // lock is checked by the real world, not by the engine.
    record FixedWandMirror(float mana) implements WandMirror {
        @Override
        public float manaAt(long gameTime) {
            return mana;
        }

        @Override
        public float manaRegenPerSecond() { return WandStats.DEFAULT.manaRegen(); }

        @Override
        public int castDelayTicks() { return WandStats.DEFAULT.castDelay(); }

        @Override
        public int rechargeTicks() { return WandStats.DEFAULT.rechargeTime(); }

        @Override
        public boolean isLockedAt(long gameTime) { return false; }

        @Override
        public void lockUntil(long gameTime) {}
    }

    // Mimics what WandItem persists between uses: focus, direction, mana and the recharge
    // accumulated in the loop. Cooldowns are computed with WandStats.DEFAULT.
    static final class Wand {
        private final GameTestHelper helper;
        final RecordingSpellWorld world = new RecordingSpellWorld();
        // The real wand as its payloads see it: full, like a wand that is not used again
        final WandMirror mirror;
        private final List<Card> cards;
        private final float maxMana;
        float mana;
        private int focus = 0;
        private boolean reversed = false;
        int loopRecharge = 0;
        private int lastCooldown = 0;
        private int castNumber = 0;

        Wand(GameTestHelper helper, float maxMana, Card... cards) {
            this.helper = helper;
            this.cards = Arrays.asList(cards);
            this.maxMana = maxMana;
            this.mana = maxMana;
            this.mirror = new FixedWandMirror(maxMana);
        }

        // Casts once, keeps the resulting state and asserts the result, focus, direction, mana
        // (within MANA_TOLERANCE) and the effects fired, in order. Every cast is logged with its
        // effects and trace, whether it passes or fails.
        void castExpect(CastResult expected, int expectedFocus, boolean expectedReversed, float expectedMana,
                        Record... expectedEffects) {
            castNumber++;
            world.clear();
            ExecutionContext ctx = new ExecutionContext(cards, world, mirror, maxMana, mana, focus, reversed, loopRecharge);
            CastResult result = SpellEngine.cast(ctx);
            focus = ctx.getFocus();
            reversed = ctx.isReversed();
            mana = ctx.getMana();
            lastCooldown = WandCooldown.cooldown(result, WandStats.DEFAULT, ctx.getCastDelayTicks(), ctx.getLoopRechargeTicks());
            loopRecharge = WandCooldown.nextLoopRecharge(result, ctx.getLoopRechargeTicks());

            String where = describe(cards) + " cast #" + castNumber + ": ";
            String trace = " | trace: " + String.join(" / ", ctx.getTrace());
            assertOutcome(helper, where, ctx, result, world, expected, expectedMana, expectedEffects);
            helper.assertTrue(focus == expectedFocus, where + "expected focus " + expectedFocus + " but got " + focus + trace);
            helper.assertTrue(reversed == expectedReversed, where + "expected reversed=" + expectedReversed + trace);
        }

        // Checks the cooldown WandItem would apply after the last cast.
        void assertCooldown(int expectedTicks) {
            assertTicks(helper, describe(cards) + " cast #" + castNumber + " cooldown", lastCooldown, expectedTicks);
        }
    }


    //> PAYLOADS
    // Casting a captured payload as it would be cast on expiry.

    // Casts a payload as a projectile expiring would, with a recording world as the expiring
    // projectile (on fire or not), and asserts the result, the mana left of its budget and the
    // effects fired.
    static void castPayloadExpect(GameTestHelper helper, SpellPayload payload, boolean casterOnFire,
                                  CastResult expected, float expectedMana, Record... expectedEffects) {
        RecordingSpellWorld world = new RecordingSpellWorld();
        world.setCasterOnFire(casterOnFire);
        ExecutionContext ctx = payload.createContext(world, 0L);
        CastResult result = SpellEngine.cast(ctx);

        String where = describe(payload.slots()) + " payload from slot " + payload.focus()
                + (casterOnFire ? " (caster on fire)" : "") + ": ";
        assertOutcome(helper, where, ctx, result, world, expected, expectedMana, expectedEffects);
    }


    //> ASSERTIONS
    // Checks shared by the tests, logged as "[spell test]" lines.

    // Checks a mana value within MANA_TOLERANCE.
    static void assertMana(GameTestHelper helper, String what, float actual, float expected) {
        helper.assertTrue(Math.abs(actual - expected) < MANA_TOLERANCE, what + ": expected mana " + expected + " but got " + actual);
        Arcanamod.LOGGER.info("[spell test] {}: mana {}", what, Card.formatMana(actual));
    }

    // Checks a value in ticks exactly.
    static void assertTicks(GameTestHelper helper, String what, int actual, int expected) {
        helper.assertTrue(actual == expected, what + ": expected " + expected + " ticks but got " + actual);
        Arcanamod.LOGGER.info("[spell test] {}: {} ticks", what, actual);
    }

    // Shared assertions and log of a cast: result, mana (within MANA_TOLERANCE) and effects. The
    // trace goes in every assertion message and in the log.
    private static void assertOutcome(GameTestHelper helper, String where, ExecutionContext ctx, CastResult result,
                                      RecordingSpellWorld world, CastResult expected, float expectedMana,
                                      Record... expectedEffects) {
        float mana = ctx.getMana();
        List<Record> effects = world.effects();
        String trace = " | trace: " + String.join(" / ", ctx.getTrace());
        helper.assertTrue(result == expected, where + "expected " + expected + " but got " + result + trace);
        helper.assertTrue(Math.abs(mana - expectedMana) < MANA_TOLERANCE, where + "expected mana " + expectedMana + " but got " + mana + trace);
        helper.assertTrue(effects.equals(List.of(expectedEffects)),
                where + "expected effects " + List.of(expectedEffects) + " but got " + effects + trace);

        Arcanamod.LOGGER.info("[spell test] {}{} -> focus {}{}, mana {}", where, result, ctx.getFocus(),
                ctx.isReversed() ? " (reversed)" : "", Card.formatMana(mana));
        Arcanamod.LOGGER.info("[spell test]     effects: {}", effects);
        for (String line : ctx.getTrace()) {
            Arcanamod.LOGGER.info("[spell test]     {}", line);
        }
    }

    // A loadout as text, for assertion messages and logs.
    private static String describe(List<Card> cards) {
        return cards.stream().map(c -> c == null ? "empty" : c.getCardName()).toList().toString();
    }
}
