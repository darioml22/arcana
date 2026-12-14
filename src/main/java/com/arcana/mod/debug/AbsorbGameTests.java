package com.arcana.mod.debug;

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

import net.minecraft.gametest.framework.GameTestHelper;

// Game tests of Absorb mana: 25 mana added when the cast finishes (never paying that cast), or
// added to the budget of the payloads being captured. It adds +20 cast delay.
final class AbsorbGameTests {

    //> WAND USE
    // The absorbed mana reaches the wand when the cast finishes.

    private AbsorbGameTests() {}

    // 25 mana added when the cast finishes; cooldown 30 (cast delay 10 + 20).
    static void basic(GameTestHelper helper) {
        Card absorb = ModCards.ABSORB_MANA.get();

        Wand wand = new Wand(helper, 100F, absorb);
        wand.mana = 50F;
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 75F);
        wand.assertCooldown(30);
        helper.succeed();
    }

    // Capped at the max mana.
    static void cappedAtMax(GameTestHelper helper) {
        Card absorb = ModCards.ABSORB_MANA.get();

        Wand wand = new Wand(helper, 100F, absorb);
        wand.mana = 90F;
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 100F);
        helper.succeed();
    }

    // Absorbed mana does not help pay its own cast (15 left < 25), and a failure loses it.
    static void notPayingItsCast(GameTestHelper helper) {
        Card doubleCast = ModCards.DOUBLE_CAST.get();
        Card absorb = ModCards.ABSORB_MANA.get();
        Card explosion = ModCards.EXPLOSION.get();

        Wand wand = new Wand(helper, 100F, doubleCast, absorb, explosion);
        wand.mana = 20F;
        wand.castExpect(CastResult.FAILURE_NO_MANA, 0, false, 0F);
        helper.succeed();
    }

    // With multi-cast: 5+5 paid, 25 added at the end.
    static void withMulticast(GameTestHelper helper) {
        Card doubleCast = ModCards.DOUBLE_CAST.get();
        Card absorb = ModCards.ABSORB_MANA.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, doubleCast, absorb, projectile);
        wand.mana = 50F;
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 65F,
                projectile(4F, 1.5F, 0F, 0.03F));
        helper.succeed();
    }


    //> PAYLOADS
    // While a payload is captured, the absorbed mana goes to its budget.

    // In the cast the player is not burning, so the block pays Double + Absorb (5) and Projectile
    // (5), plus 25 absorbed: budget 35. On expiry the projectile is burning and takes the Explosion
    // branch (5 + 25), which the absorbed mana pays for; what Absorb adds then goes to the
    // discarded mirror (5 + 25 = 30 left).
    static void inPayload(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card projectile = ModCards.PROJECTILE.get();
        Card doubleCast = ModCards.DOUBLE_CAST.get();
        Card absorb = ModCards.ABSORB_MANA.get();
        Card onFire = ModCards.CAST_IF_ON_FIRE.get();
        Card explosion = ModCards.EXPLOSION.get();

        Wand wand = new Wand(helper, 100F, trigger, projectile, doubleCast, absorb, onFire, explosion, projectile);
        SpellPayload payload = new SpellPayload(
                List.of(trigger, projectile, doubleCast, absorb, onFire, explosion, projectile), 2, false, 100F, 35F, wand.mirror);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 75F,
                projectileWith(payload));
        castPayloadExpect(helper, payload, true, CastResult.CAST, 30F,
                explosion(2F, 0F));
        helper.succeed();
    }

    // Nested payloads: the absorbed mana goes to every open capture. The outer budget is
    // 15 + 25 = 40 and the inner one 25.
    static void nestedPayloads(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card projectile = ModCards.PROJECTILE.get();
        Card absorb = ModCards.ABSORB_MANA.get();

        Wand wand = new Wand(helper, 100F, trigger, projectile, trigger, projectile, absorb);
        List<Card> slots = List.of(trigger, projectile, trigger, projectile, absorb);
        SpellPayload outer = new SpellPayload(slots, 2, false, 100F, 40F, wand.mirror);
        SpellPayload inner = new SpellPayload(slots, 4, false, 100F, 25F, wand.mirror);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 70F,
                projectileWith(outer));
        castPayloadExpect(helper, outer, false, CastResult.CAST_END_OF_WAND, 25F,
                projectileWith(inner));
        castPayloadExpect(helper, inner, false, CastResult.CAST_END_OF_WAND, 50F);
        helper.succeed();
    }
}
