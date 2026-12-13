package com.arcana.mod.debug;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import com.arcana.mod.Arcanamod;
import com.arcana.mod.card.Card;
import com.arcana.mod.debug.RecordingSpellWorld.ProjectileLaunch;
import com.arcana.mod.effectstats.ExplosionStats;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.engine.CastResult;
import com.arcana.mod.engine.ExecutionContext;
import com.arcana.mod.engine.SpellEngine;
import com.arcana.mod.engine.SpellPayload;
import com.arcana.mod.registry.ModCards;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// Game tests for the spell engine: example loadouts and edge cases built from the registered
// cards, checked over one or more consecutive casts. Effects go to a RecordingSpellWorld, so each
// cast also checks which effects fired and with what stats. Payloads captured by Trigger are also
// cast as they would be on expiry. Run with ./gradlew runGameTestServer.
public final class SpellEngineGameTests {

    //> REGISTRATION
    // The test function is registered like any other game object, then bound to a test in
    // RegisterGameTestsEvent.

    // Ticks the test may run before it times out, and ticks of setup before it starts.
    private static final int TIMEOUT_TICKS = 100;
    private static final int SETUP_TICKS = 0;

    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
            DeferredRegister.create(Registries.TEST_FUNCTION, Arcanamod.MODID);

    public static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> ENGINE_EXAMPLES =
            TEST_FUNCTIONS.register("spell_engine_examples", () -> SpellEngineGameTests::engineExamples);

    private SpellEngineGameTests() {}

    // Binds the test function to a test with an empty environment and the vanilla "empty" structure.
    // TestData arguments: environment, structure, max ticks, setup ticks, required.
    public static void registerTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(
                Identifier.fromNamespaceAndPath(Arcanamod.MODID, "default"),
                new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(
                Identifier.fromNamespaceAndPath(Arcanamod.MODID, "spell_engine_examples"),
                new FunctionGameTestInstance(ENGINE_EXAMPLES.getKey(),
                        new TestData<>(environment, Identifier.withDefaultNamespace("empty"), TIMEOUT_TICKS, SETUP_TICKS, true)));
    }


    //> TEST BODY
    // All scenarios run in this single test, so the first failing assertion stops the rest.

    // Each scenario builds a Wand and checks one or more consecutive casts. Expected mana values
    // follow the card costs declared in ModCards, and expected effects the base stats in
    // ProjectileStats and ExplosionStats.
    private static void engineExamples(GameTestHelper helper) {
        Card fire = ModCards.FIRE.get();
        Card heavy = ModCards.HEAVY.get();
        Card projectile = ModCards.PROJECTILE.get();
        Card explosion = ModCards.EXPLOSION.get();
        Card skip = ModCards.SKIP.get();
        Card restart = ModCards.RESTART.get();
        Card backwards = ModCards.BACKWARDS.get();
        Card highCost = ModCards.CAST_IF_HIGH_COST.get();
        Card onFire = ModCards.CAST_IF_ON_FIRE.get();
        Card trigger = ModCards.TRIGGER.get();

        // Basic example: Fire and Heavy go to the stack, Projectile fires with both
        Wand basic = new Wand(helper, 100F, fire, heavy, projectile);
        basic.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 70F,
                projectile(8F, 0.75F, 5F, 0.03F));

