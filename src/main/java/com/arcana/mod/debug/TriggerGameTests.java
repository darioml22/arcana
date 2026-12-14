package com.arcana.mod.debug;

import static com.arcana.mod.debug.SpellTestKit.assertMana;
import static com.arcana.mod.debug.SpellTestKit.castPayloadExpect;
import static com.arcana.mod.debug.SpellTestKit.explosion;
import static com.arcana.mod.debug.SpellTestKit.projectile;
import static com.arcana.mod.debug.SpellTestKit.projectileWith;

import java.util.List;
import java.util.UUID;

import com.arcana.mod.card.Card;
import com.arcana.mod.debug.SpellTestKit.FixedWandMirror;
import com.arcana.mod.debug.SpellTestKit.Wand;
import com.arcana.mod.engine.CastResult;
import com.arcana.mod.engine.SpellPayload;
import com.arcana.mod.registry.ModCards;
import com.arcana.mod.wand.LiveWandMirror;
import com.arcana.mod.wand.WandMirrors;
import com.arcana.mod.wand.WandState;
import com.arcana.mod.wand.WandStats;

import net.minecraft.gametest.framework.GameTestHelper;

// Game tests of Trigger: payloads captured and paid in the cast, then cast as they would be on
// expiry, and the live mirror through which payloads read the real wand.
final class TriggerGameTests {

    //> CAPTURE
    // How the next spell block is captured, paid and cast later.

    private TriggerGameTests() {}

