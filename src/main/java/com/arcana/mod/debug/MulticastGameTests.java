package com.arcana.mod.debug;

import static com.arcana.mod.debug.SpellTestKit.assertTicks;
import static com.arcana.mod.debug.SpellTestKit.castPayloadExpect;
import static com.arcana.mod.debug.SpellTestKit.explosion;
import static com.arcana.mod.debug.SpellTestKit.projectile;
import static com.arcana.mod.debug.SpellTestKit.projectileWith;

import java.util.List;

import com.arcana.mod.card.Card;
import com.arcana.mod.debug.SpellTestKit.Wand;
import com.arcana.mod.engine.CastResult;
import com.arcana.mod.engine.SpellPayload;
import com.arcana.mod.registry.ModCards;
import com.arcana.mod.wand.WandCooldown;
import com.arcana.mod.wand.WandStats;

import net.minecraft.gametest.framework.GameTestHelper;

// Game tests of multi-cast and card delays. Cooldowns use WandStats.DEFAULT (cast delay 10,
// recharge 30). Double cast adds 1 effect, +3 cast delay and +10 recharge; Triple cast 2, +6 and +20.
final class MulticastGameTests {

    //> MULTICAST
    // Several effects in one use of the wand, and the delays their cards add.

    private MulticastGameTests() {}

    // Both effects fire in one use (5+5, then 25). The loop ends, so the recharge applies: 30 + 10.
    static void doubleCast(GameTestHelper helper) {
        Card doubleCast = ModCards.DOUBLE_CAST.get();
        Card projectile = ModCards.PROJECTILE.get();
        Card explosion = ModCards.EXPLOSION.get();

        Wand wand = new Wand(helper, 100F, doubleCast, projectile, explosion);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 65F,
                projectile(4F, 1.5F, 0F, 0.03F), explosion(2F, 0F));
        wand.assertCooldown(40);
        helper.succeed();
    }

    // Two Double cast stack: three effects (15, 5, 5). The recharge accumulates over the loop (20)
    // and is reset when it ends, so the next loop starts from 0 again.
    static void stackedRecharge(GameTestHelper helper) {
        Card doubleCast = ModCards.DOUBLE_CAST.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, doubleCast, doubleCast, projectile, projectile, projectile, projectile);
        wand.castExpect(CastResult.CAST, 5, false, 75F,
                projectile(4F, 1.5F, 0F, 0.03F), projectile(4F, 1.5F, 0F, 0.03F), projectile(4F, 1.5F, 0F, 0.03F));
        wand.assertCooldown(16);
        assertTicks(helper, "loop recharge after the first cast", wand.loopRecharge, 20);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 70F,
                projectile(4F, 1.5F, 0F, 0.03F));
        wand.assertCooldown(50);
        assertTicks(helper, "loop recharge after the loop ends", wand.loopRecharge, 0);
        wand.castExpect(CastResult.CAST, 5, false, 45F,
                projectile(4F, 1.5F, 0F, 0.03F), projectile(4F, 1.5F, 0F, 0.03F), projectile(4F, 1.5F, 0F, 0.03F));
        assertTicks(helper, "loop recharge in the next loop", wand.loopRecharge, 20);
        helper.succeed();
    }

    // Credits left when the wand ends are lost, but the effect that fired still makes it a cast.
    static void leftoverCredits(GameTestHelper helper) {
        Card tripleCast = ModCards.TRIPLE_CAST.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, tripleCast, projectile);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 85F,
                projectile(4F, 1.5F, 0F, 0.03F));
        wand.assertCooldown(50);
        helper.succeed();
    }

    // A failure ends the loop: the recharge accumulated in the first cast (10) applies and is reset.
    static void failureResetsRecharge(GameTestHelper helper) {
        Card doubleCast = ModCards.DOUBLE_CAST.get();
        Card projectile = ModCards.PROJECTILE.get();
        Card explosion = ModCards.EXPLOSION.get();

        Wand wand = new Wand(helper, 30F, doubleCast, projectile, projectile, explosion);
        wand.castExpect(CastResult.CAST, 3, false, 15F,
                projectile(4F, 1.5F, 0F, 0.03F), projectile(4F, 1.5F, 0F, 0.03F));
        wand.assertCooldown(13);
        wand.castExpect(CastResult.FAILURE_NO_MANA, 0, false, 0F);
        wand.assertCooldown(40);
        assertTicks(helper, "loop recharge after a failure", wand.loopRecharge, 0);
        helper.succeed();
    }


    //> MULTICAST IN PAYLOADS
    // Multi-cast cards read while a payload is captured belong to the payload.

    // Double cast inside a payload: the block holds two effects (budget 5+5+25), and its cards
    // belong to the payload's mirror, so they add no delay to the wand (recharge 30, not 40).
    static void inPayload(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card projectile = ModCards.PROJECTILE.get();
        Card doubleCast = ModCards.DOUBLE_CAST.get();
        Card explosion = ModCards.EXPLOSION.get();

        Wand wand = new Wand(helper, 100F, trigger, projectile, doubleCast, projectile, explosion);
        SpellPayload payload = new SpellPayload(
                List.of(trigger, projectile, doubleCast, projectile, explosion), 2, false, 100F, 35F, wand.mirror);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 50F,
                projectileWith(payload));
        wand.assertCooldown(30);
        castPayloadExpect(helper, payload, false, CastResult.CAST_END_OF_WAND, 0F,
                projectile(4F, 1.5F, 0F, 0.03F), explosion(2F, 0F));
        helper.succeed();
    }

    // The wand ends inside the payload after one of its two effects: that effect was paid, so the
    // payload keeps it (budget 10) and fires it on expiry.
    static void cutPayload(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card projectile = ModCards.PROJECTILE.get();
        Card doubleCast = ModCards.DOUBLE_CAST.get();

        Wand wand = new Wand(helper, 100F, trigger, projectile, doubleCast, projectile);
        SpellPayload payload = new SpellPayload(
                List.of(trigger, projectile, doubleCast, projectile), 2, false, 100F, 10F, wand.mirror);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 75F,
                projectileWith(payload));
        castPayloadExpect(helper, payload, false, CastResult.CAST_END_OF_WAND, 0F,
                projectile(4F, 1.5F, 0F, 0.03F));
        helper.succeed();
    }


    //> COOLDOWN RULES
    // WandCooldown on its own, without casting.

    // Totals below 0 count as 0, an empty wand gets its fixed cooldown and the accumulated
    // recharge is bounded either way.
    static void cooldownRules(GameTestHelper helper) {
        WandStats stats = WandStats.DEFAULT;
        int bound = WandCooldown.MAX_LOOP_RECHARGE_TICKS;
        assertTicks(helper, "negative cast delay", WandCooldown.cooldown(CastResult.CAST, stats, -100, 0), 0);
        assertTicks(helper, "negative recharge", WandCooldown.cooldown(CastResult.END_OF_WAND, stats, 0, -1000), 10);
        assertTicks(helper, "empty wand", WandCooldown.cooldown(CastResult.EMPTY, stats, 50, 50), WandCooldown.EMPTY_WAND_COOLDOWN);
        assertTicks(helper, "recharge over the bound", WandCooldown.cooldown(CastResult.CAST_END_OF_WAND, stats, 0, 1_000_000), 30 + bound);
        assertTicks(helper, "kept recharge over the bound", WandCooldown.nextLoopRecharge(CastResult.CAST, 1_000_000), bound);
        assertTicks(helper, "kept recharge under the bound", WandCooldown.nextLoopRecharge(CastResult.CAST, -1_000_000), -bound);
        helper.succeed();
    }
}
