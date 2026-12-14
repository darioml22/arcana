package com.arcana.mod.debug;

import static com.arcana.mod.debug.SpellTestKit.explosion;
import static com.arcana.mod.debug.SpellTestKit.projectile;

import com.arcana.mod.card.Card;
import com.arcana.mod.debug.SpellTestKit.Wand;
import com.arcana.mod.effectstats.ExplosionStats;
import com.arcana.mod.effectstats.PotionStats;
import com.arcana.mod.engine.CastResult;
import com.arcana.mod.registry.ModCards;

import net.minecraft.gametest.framework.GameTestHelper;

// Game tests of the engine's core rules: the example loadouts and edge cases of table 3.4.1 of
// the project report, in the same order. Expected mana values follow the card costs declared in
// ModCards, and expected effects the base stats in ProjectileStats and ExplosionStats.
final class EngineGameTests {

    //> EXAMPLES
    // Loadouts that show how the engine reads modifiers, empty slots and logic cards.

    private EngineGameTests() {}

    // Fire and Heavy go to the stack, Projectile fires with both.
    static void basic(GameTestHelper helper) {
        Card fire = ModCards.FIRE.get();
        Card heavy = ModCards.HEAVY.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, fire, heavy, projectile);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 70F,
                projectile(8F, 0.75F, 5F, 0.03F));
        helper.succeed();
    }

    // The empty slot is ignored.
    static void emptySlot(GameTestHelper helper) {
        Card fire = ModCards.FIRE.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, fire, null, projectile);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 85F,
                projectile(4F, 1.5F, 5F, 0.03F));
        helper.succeed();
    }

    // Cast if high mana keeps Restart while the wand keeps at least 50 once the block is paid:
    // Heavy (85 left), Restart, Heavy (65 left), Restart, Heavy (45 left) -> Restart skipped, Fire,
    // Projectile with three Heavy. Paid 15+5+15+5+15+10+5 = 70.
    static void logic(GameTestHelper helper) {
        Card heavy = ModCards.HEAVY.get();
        Card highMana = ModCards.CAST_IF_HIGH_MANA.get();
        Card restart = ModCards.RESTART.get();
        Card fire = ModCards.FIRE.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, heavy, highMana, restart, fire, projectile);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 30F,
                projectile(32F, 0.1875F, 5F, 0.03F));
        helper.succeed();
    }

    // Skip + Backwards, resumed over several casts (focus, direction and mana persisted between them).
    static void skipBackwards(GameTestHelper helper) {
        Card skip = ModCards.SKIP.get();
        Card explosion = ModCards.EXPLOSION.get();
        Card heavy = ModCards.HEAVY.get();
        Card projectile = ModCards.PROJECTILE.get();
        Card backwards = ModCards.BACKWARDS.get();

        Wand wand = new Wand(helper, 100F, skip, explosion, heavy, projectile, backwards);
        wand.castExpect(CastResult.CAST, 4, false, 80F,           // Skip skips Explosion, Heavy + Projectile
                projectile(8F, 0.75F, 0F, 0.03F));
        wand.castExpect(CastResult.CAST, 2, true, 70F,            // Backwards, Projectile again
                projectile(4F, 1.5F, 0F, 0.03F));
        wand.castExpect(CastResult.CAST, 0, true, 30F,            // Heavy (speed unsupported) + Explosion
                new ExplosionStats(2F, 0F, 2F, 0F, PotionStats.NONE));
        wand.castExpect(CastResult.END_OF_WAND, 0, false, 30F);   // Skip has nothing to skip, end of wand
        helper.succeed();
    }

    // Cast if on fire skips Explosion while the caster is not burning, and casts it while burning.
    static void castIfOnFire(GameTestHelper helper) {
        Card onFire = ModCards.CAST_IF_ON_FIRE.get();
        Card explosion = ModCards.EXPLOSION.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, onFire, explosion, projectile);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 95F,
                projectile(4F, 1.5F, 0F, 0.03F));
        wand.world.setCasterOnFire(true);
        wand.castExpect(CastResult.CAST, 2, false, 70F,
                explosion(2F, 0F));
        helper.succeed();
    }


    //> EDGE CASES
    // Loops, failures and wands with nothing to cast.

    // Infinite loop paid with mana: Heavy + Restart costs 20 per lap, the 6th Heavy can't be paid.
    static void manaDrainLoop(GameTestHelper helper) {
        Card heavy = ModCards.HEAVY.get();
        Card restart = ModCards.RESTART.get();

        Wand wand = new Wand(helper, 100F, heavy, restart);
        wand.castExpect(CastResult.FAILURE_NO_MANA, 0, false, 0F);
        helper.succeed();
    }

    // Infinite loop with plenty of mana: stopped by the execution limit.
    static void executionLimit(GameTestHelper helper) {
        Card restart = ModCards.RESTART.get();

        Wand wand = new Wand(helper, 1_000_000F, restart);
        wand.castExpect(CastResult.FAILURE_EXECUTION_LIMIT, 0, false, 0F);
        helper.succeed();
    }

    // Modifiers without an effect: discarded at the end, nothing paid.
    static void modifiersWithoutEffect(GameTestHelper helper) {
        Card fire = ModCards.FIRE.get();

        Wand wand = new Wand(helper, 100F, fire);
        wand.castExpect(CastResult.END_OF_WAND, 0, false, 100F);
        helper.succeed();
    }

    // Not enough mana for the whole spell block.
    static void notEnoughMana(GameTestHelper helper) {
        Card fire = ModCards.FIRE.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, fire, projectile);
        wand.mana = 12F;
        wand.castExpect(CastResult.FAILURE_NO_MANA, 0, false, 0F);
        helper.succeed();
    }

    // No cards at all.
    static void emptyWand(GameTestHelper helper) {
        Wand wand = new Wand(helper, 100F, null, null);
        wand.castExpect(CastResult.EMPTY, 0, false, 100F);
        helper.succeed();
    }
}
