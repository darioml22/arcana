package com.arcana.mod.debug;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.arcana.mod.Arcanamod;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// Registers every game test of the mod, one per scenario, so a failing scenario does not stop the
// others. The scenarios live in EngineGameTests, TriggerGameTests, MulticastGameTests,
// AbsorbGameTests, ProjectileGameTests, TrajectoryGameTests, EffectGameTests, SummonGameTests and
// WorldGameTests.
// Run with ./gradlew runGameTestServer.
public final class ArcanaGameTests {

    //> REGISTER
    // Each test function is registered like any other game object, then bound to a test in
    // RegisterGameTestsEvent.

    // Ticks a test may run before it times out, and ticks of setup before it starts.
    private static final int TIMEOUT_TICKS = 100;
    private static final int SETUP_TICKS = 0;

    // Structure every test runs in: a 7 x 4 x 9 box of air (x, y, z) with a barrier floor and walls,
    // open to the sky so a projectile can fly up and out. Room for entities and short flights.
    private static final Identifier TEST_ARENA = Identifier.fromNamespaceAndPath(Arcanamod.MODID, "test_arena");

    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
            DeferredRegister.create(Registries.TEST_FUNCTION, Arcanamod.MODID);

    // Every test function by name, in the order they are listed below.
    private static final Map<String, DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS =
            new LinkedHashMap<>();

    private ArcanaGameTests() {}


    //> TESTS
    // One line per scenario. The name is the test's id in the arcanamod namespace.