        // Empty slot example: the empty slot is ignored
        Wand empty = new Wand(helper, 100F, fire, null, projectile);
        empty.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 85F,
                projectile(4F, 1.5F, 5F, 0.03F));

        // Logic example: Heavy, CIHC false -> Skip skipped, Restart,
        // Heavy, CIHC true -> Skip skips Restart, Fire, Projectile. Paid 15+5+15+10+5 = 50
        Wand logic = new Wand(helper, 60F, heavy, highCost, skip, restart, fire, projectile);
        logic.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 10F,
                projectile(16F, 0.375F, 5F, 0.03F));

        // Skip + Backwards, resumed over several casts (focus/direction/mana persisted between them)
        Wand back = new Wand(helper, 100F, skip, explosion, heavy, projectile, backwards);
        back.castExpect(CastResult.CAST, 4, false, 80F,           // Skip skips Explosion, Heavy + Projectile
                projectile(8F, 0.75F, 0F, 0.03F));
        back.castExpect(CastResult.CAST, 2, true, 70F,            // Backwards, Projectile again
                projectile(4F, 1.5F, 0F, 0.03F));
        back.castExpect(CastResult.CAST, 0, true, 30F,            // Heavy (unsupported) + Explosion
                new ExplosionStats(2F, 0F));
        back.castExpect(CastResult.END_OF_WAND, 0, false, 30F);   // Skip has nothing to skip, end of wand

        // Cast if on fire: skips Explosion while not burning, casts it while burning
        Wand burning = new Wand(helper, 100F, onFire, explosion, projectile);
        burning.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 95F,
                projectile(4F, 1.5F, 0F, 0.03F));
        burning.world.setCasterOnFire(true);
        burning.castExpect(CastResult.CAST, 2, false, 70F,
                new ExplosionStats(2F, 0F));

        // Infinite loop paid with mana: Heavy+Restart costs 20 per lap, the 6th Heavy can't be paid
        Wand drain = new Wand(helper, 100F, heavy, restart);
        drain.castExpect(CastResult.FAILURE_NO_MANA, 0, false, 0F);

        // Infinite loop with plenty of mana: stopped by the execution limit
        Wand endless = new Wand(helper, 1_000_000F, restart);
        endless.castExpect(CastResult.FAILURE_EXECUTION_LIMIT, 0, false, 0F);

        // Modifiers without an effect: discarded at the end, nothing paid
        Wand noEffect = new Wand(helper, 100F, fire);
        noEffect.castExpect(CastResult.END_OF_WAND, 0, false, 100F);

        // Not enough mana for the whole spell block
        Wand poor = new Wand(helper, 100F, fire, projectile);
        poor.mana = 12F;
        poor.castExpect(CastResult.FAILURE_NO_MANA, 0, false, 0F);

        // No cards at all
        Wand nothing = new Wand(helper, 100F, null, null);
        nothing.castExpect(CastResult.EMPTY, 0, false, 100F);

        // Trigger: the next block is read and paid in the cast (10+5, then 5) and travels as the
        // payload; on expiry it casts the second Projectile with the 5 it paid
        Wand basicTrigger = new Wand(helper, 100F, trigger, projectile, projectile);
        SpellPayload basicPayload = new SpellPayload(List.of(trigger, projectile, projectile), 2, false, 100F, 5F);
        basicTrigger.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 80F,
                projectileWith(basicPayload));
        castPayloadExpect(helper, basicPayload, false, CastResult.CAST_END_OF_WAND, 0F,
                projectile(4F, 1.5F, 0F, 0.03F));

        // Trigger with no block after it: the projectile carries no payload
        Wand lonelyTrigger = new Wand(helper, 100F, trigger, projectile);
        lonelyTrigger.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 85F,
                projectile(4F, 1.5F, 0F, 0.03F));

        // Nested triggers, all paid in the cast: 15, then 15 + 25 for the payloads. The outer
        // payload's budget (40) includes the inner one's (25)
        Wand nested = new Wand(helper, 100F, trigger, projectile, trigger, projectile, explosion);
        List<Card> nestedSlots = List.of(trigger, projectile, trigger, projectile, explosion);
        SpellPayload outerPayload = new SpellPayload(nestedSlots, 2, false, 100F, 40F);
        SpellPayload innerPayload = new SpellPayload(nestedSlots, 4, false, 100F, 25F);
        nested.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 45F,
                projectileWith(outerPayload));
        castPayloadExpect(helper, outerPayload, false, CastResult.CAST_END_OF_WAND, 0F,
                projectileWith(innerPayload));
        castPayloadExpect(helper, innerPayload, false, CastResult.CAST_END_OF_WAND, 0F,
                new ExplosionStats(2F, 0F));

        // Trigger on an effect that does not support it: discarded but paid (10+25), nothing captured
        Wand explosiveTrigger = new Wand(helper, 100F, trigger, explosion, projectile);
        explosiveTrigger.castExpect(CastResult.CAST, 2, false, 65F,
                new ExplosionStats(2F, 0F));

        // Logic inside the payload: Skip skips Explosion, so the block is Skip + Projectile (5)
        Wand skippingTrigger = new Wand(helper, 100F, trigger, projectile, skip, explosion, projectile);
        SpellPayload skipPayload = new SpellPayload(List.of(trigger, projectile, skip, explosion, projectile), 2, false, 100F, 5F);
        skippingTrigger.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 80F,
                projectileWith(skipPayload));
        castPayloadExpect(helper, skipPayload, false, CastResult.CAST_END_OF_WAND, 0F,
                projectile(4F, 1.5F, 0F, 0.03F));

        // The payload cannot be paid in the cast (15 + 25 > 20): wand failure, nothing is launched
        Wand poorTrigger = new Wand(helper, 20F, trigger, projectile, explosion);
        poorTrigger.castExpect(CastResult.FAILURE_NO_MANA, 0, false, 0F);

        // Caster conditions: in the cast they look at the player (not burning, so the budget pays
        // Projectile only); on expiry they look at the projectile. A projectile on fire takes the
        // Explosion branch, which costs more than the budget, so the payload fails
        Wand conditionalTrigger = new Wand(helper, 100F, trigger, projectile, onFire, explosion, projectile);
        SpellPayload conditionalPayload = new SpellPayload(
                List.of(trigger, projectile, onFire, explosion, projectile), 2, false, 100F, 5F);
        conditionalTrigger.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 80F,
                projectileWith(conditionalPayload));
        castPayloadExpect(helper, conditionalPayload, false, CastResult.CAST_END_OF_WAND, 0F,
                projectile(4F, 1.5F, 0F, 0.03F));
        castPayloadExpect(helper, conditionalPayload, true, CastResult.FAILURE_NO_MANA, 0F);

        helper.succeed();
    }

    // A launch with the given stats, the base lifetime and no payload.
    private static ProjectileLaunch projectile(float damage, float speed, float fireSeconds, float gravity) {
        return new ProjectileLaunch(
                new ProjectileStats(damage, speed, fireSeconds, gravity, ProjectileStats.BASE_LIFETIME_SECONDS),
                Optional.empty());
    }

    // A projectile with base stats carrying the given payload.
    private static ProjectileLaunch projectileWith(SpellPayload payload) {
        return new ProjectileLaunch(
                new ProjectileStats(4F, 1.5F, 0F, 0.03F, ProjectileStats.BASE_LIFETIME_SECONDS),
                Optional.of(payload));
    }


    //> WAND HELPER
    // Runs the engine the way WandItem does, without an item stack and with a recording world.

    // Max difference accepted between the expected and the actual mana.
    private static final float MANA_TOLERANCE = 0.01F;

    // Mimics what WandItem persists between uses: focus, direction and mana.
    private static final class Wand {
        private final GameTestHelper helper;
        private final RecordingSpellWorld world = new RecordingSpellWorld();
        private final List<Card> cards;
        private final float maxMana;
        private float mana;
        private int focus = 0;
        private boolean reversed = false;
        private int castNumber = 0;

        Wand(GameTestHelper helper, float maxMana, Card... cards) {
            this.helper = helper;
            this.cards = Arrays.asList(cards);
            this.maxMana = maxMana;
            this.mana = maxMana;
        }

        // Casts once, keeps the resulting state and asserts the result, focus, direction, mana
        // (within MANA_TOLERANCE) and the effects fired, in order. Every cast is logged with its
        // effects and trace, whether it passes or fails.
        void castExpect(CastResult expected, int expectedFocus, boolean expectedReversed, float expectedMana,
                        Record... expectedEffects) {
            castNumber++;
            world.clear();
            ExecutionContext ctx = new ExecutionContext(cards, world, maxMana, mana, focus, reversed);
            CastResult result = SpellEngine.cast(ctx);
            focus = ctx.getFocus();
            reversed = ctx.isReversed();
            mana = ctx.getMana();

            String where = describe(cards) + " cast #" + castNumber + ": ";
            String trace = " | trace: " + String.join(" / ", ctx.getTrace());
            assertOutcome(helper, where, ctx, result, world, expected, expectedMana, expectedEffects);
            helper.assertTrue(focus == expectedFocus, where + "expected focus " + expectedFocus + " but got " + focus + trace);
            helper.assertTrue(reversed == expectedReversed, where + "expected reversed=" + expectedReversed + trace);
        }
    }

    // Casts a payload as a projectile expiring would, with a recording world as the expiring
    // projectile (on fire or not), and asserts the result, the mana left of its budget and the
    // effects fired.
    private static void castPayloadExpect(GameTestHelper helper, SpellPayload payload, boolean casterOnFire,
                                          CastResult expected, float expectedMana, Record... expectedEffects) {
        RecordingSpellWorld world = new RecordingSpellWorld();
        world.setCasterOnFire(casterOnFire);
        ExecutionContext ctx = payload.createContext(world);
        CastResult result = SpellEngine.cast(ctx);

        String where = describe(payload.slots()) + " payload from slot " + payload.focus()
                + (casterOnFire ? " (caster on fire)" : "") + ": ";
        assertOutcome(helper, where, ctx, result, world, expected, expectedMana, expectedEffects);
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
