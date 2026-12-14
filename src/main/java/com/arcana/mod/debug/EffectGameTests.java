package com.arcana.mod.debug;

import static com.arcana.mod.debug.SpellTestKit.castPayloadExpect;
import static com.arcana.mod.debug.SpellTestKit.projectile;
import static com.arcana.mod.debug.SpellTestKit.projectileWith;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.arcana.mod.card.Card;
import com.arcana.mod.debug.RecordingSpellWorld.BlockBreak;
import com.arcana.mod.debug.RecordingSpellWorld.BlockPlacement;
import com.arcana.mod.debug.RecordingSpellWorld.ProjectileLaunch;
import com.arcana.mod.debug.SpellTestKit.Wand;
import com.arcana.mod.effectstats.BlockStats;
import com.arcana.mod.effectstats.ExplosionStats;
import com.arcana.mod.effectstats.PotionStats;
import com.arcana.mod.effectstats.ProjectileKind;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.effectstats.SpellPotion;
import com.arcana.mod.engine.CastResult;
import com.arcana.mod.engine.SpellPayload;
import com.arcana.mod.registry.ModCards;

import net.minecraft.gametest.framework.GameTestHelper;

// Game tests of the potion tags, Harmless, Reach, the block effects and Failure, with a recording
// world: the stats each effect gets and how the wand pays and fails.
final class EffectGameTests {

    //> POTIONS
    // One level per copy of a potion tag, up to its limit, on projectiles and explosions.

    private EffectGameTests() {}