    // The next block is read and paid in the cast (10+5, then 5) and travels as the payload; on
    // expiry it casts the second Projectile with the 5 it paid.
    static void basic(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, trigger, projectile, projectile);
        SpellPayload payload = new SpellPayload(List.of(trigger, projectile, projectile), 2, false, 100F, 5F, wand.mirror);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 80F,
                projectileWith(payload));
        castPayloadExpect(helper, payload, false, CastResult.CAST_END_OF_WAND, 0F,
                projectile(4F, 1.5F, 0F, 0.03F));
        helper.succeed();
    }

    // Trigger with no block after it: the projectile carries no payload.
    static void noNextBlock(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, trigger, projectile);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 85F,
                projectile(4F, 1.5F, 0F, 0.03F));
        helper.succeed();
    }

    // Nested triggers, all paid in the cast: 15, then 15 + 25 for the payloads. The outer
    // payload's budget (40) includes the inner one's (25).
    static void nested(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card projectile = ModCards.PROJECTILE.get();
        Card explosion = ModCards.EXPLOSION.get();

        Wand wand = new Wand(helper, 100F, trigger, projectile, trigger, projectile, explosion);
        List<Card> slots = List.of(trigger, projectile, trigger, projectile, explosion);
        SpellPayload outer = new SpellPayload(slots, 2, false, 100F, 40F, wand.mirror);
        SpellPayload inner = new SpellPayload(slots, 4, false, 100F, 25F, wand.mirror);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 45F,
                projectileWith(outer));
        castPayloadExpect(helper, outer, false, CastResult.CAST_END_OF_WAND, 0F,
                projectileWith(inner));
        castPayloadExpect(helper, inner, false, CastResult.CAST_END_OF_WAND, 0F,
                explosion(2F, 0F));
        helper.succeed();
    }

    // Trigger on an effect that does not support it: discarded but paid (10+25), nothing captured.
    static void onExplosion(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card explosion = ModCards.EXPLOSION.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, trigger, explosion, projectile);
        wand.castExpect(CastResult.CAST, 2, false, 65F,
                explosion(2F, 0F));
        helper.succeed();
    }

    // Logic inside the payload: Skip skips Explosion, so the block is Skip + Projectile (5).
    static void skipInPayload(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card projectile = ModCards.PROJECTILE.get();
        Card skip = ModCards.SKIP.get();
        Card explosion = ModCards.EXPLOSION.get();

        Wand wand = new Wand(helper, 100F, trigger, projectile, skip, explosion, projectile);
        SpellPayload payload = new SpellPayload(List.of(trigger, projectile, skip, explosion, projectile), 2, false, 100F, 5F, wand.mirror);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 80F,
                projectileWith(payload));
        castPayloadExpect(helper, payload, false, CastResult.CAST_END_OF_WAND, 0F,
                projectile(4F, 1.5F, 0F, 0.03F));
        helper.succeed();
    }

    // The payload cannot be paid in the cast (15 + 25 > 20): wand failure, nothing is launched.
    static void captureFailure(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card projectile = ModCards.PROJECTILE.get();
        Card explosion = ModCards.EXPLOSION.get();

        Wand wand = new Wand(helper, 20F, trigger, projectile, explosion);
        wand.castExpect(CastResult.FAILURE_NO_MANA, 0, false, 0F);
        helper.succeed();
    }


    //> CASTER AND WAND IN PAYLOADS
    // Caster cards read whoever casts the payload; wand cards read the real wand.

    // Caster conditions: in the cast they look at the player (not burning, so the budget pays
    // Projectile only); on expiry they look at the projectile. A projectile on fire takes the
    // Explosion branch, which costs more than the budget, so the payload fails.
    static void casterInPayload(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card projectile = ModCards.PROJECTILE.get();
        Card onFire = ModCards.CAST_IF_ON_FIRE.get();
        Card explosion = ModCards.EXPLOSION.get();

        Wand wand = new Wand(helper, 100F, trigger, projectile, onFire, explosion, projectile);
        SpellPayload payload = new SpellPayload(
                List.of(trigger, projectile, onFire, explosion, projectile), 2, false, 100F, 5F, wand.mirror);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 80F,
                projectileWith(payload));
        castPayloadExpect(helper, payload, false, CastResult.CAST_END_OF_WAND, 0F,
                projectile(4F, 1.5F, 0F, 0.03F));
        castPayloadExpect(helper, payload, true, CastResult.FAILURE_NO_MANA, 0F);
        helper.succeed();
    }

    // Wand cards in a payload read the real wand, not the budget. In the cast the wand keeps 85
    // after paying, so Explosion goes in the block (budget 25). On expiry the condition looks at
    // the real wand: with 80 it casts Explosion; with 30 it skips it and casts Projectile.
    static void wandInPayload(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card projectile = ModCards.PROJECTILE.get();
        Card highMana = ModCards.CAST_IF_HIGH_MANA.get();
        Card explosion = ModCards.EXPLOSION.get();

        Wand wand = new Wand(helper, 100F, trigger, projectile, highMana, explosion, projectile);
        List<Card> slots = List.of(trigger, projectile, highMana, explosion, projectile);
        wand.castExpect(CastResult.CAST, 4, false, 60F,
                projectileWith(new SpellPayload(slots, 2, false, 100F, 25F, wand.mirror)));
        castPayloadExpect(helper, new SpellPayload(slots, 2, false, 100F, 25F, new FixedWandMirror(80F)),
                false, CastResult.CAST, 0F, explosion(2F, 0F));
        castPayloadExpect(helper, new SpellPayload(slots, 2, false, 100F, 25F, new FixedWandMirror(30F)),
                false, CastResult.CAST_END_OF_WAND, 20F, projectile(4F, 1.5F, 0F, 0.03F));
        helper.succeed();
    }

    // Live mirror: lazy mana from the pushed state (40 at tick 100, +20 per second, max 100),
    // replaced by the next push.
    static void liveMirror(GameTestHelper helper) {
        UUID wandId = UUID.randomUUID();
        LiveWandMirror live = WandMirrors.getOrCreate(wandId, new WandState(0, false, 40F, 100L, 0), WandStats.DEFAULT);
        assertMana(helper, "live mirror at tick 100", live.manaAt(100L), 40F);
        assertMana(helper, "live mirror at tick 120", live.manaAt(120L), 60F);
        assertMana(helper, "live mirror long after", live.manaAt(10_000L), 100F);
        WandMirrors.push(wandId, new WandState(0, false, 10F, 120L, 0), WandStats.DEFAULT);
        assertMana(helper, "live mirror after a push", live.manaAt(120L), 10F);
        helper.succeed();
    }
}