    static {
        add("engine_basic", EngineGameTests::basic);
        add("engine_empty_slot", EngineGameTests::emptySlot);
        add("engine_logic", EngineGameTests::logic);
        add("engine_skip_backwards", EngineGameTests::skipBackwards);
        add("engine_cast_if_on_fire", EngineGameTests::castIfOnFire);
        add("engine_mana_drain_loop", EngineGameTests::manaDrainLoop);
        add("engine_execution_limit", EngineGameTests::executionLimit);
        add("engine_modifiers_without_effect", EngineGameTests::modifiersWithoutEffect);
        add("engine_not_enough_mana", EngineGameTests::notEnoughMana);
        add("engine_empty_wand", EngineGameTests::emptyWand);

        add("trigger_basic", TriggerGameTests::basic);
        add("trigger_no_next_block", TriggerGameTests::noNextBlock);
        add("trigger_nested", TriggerGameTests::nested);
        add("trigger_on_explosion", TriggerGameTests::onExplosion);
        add("trigger_skip_in_payload", TriggerGameTests::skipInPayload);
        add("trigger_capture_failure", TriggerGameTests::captureFailure);
        add("trigger_caster_in_payload", TriggerGameTests::casterInPayload);
        add("trigger_wand_in_payload", TriggerGameTests::wandInPayload);
        add("trigger_live_mirror", TriggerGameTests::liveMirror);

        add("multicast_double_cast", MulticastGameTests::doubleCast);
        add("multicast_stacked_recharge", MulticastGameTests::stackedRecharge);
        add("multicast_leftover_credits", MulticastGameTests::leftoverCredits);
        add("multicast_failure_resets_recharge", MulticastGameTests::failureResetsRecharge);
        add("multicast_in_payload", MulticastGameTests::inPayload);
        add("multicast_cut_payload", MulticastGameTests::cutPayload);
        add("multicast_cooldown_rules", MulticastGameTests::cooldownRules);

        add("absorb_basic", AbsorbGameTests::basic);
        add("absorb_capped_at_max", AbsorbGameTests::cappedAtMax);
        add("absorb_not_paying_its_cast", AbsorbGameTests::notPayingItsCast);
        add("absorb_with_multicast", AbsorbGameTests::withMulticast);
        add("absorb_in_payload", AbsorbGameTests::inPayload);
        add("absorb_nested_payloads", AbsorbGameTests::nestedPayloads);

        add("projectile_shotgun", ProjectileGameTests::shotgun);
        add("projectile_narrow_shot", ProjectileGameTests::narrowShot);
        add("projectile_narrow_shot_on_projectile", ProjectileGameTests::narrowShotOnProjectile);
        add("projectile_shotgun_trigger", ProjectileGameTests::shotgunTrigger);
        add("projectile_shotgun_trigger_no_mana", ProjectileGameTests::shotgunTriggerNoMana);
        add("projectile_nested_shotgun_trigger", ProjectileGameTests::nestedShotgunTrigger);
        add("projectile_missile", ProjectileGameTests::missile);
        add("projectile_missile_trigger", ProjectileGameTests::missileTrigger);

        add("world_explosion_hurts_caster", WorldGameTests::explosionHurtsCaster);
        add("world_pellets_skip_invulnerability", WorldGameTests::pelletsSkipInvulnerability);
        add("world_missile_accelerates", WorldGameTests::missileAccelerates);
        add("world_homing_hits_target", WorldGameTests::homingHitsTarget);
        add("world_homing_armor_stands", WorldGameTests::homingArmorStands);
        add("world_boomerang_returns", WorldGameTests::boomerangReturns);
        add("world_orbit_circles_caster", WorldGameTests::orbitCirclesCaster);
        add("world_wave_sways", WorldGameTests::waveSways);

        add("trajectory_copies_add_up", TrajectoryGameTests::copiesAddUp);
        add("trajectory_homing_kinds_combine", TrajectoryGameTests::homingKindsCombine);
        add("trajectory_orbit_on_shotgun", TrajectoryGameTests::orbitOnShotgun);
        add("trajectory_wave_and_boomerang_on_missile", TrajectoryGameTests::waveAndBoomerangOnMissile);
        add("trajectory_caps", TrajectoryGameTests::trajectoryCaps);
        add("trajectory_trigger_counts_once", TrajectoryGameTests::triggerCountsOnce);
        add("trajectory_tags_on_explosion", TrajectoryGameTests::tagsOnExplosion);

        add("effect_potion_levels", EffectGameTests::potionLevels);
        add("effect_potion_cap", EffectGameTests::potionCap);
        add("effect_potion_on_explosion", EffectGameTests::potionOnExplosion);
        add("effect_harmless", EffectGameTests::harmless);
        add("effect_heavy_on_explosion", EffectGameTests::heavyOnExplosion);
        add("effect_reach", EffectGameTests::reach);
        add("effect_reach_cap", EffectGameTests::reachCap);
        add("effect_place_and_break", EffectGameTests::placeAndBreak);
        add("effect_failure", EffectGameTests::failure);
        add("effect_failure_in_payload", EffectGameTests::failureInPayload);
        add("summon_basic", SummonGameTests::basic);
        add("summon_no_next_block", SummonGameTests::noNextBlock);
        add("summon_block_not_paid", SummonGameTests::blockNotPaid);
        add("summon_with_reach", SummonGameTests::withReach);
        add("summon_in_payload", SummonGameTests::inPayload);
        add("summon_turret_rhythm", SummonGameTests::turretRhythm);
        add("summon_turret_stops_on_failure", SummonGameTests::turretStopsOnFailure);
        add("summon_turret_summons", SummonGameTests::turretSummons);
        add("summon_turret_locked", SummonGameTests::turretLocked);

        add("world_projectile_poisons", WorldGameTests::projectilePoisons);
        add("world_harmless_explosion_heals", WorldGameTests::harmlessExplosionHeals);
        add("world_place_encases_caster", WorldGameTests::placeEncasesCaster);
        add("world_place_through_wall", WorldGameTests::placeThroughWall);
        add("world_break_with_reach", WorldGameTests::breakWithReach);
        add("world_payload_breaks_hit_block", WorldGameTests::payloadBreaksHitBlock);
        add("world_summon_places_turret", WorldGameTests::summonPlacesTurret);
        add("world_turret_casts", WorldGameTests::turretCasts);
        add("world_turret_untouchable", WorldGameTests::turretUntouchable);
        add("world_turret_failure_unlocks", WorldGameTests::turretFailureUnlocks);
        add("world_turret_expires", WorldGameTests::turretExpires);
    }

    private static void add(String name, Consumer<GameTestHelper> test) {
        TESTS.put(name, TEST_FUNCTIONS.register(name, () -> test));
    }


    //> BINDING
    // Every test function becomes a required test with an empty environment in the test arena.

    // TestData arguments: environment, structure, max ticks, setup ticks, required, rotation,
    // manual only, max attempts, required successes, sky access, padding.
    public static void registerTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(
                Identifier.fromNamespaceAndPath(Arcanamod.MODID, "default"),
                new TestEnvironmentDefinition.AllOf(List.of()));
        TESTS.forEach((name, function) -> event.registerTest(
                Identifier.fromNamespaceAndPath(Arcanamod.MODID, name),
                new FunctionGameTestInstance(function.getKey(),
                        new TestData<>(environment, TEST_ARENA, TIMEOUT_TICKS, SETUP_TICKS, true,
                                Rotation.NONE, false, 1, 1, true, 0))));
    }
}