    // Two Poison and one Slowness: poison 2 and slowness 1 (10 + 10 + 10 + 5 paid).
    static void potionLevels(GameTestHelper helper) {
        Card poison = ModCards.POISON.get();
        Card slowness = ModCards.SLOWNESS.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, poison, poison, slowness, projectile);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 65F,
                withPotions(Map.of(SpellPotion.POISON, 2, SpellPotion.SLOWNESS, 1)));
        helper.succeed();
    }

    // 101 Poison: the level stops at 100, but every copy is paid (2000 - 1010 - 5).
    static void potionCap(GameTestHelper helper) {
        List<Card> cards = new ArrayList<>(Collections.nCopies(101, ModCards.POISON.get()));
        cards.add(ModCards.PROJECTILE.get());

        Wand wand = new Wand(helper, 2000F, cards.toArray(Card[]::new));
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 985F,
                withPotions(Map.of(SpellPotion.POISON, 100)));
        helper.succeed();
    }

    // An explosion takes potion tags too: Regeneration with Harmless heals without hurting
    // (15 + 5 + 25 paid).
    static void potionOnExplosion(GameTestHelper helper) {
        Card regeneration = ModCards.REGENERATION.get();
        Card harmless = ModCards.HARMLESS.get();
        Card explosion = ModCards.EXPLOSION.get();

        Wand wand = new Wand(helper, 100F, regeneration, harmless, explosion);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 55F,
                new ExplosionStats(2F, 0F, 0F, 0F, new PotionStats(Map.of(SpellPotion.REGENERATION, 1))));
        helper.succeed();
    }


    //> DAMAGE
    // Harmless sets the damage to 0, and the explosion now scales its damage.

    // Harmless after Heavy: SET replaces the base, and Heavy's x2 keeps it at 0. Heavy still halves
    // the speed (15 + 5 + 5 paid).
    static void harmless(GameTestHelper helper) {
        Card heavy = ModCards.HEAVY.get();
        Card harmless = ModCards.HARMLESS.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, heavy, harmless, projectile);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 75F,
                projectile(0F, 0.75F, 0F, 0.03F));
        helper.succeed();
    }

    // Heavy doubles the explosion's damage; its speed change is discarded (15 + 25 paid).
    static void heavyOnExplosion(GameTestHelper helper) {
        Card heavy = ModCards.HEAVY.get();
        Card explosion = ModCards.EXPLOSION.get();

        Wand wand = new Wand(helper, 100F, heavy, explosion);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 60F,
                new ExplosionStats(2F, 0F, 2F, 0F, PotionStats.NONE));
        helper.succeed();
    }


    //> REACH
    // Each copy moves the effect one block further, up to the cap.

    // Two Reach: the projectile leaves 2 blocks ahead (5 + 5 + 5 paid).
    static void reach(GameTestHelper helper) {
        Card reach = ModCards.REACH.get();
        Card projectile = ModCards.PROJECTILE.get();

        Wand wand = new Wand(helper, 100F, reach, reach, projectile);
        ProjectileStats base = ProjectileStats.PROJECTILE_BASE;
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 85F,
                new ProjectileLaunch(ProjectileKind.SPELL, new ProjectileStats(base.damage(), base.speed(),
                        base.fireSeconds(), base.gravity(), base.lifetimeSeconds(), base.acceleration(),
                        base.launchSpeedRatio(), base.spreadDegrees(), base.trajectory(), 2F, base.potions()),
                        Optional.empty()));
        helper.succeed();
    }

    // 40 Reach on an explosion: the range stops at 32 blocks, every copy paid (1000 - 200 - 25).
    static void reachCap(GameTestHelper helper) {
        List<Card> cards = new ArrayList<>(Collections.nCopies(40, ModCards.REACH.get()));
        cards.add(ModCards.EXPLOSION.get());

        Wand wand = new Wand(helper, 1000F, cards.toArray(Card[]::new));
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 775F,
                new ExplosionStats(2F, 0F, 1F, 32F, PotionStats.NONE));
        helper.succeed();
    }


    //> BLOCKS
    // Place cobblestone and Break block take only Reach.

    // First use: Place cobblestone 1 block ahead (5 + 10). Second use: Poison is discarded by Break
    // block but paid (10 + 15).
    static void placeAndBreak(GameTestHelper helper) {
        Card reach = ModCards.REACH.get();
        Card place = ModCards.PLACE_COBBLESTONE.get();
        Card poison = ModCards.POISON.get();
        Card breakBlock = ModCards.BREAK_BLOCK.get();

        Wand wand = new Wand(helper, 100F, reach, place, poison, breakBlock);
        wand.castExpect(CastResult.CAST, 2, false, 85F, new BlockPlacement(new BlockStats(1F)));
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 60F, new BlockBreak(new BlockStats(0F)));
        helper.succeed();
    }


    //> FAILURE
    // The first card that makes the wand fail on purpose.

    // First use: the projectile fires. Second use: Failure makes the wand fail, which empties its
    // mana and applies the recharge (30 ticks).
    static void failure(GameTestHelper helper) {
        Card projectile = ModCards.PROJECTILE.get();
        Card failure = ModCards.FAILURE.get();

        Wand wand = new Wand(helper, 100F, projectile, failure);
        wand.castExpect(CastResult.CAST, 1, false, 95F, projectile(4F, 1.5F, 0F, 0.03F));
        wand.castExpect(CastResult.FAILURE_CARD, 0, false, 0F);
        wand.assertCooldown(30);
        helper.succeed();
    }

    // Failure in a payload is only read and paid (0) when captured, so the wand does not fail; the
    // payload fails when it is cast.
    static void failureInPayload(GameTestHelper helper) {
        Card trigger = ModCards.TRIGGER.get();
        Card projectile = ModCards.PROJECTILE.get();
        Card failure = ModCards.FAILURE.get();

        Wand wand = new Wand(helper, 100F, trigger, projectile, failure);
        SpellPayload payload = new SpellPayload(List.of(trigger, projectile, failure), 2, false, 100F, 0F, wand.mirror);
        wand.castExpect(CastResult.CAST_END_OF_WAND, 0, false, 85F, projectileWith(payload));
        castPayloadExpect(helper, payload, false, CastResult.FAILURE_CARD, 0F);
        helper.succeed();
    }


    //> HELPERS
    // Expected effects shared by the tests.

    // A Projectile launch with base stats and the given potion levels.
    private static ProjectileLaunch withPotions(Map<SpellPotion, Integer> levels) {
        ProjectileStats base = ProjectileStats.PROJECTILE_BASE;
        return new ProjectileLaunch(ProjectileKind.SPELL, new ProjectileStats(base.damage(), base.speed(),
                base.fireSeconds(), base.gravity(), base.lifetimeSeconds(), base.acceleration(),
                base.launchSpeedRatio(), base.spreadDegrees(), base.trajectory(), base.range(), new PotionStats(levels)),
                Optional.empty());
    }
}
