package com.arcana.mod.debug;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.arcana.mod.card.SpellModifier;
import com.arcana.mod.debug.SpellTestKit.FixedWandMirror;
import com.arcana.mod.effectstats.BlockStats;
import com.arcana.mod.effectstats.ExplosionStats;
import com.arcana.mod.effectstats.HomingTarget;
import com.arcana.mod.effectstats.PotionStats;
import com.arcana.mod.effectstats.ProjectileKind;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.effectstats.SpellPotion;
import com.arcana.mod.effectstats.SummonStats;
import com.arcana.mod.effectstats.TrajectoryStats;
import com.arcana.mod.engine.SpellPayload;
import com.arcana.mod.engine.WandMirror;
import com.arcana.mod.entity.Projectile;
import com.arcana.mod.entity.Turret;
import com.arcana.mod.interaction.MinecraftSpellWorld;
import com.arcana.mod.registry.ModCards;
import com.arcana.mod.registry.ModEntities;
import com.arcana.mod.wand.LiveWandMirror;
import com.arcana.mod.wand.TurretWand;
import com.arcana.mod.wand.WandMirrors;
import com.arcana.mod.wand.WandState;
import com.arcana.mod.wand.WandStats;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// Game tests of MinecraftSpellWorld and the spell projectile in a real level, with real entities.
// Pigs without AI stand in for casters and targets: the game tests' mock player is always in
// creative mode, so it cannot be hurt. Positions are inside the test arena (see ArcanaGameTests),
// standing on its floor.
final class WorldGameTests {

    //> DAMAGE
    // Effects hurt what they should, the caster included.

    private WorldGameTests() {}

    // An explosion at the caster's feet hurts the caster.
    static void explosionHurtsCaster(GameTestHelper helper) {
        Pig caster = helper.spawnWithNoFreeWill(EntityTypes.PIG, 3, 0, 4);
        MinecraftSpellWorld.fromCaster(helper.getLevel(), caster).explode(ExplosionStats.from(new SpellModifier()));
        helper.assertTrue(caster.getHealth() < caster.getMaxHealth(),
                "the explosion did not hurt its caster: health " + caster.getHealth());
        helper.succeed();
    }

    // Three pellets that hit a pig in the same tick all count, despite the invulnerability that
    // follows a hit: 10 - 3 x 3 = 1. They are fired without spread or gravity, from 6 blocks away,
    // by a launcher with no owner.
    static void pelletsSkipInvulnerability(GameTestHelper helper) {
        Pig target = helper.spawnWithNoFreeWill(EntityTypes.PIG, 3, 0, 1);
        Pig shooter = helper.spawnWithNoFreeWill(EntityTypes.PIG, 0, 0, 8); // only the caster for queries, out of the way
        ProjectileStats base = ProjectileStats.PELLET_BASE;
        ProjectileStats straight = new ProjectileStats(base.damage(), base.speed(), base.fireSeconds(), 0F,
                base.lifetimeSeconds(), base.acceleration(), base.launchSpeedRatio(), 0F, base.trajectory(),
                base.range(), base.potions());

        Vec3 from = target.position().add(0, 0.5, 6);
        Vec3 direction = target.position().add(0, 0.5, 0).subtract(from);
        MinecraftSpellWorld world = MinecraftSpellWorld.atExpiry(helper.getLevel(), shooter, null, from, direction, null);
        for (int i = 0; i < 3; i++) {
            world.launchProjectile(ProjectileKind.PELLET, straight, Optional.empty());
        }
        helper.succeedWhen(() -> helper.assertTrue(target.getHealth() == 1F,
                "expected the pig at 1 health after three pellets, but it has " + target.getHealth()));
    }


    //> FLIGHT
    // How a missile moves.

    // A missile fired straight up leaves at 10% of its top speed and accelerates, never going
    // over it: faster after 5 ticks, close to the top speed (3) after 60.
    static void missileAccelerates(GameTestHelper helper) {
        Pig shooter = helper.spawnWithNoFreeWill(EntityTypes.PIG, 3, 0, 4);
        Vec3 from = shooter.position().add(0, 2, 0);
        MinecraftSpellWorld.atExpiry(helper.getLevel(), shooter, null, from, new Vec3(0, 1, 0), null)
                .launchProjectile(ProjectileKind.MISSILE, ProjectileStats.MISSILE_BASE, Optional.empty());
        List<Projectile> launched = helper.getLevel().getEntitiesOfClass(Projectile.class, new AABB(from, from).inflate(1));
        helper.assertTrue(launched.size() == 1, "expected one missile, found " + launched.size());
        Projectile missile = launched.getFirst();
        float launchSpeed = ProjectileStats.MISSILE_BASE.launchSpeed();
        float topSpeed = ProjectileStats.MISSILE_BASE.speed();

        helper.runAfterDelay(5, () -> {
            double speed = missile.getDeltaMovement().length();
            helper.assertTrue(speed > launchSpeed, "the missile did not accelerate: speed " + speed);
        });
        helper.runAfterDelay(60, () -> {
            double speed = missile.getDeltaMovement().length();
            helper.assertTrue(speed > topSpeed * 0.9 && speed <= topSpeed,
                    "expected the missile close to its top speed " + topSpeed + ", but it flies at " + speed);
            helper.succeed();
        });
    }


    //> TRAJECTORIES
    // Trajectory tags in flight. The projectiles fly without gravity, so only their trajectory
    // bends them.

    // Homing (all) at 30 degrees per tick turns a slow projectile fired straight ahead (+z) into a
    // pig off to the side, which it would miss flying straight. The shooter pig only stands in as
    // the caster, behind the launch point.
    static void homingHitsTarget(GameTestHelper helper) {
        Pig target = helper.spawnWithNoFreeWill(EntityTypes.PIG, 1, 0, 7);
        Pig shooter = helper.spawnWithNoFreeWill(EntityTypes.PIG, 6, 0, 0);
        Vec3 from = shooter.position().add(-3, 0.5, 1);

        MinecraftSpellWorld.atExpiry(helper.getLevel(), shooter, null, from, new Vec3(0, 0, 1), null)
                .launchProjectile(ProjectileKind.SPELL, flying(0.5F, homing(HomingTarget.ALL)), Optional.empty());
        Projectile projectile = launchedAt(helper, from);

        helper.runAfterDelay(2, () -> helper.assertTrue(projectile.getHomingTargetId() == target.getId(),
                "expected the pig as homing target, got entity " + projectile.getHomingTargetId()));
        helper.succeedWhen(() -> helper.assertTrue(target.getHealth() < target.getMaxHealth(),
                "the homing projectile did not hit the pig"));
    }

    // An armor stand closer than a pig, both ahead: Homing (all) leaves the stand out and picks
    // the pig, while Homing (armor stands) picks the stand.
    static void homingArmorStands(GameTestHelper helper) {
        ArmorStand stand = helper.spawn(EntityTypes.ARMOR_STAND, 4, 0, 3);
        Pig pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, 2, 0, 7);
        Pig shooter = helper.spawnWithNoFreeWill(EntityTypes.PIG, 6, 0, 0);
        Vec3 from = shooter.position().add(-3, 0.5, 1);
        MinecraftSpellWorld world = MinecraftSpellWorld.atExpiry(helper.getLevel(), shooter, null, from, new Vec3(0, 0, 1), null);

        world.launchProjectile(ProjectileKind.SPELL, flying(0.5F, homing(HomingTarget.ALL)), Optional.empty());
        Projectile all = launchedAt(helper, from);
        world.launchProjectile(ProjectileKind.SPELL, flying(0.5F, homing(HomingTarget.ARMOR_STANDS)), Optional.empty());
        Projectile stands = helper.getLevel().getEntitiesOfClass(Projectile.class, new AABB(from, from).inflate(1))
                .stream().filter(projectile -> projectile != all).findFirst().orElseThrow();

        helper.runAfterDelay(2, () -> {
            helper.assertTrue(all.getHomingTargetId() == pig.getId(),
                    "Homing (all) should pick the pig, got entity " + all.getHomingTargetId());
            helper.assertTrue(stands.getHomingTargetId() == stand.getId(),
                    "Homing (armor stands) should pick the stand, got entity " + stands.getHomingTargetId());
            helper.succeed();
        });
    }

    // A boomerang fired straight up by a pig flies away for 3 s, then turns back towards it: it
    // is closer to the pig at tick 85 than at tick 55.
    static void boomerangReturns(GameTestHelper helper) {
        Pig caster = helper.spawnWithNoFreeWill(EntityTypes.PIG, 3, 0, 4);
        caster.setXRot(-90F); // looking straight up
        TrajectoryStats boomerang = new TrajectoryStats(0F, Set.of(), 0F, TrajectoryStats.MAX_BOOMERANG_DEGREES, 0F);
        MinecraftSpellWorld.fromCaster(helper.getLevel(), caster)
                .launchProjectile(ProjectileKind.SPELL, flying(1.5F, boomerang), Optional.empty());
        Projectile projectile = launchedAt(helper, caster.getEyePosition());

        double[] awayDistance = new double[1];
        helper.runAfterDelay(55, () -> awayDistance[0] = projectile.distanceTo(caster));
        helper.runAfterDelay(85, () -> {
            helper.assertTrue(!projectile.isRemoved(), "the boomerang expired before returning");
            double backDistance = projectile.distanceTo(caster);
            helper.assertTrue(backDistance < awayDistance[0], "the boomerang did not come back: "
                    + awayDistance[0] + " blocks away at tick 55, " + backDistance + " at tick 85");
            helper.succeed();
        });
    }

    // A projectile orbiting a pig for 1 s stays exactly 3 blocks away from it, horizontally, and
    // then leaves the orbit: it moves away, or hits the arena's wall and expires.
    static void orbitCirclesCaster(GameTestHelper helper) {
        Pig caster = helper.spawnWithNoFreeWill(EntityTypes.PIG, 3, 0, 4);
        TrajectoryStats orbit = new TrajectoryStats(0F, Set.of(), 0F, 0F, 1F);
        MinecraftSpellWorld.fromCaster(helper.getLevel(), caster)
                .launchProjectile(ProjectileKind.SPELL, flying(1.5F, orbit), Optional.empty());
        Projectile projectile = launchedAt(helper, caster.getEyePosition());

        for (int tick : new int[] {5, 10, 15}) {
            helper.runAfterDelay(tick, () -> {
                double distance = projectile.position().subtract(caster.position()).horizontalDistance();
                helper.assertTrue(Math.abs(distance - TrajectoryStats.ORBIT_RADIUS) < 0.05,
                        "expected the orbit at 3 blocks at tick " + tick + ", but it is at " + distance);
            });
        }
        helper.runAfterDelay(25, () -> {
            double distance = projectile.position().subtract(caster.position()).horizontalDistance();
            helper.assertTrue(projectile.isRemoved() || distance > 3.2,
                    "the projectile did not leave its orbit: still " + distance + " blocks away");
            helper.succeed();
        });
    }

    // A slow projectile with a wave of amplitude 1, fired straight ahead (+z), is a full block to
    // the side at a quarter of the period (age 5) and back on its line at half of it (age 10). Its
    // first tick is at age 1, so after a delay of d ticks it shows the offset of age d + 1. Its
    // velocity stays straight ahead: the sway does not build up.
    static void waveSways(GameTestHelper helper) {
        Pig shooter = helper.spawnWithNoFreeWill(EntityTypes.PIG, 6, 0, 8);
        Vec3 from = shooter.position().add(-3, 1, -8);
        TrajectoryStats wave = new TrajectoryStats(0F, Set.of(), 1F, 0F, 0F);
        MinecraftSpellWorld.atExpiry(helper.getLevel(), shooter, null, from, new Vec3(0, 0, 1), null)
                .launchProjectile(ProjectileKind.SPELL, flying(0.5F, wave), Optional.empty());
        Projectile projectile = launchedAt(helper, from);

        helper.runAfterDelay(4, () -> {
            double side = Math.abs(projectile.getX() - from.x);
            helper.assertTrue(side > 0.9, "expected the wave 1 block to the side at age 5, got " + side);
            helper.assertTrue(Math.abs(projectile.getDeltaMovement().x) < 0.05,
                    "the sway built up into the velocity: " + projectile.getDeltaMovement());
        });
        helper.runAfterDelay(9, () -> {
            double side = Math.abs(projectile.getX() - from.x);
            helper.assertTrue(side < 0.1, "expected the wave back on its line at age 10, got " + side);
            helper.succeed();
        });
    }


    //> POTIONS AND BLOCKS
    // Potion effects, Harmless, the block effects and Reach in a real level.

    // A Harmless projectile with Poison 2 poisons the pig it hits (amplifier 1) without hurting it.
    static void projectilePoisons(GameTestHelper helper) {
        Pig target = helper.spawnWithNoFreeWill(EntityTypes.PIG, 3, 0, 1);
        Pig shooter = helper.spawnWithNoFreeWill(EntityTypes.PIG, 0, 0, 8);
        ProjectileStats harmless = flying(1F, TrajectoryStats.NONE);
        ProjectileStats poisoned = new ProjectileStats(0F, harmless.speed(), harmless.fireSeconds(), harmless.gravity(),
                harmless.lifetimeSeconds(), harmless.acceleration(), harmless.launchSpeedRatio(),
                harmless.spreadDegrees(), harmless.trajectory(), harmless.range(),
                new PotionStats(Map.of(SpellPotion.POISON, 2)));

        Vec3 from = target.position().add(0, 0.5, 4);
        Vec3 direction = target.position().add(0, 0.5, 0).subtract(from);
        MinecraftSpellWorld.atExpiry(helper.getLevel(), shooter, null, from, direction, null)
                .launchProjectile(ProjectileKind.SPELL, poisoned, Optional.empty());

        helper.succeedWhen(() -> {
            MobEffectInstance poison = target.getEffect(MobEffects.POISON);
            helper.assertTrue(poison != null, "the projectile did not poison the pig");
            helper.assertTrue(poison.getAmplifier() == 1, "expected poison amplifier 1, got " + poison.getAmplifier());
            helper.assertTrue(target.getHealth() == target.getMaxHealth(),
                    "the harmless projectile hurt the pig: health " + target.getHealth());
            helper.assertTrue(target.hurtTime == 0, "the harmless projectile hit the pig: hurt time " + target.hurtTime);
        });
    }

    // A Harmless explosion with Regeneration at a hurt caster's feet: no damage, and regeneration
    // for the caster and a pig 2 blocks away, but not for one 5 blocks away (reach: 2 x radius 2).
    static void harmlessExplosionHeals(GameTestHelper helper) {
        Pig caster = helper.spawnWithNoFreeWill(EntityTypes.PIG, 3, 0, 4);
        Pig near = helper.spawnWithNoFreeWill(EntityTypes.PIG, 3, 0, 6);
        Pig far = helper.spawnWithNoFreeWill(EntityTypes.PIG, 0, 0, 0);
        caster.setHealth(5F);

        MinecraftSpellWorld.fromCaster(helper.getLevel(), caster)
                .explode(new ExplosionStats(2F, 0F, 0F, 0F, new PotionStats(Map.of(SpellPotion.REGENERATION, 1))));
        helper.assertTrue(caster.getHealth() == 5F, "the harmless explosion hurt its caster: health " + caster.getHealth());
        helper.assertTrue(caster.hurtTime == 0, "the harmless explosion hit its caster: hurt time " + caster.hurtTime);
        helper.assertTrue(caster.hasEffect(MobEffects.REGENERATION), "the caster got no regeneration");
        helper.assertTrue(near.hasEffect(MobEffects.REGENERATION), "the near pig got no regeneration");
        helper.assertFalse(far.hasEffect(MobEffects.REGENERATION), "the far pig got regeneration");
        helper.succeed();
    }

    // Place cobblestone with no range fills the caster's own block, with the caster inside.
    static void placeEncasesCaster(GameTestHelper helper) {
        Pig caster = facingSouth(helper.spawnWithNoFreeWill(EntityTypes.PIG, 3, 0, 4));
        MinecraftSpellWorld.fromCaster(helper.getLevel(), caster).placeBlock(new BlockStats(0F));
        helper.assertBlockPresent(Blocks.COBBLESTONE, 3, 0, 4);
        helper.succeed();
    }

    // Place cobblestone with range 2 goes through a stone wall: the block behind it is filled and
    // the wall stays.
    static void placeThroughWall(GameTestHelper helper) {
        helper.setBlock(3, 0, 5, Blocks.STONE);
        Pig caster = facingSouth(helper.spawnWithNoFreeWill(EntityTypes.PIG, 3, 0, 4));
        MinecraftSpellWorld.fromCaster(helper.getLevel(), caster).placeBlock(new BlockStats(2F));
        helper.assertBlockPresent(Blocks.STONE, 3, 0, 5);
        helper.assertBlockPresent(Blocks.COBBLESTONE, 3, 0, 6);
        helper.succeed();
    }

    // Break block with range 2 breaks stone, but not bedrock.
    static void breakWithReach(GameTestHelper helper) {
        helper.setBlock(1, 0, 6, Blocks.STONE);
        helper.setBlock(5, 0, 6, Blocks.BEDROCK);
        Pig stoneCaster = facingSouth(helper.spawnWithNoFreeWill(EntityTypes.PIG, 1, 0, 4));
        Pig bedrockCaster = facingSouth(helper.spawnWithNoFreeWill(EntityTypes.PIG, 5, 0, 4));

        MinecraftSpellWorld.fromCaster(helper.getLevel(), stoneCaster).breakBlock(new BlockStats(2F));
        MinecraftSpellWorld.fromCaster(helper.getLevel(), bedrockCaster).breakBlock(new BlockStats(2F));
        helper.assertBlockPresent(Blocks.AIR, 1, 0, 6);
        helper.assertBlockPresent(Blocks.BEDROCK, 5, 0, 6);
        helper.succeed();
    }

    // A real payload on expiry: a projectile with a Break block payload hits a stone block, and the
    // payload breaks that block, although it expires just outside its face.
    static void payloadBreaksHitBlock(GameTestHelper helper) {
        helper.setBlock(3, 0, 6, Blocks.STONE);
        Pig shooter = helper.spawnWithNoFreeWill(EntityTypes.PIG, 0, 0, 0);
        SpellPayload payload = new SpellPayload(List.of(ModCards.BREAK_BLOCK.get()), 0, false, 100F, 15F,
                new FixedWandMirror(100F));

        Vec3 from = helper.absoluteVec(new Vec3(3.5, 0.5, 2.5));
        MinecraftSpellWorld.atExpiry(helper.getLevel(), shooter, null, from, new Vec3(0, 0, 1), null)
                .launchProjectile(ProjectileKind.SPELL, flying(1F, TrajectoryStats.NONE), Optional.of(payload));
        helper.succeedWhen(() -> helper.assertBlockPresent(Blocks.AIR, 3, 0, 6));
    }


    //> TURRETS
    // Where a turret appears, what it casts, what cannot touch it and how it frees its wand. The
    // summoning wand is a live mirror with a random id, so tests running together never share it.

    // A turret summoned with range 2 appears with its center 2 blocks ahead of the caster's launch
    // point, facing where the caster looks, and locks the summoning wand. While it lives, the
    // same wand summons no other turret.
    static void summonPlacesTurret(GameTestHelper helper) {
        Pig caster = facingSouth(helper.spawnWithNoFreeWill(EntityTypes.PIG, 3, 0, 1));
        LiveWandMirror mirror = newMirror();
        SpellPayload payload = new SpellPayload(List.of(ModCards.PROJECTILE.get()), 0, false, 100F, 0F, mirror);
        MinecraftSpellWorld world = MinecraftSpellWorld.fromCaster(helper.getLevel(), caster);

        world.summonTurret(new SummonStats(2F), payload, 100F);
        Turret turret = helper.findOneEntity(ModEntities.TURRET.get());
        Vec3 expected = new Vec3(caster.getX(), caster.getEyeY() - 0.1, caster.getZ() + 2);
        helper.assertTrue(turret.center().distanceTo(expected) < 0.01,
                "expected the turret at " + expected + " but it is at " + turret.center());
        helper.assertTrue(turret.getLookAngle().distanceTo(new Vec3(0, 0, 1)) < 0.01,
                "expected the turret to face south but it faces " + turret.getLookAngle());
        helper.assertTrue(mirror.isLockedAt(helper.getLevel().getGameTime()), "the summoning wand is not locked");

        world.summonTurret(new SummonStats(0F), payload, 100F);
        helper.assertTrue(helper.getEntities(ModEntities.TURRET.get()).size() == 1,
                "a locked wand summoned a second turret");
        helper.succeed();
    }

    // A turret casts its block as soon as it appears: a projectile of the caster's, flying south.
    static void turretCasts(GameTestHelper helper) {
        Pig caster = facingSouth(helper.spawnWithNoFreeWill(EntityTypes.PIG, 3, 0, 1));
        SpellPayload payload = new SpellPayload(List.of(ModCards.PROJECTILE.get()), 0, false, 100F, 0F, newMirror());
        MinecraftSpellWorld.fromCaster(helper.getLevel(), caster).summonTurret(new SummonStats(0F), payload, 100F);

        helper.succeedWhen(() -> {
            List<Projectile> projectiles = helper.getEntities(ModEntities.PROJECTILE.get());
            helper.assertTrue(projectiles.size() == 1, "expected one projectile but there are " + projectiles.size());
            Projectile projectile = projectiles.getFirst();
            helper.assertTrue(projectile.getOwner() == caster, "the projectile is not the caster's");
            helper.assertTrue(projectile.getDeltaMovement().z > 0, "the projectile does not fly south");
        });
    }

    // Nothing hurts a turret, and projectiles fly through it: one launched at a pig behind a
    // turret hits the pig (10 - 4). The turret's wand is locked so it does not cast.
    static void turretUntouchable(GameTestHelper helper) {
        Pig target = helper.spawnWithNoFreeWill(EntityTypes.PIG, 3, 0, 6);
        Pig shooter = helper.spawnWithNoFreeWill(EntityTypes.PIG, 0, 0, 8); // only the caster for queries, out of the way
        Turret turret = idleTurret(helper, newMirror(), target.position().add(0, 0.5, -3), helper.getLevel().getGameTime() + 100);

        helper.assertFalse(turret.hurtServer(helper.getLevel(), helper.getLevel().damageSources().generic(), 10F),
                "the turret was hurt");
        Vec3 from = target.position().add(0, 0.5, -5);
        MinecraftSpellWorld.atExpiry(helper.getLevel(), shooter, null, from, new Vec3(0, 0, 1), null)
                .launchProjectile(ProjectileKind.SPELL, flying(1F, TrajectoryStats.NONE), Optional.empty());
        helper.succeedWhen(() -> helper.assertTrue(target.getHealth() == 6F,
                "expected the pig behind the turret at 6 health, but it has " + target.getHealth()));
    }

    // A turret whose block fails disappears at its first cast and unlocks the summoning wand.
    static void turretFailureUnlocks(GameTestHelper helper) {
        Pig caster = facingSouth(helper.spawnWithNoFreeWill(EntityTypes.PIG, 3, 0, 1));
        LiveWandMirror mirror = newMirror();
        SpellPayload payload = new SpellPayload(List.of(ModCards.FAILURE.get()), 0, false, 100F, 0F, mirror);
        MinecraftSpellWorld.fromCaster(helper.getLevel(), caster).summonTurret(new SummonStats(0F), payload, 100F);
        helper.assertTrue(mirror.isLockedAt(helper.getLevel().getGameTime()), "the summoning wand is not locked");

        helper.succeedWhen(() -> {
            helper.assertEntityNotPresent(ModEntities.TURRET.get());
            helper.assertFalse(mirror.isLockedAt(helper.getLevel().getGameTime()), "the summoning wand is still locked");
        });
    }

    // A turret disappears when its time is over, and the summoning wand is free again. Its lifetime
    // is shortened to 5 ticks here, since the real one is longer than a test.
    static void turretExpires(GameTestHelper helper) {
        LiveWandMirror mirror = newMirror();
        long expiry = helper.getLevel().getGameTime() + 5;
        idleTurret(helper, mirror, helper.absoluteVec(new Vec3(3.5, 1, 4.5)), expiry);
        mirror.lockUntil(expiry); // as summonTurret does

        helper.runAfterDelay(3, () -> helper.assertEntityPresent(ModEntities.TURRET.get()));
        helper.succeedWhen(() -> {
            helper.assertEntityNotPresent(ModEntities.TURRET.get());
            helper.assertFalse(mirror.isLockedAt(helper.getLevel().getGameTime()), "the summoning wand is still locked");
        });
    }


    //> HELPERS
    // Stats, casters and lookups shared by the tests.

    // Projectile base stats without gravity, at the given speed and with the given trajectory.
    private static ProjectileStats flying(float speed, TrajectoryStats trajectory) {
        ProjectileStats base = ProjectileStats.PROJECTILE_BASE;
        return new ProjectileStats(base.damage(), speed, base.fireSeconds(), 0F, base.lifetimeSeconds(),
                base.acceleration(), base.launchSpeedRatio(), base.spreadDegrees(), trajectory, base.range(),
                base.potions());
    }

    // A live mirror of a new wand with default stats, full of mana.
    private static LiveWandMirror newMirror() {
        return WandMirrors.getOrCreate(UUID.randomUUID(), WandState.DEFAULT, WandStats.DEFAULT);
    }

    // A turret of the given wand facing south with its center at the given point, living until the
    // given game time, whose own wand is locked so that it never casts.
    private static Turret idleTurret(GameTestHelper helper, WandMirror summoner, Vec3 center, long expiry) {
        SpellPayload payload = new SpellPayload(List.of(ModCards.PROJECTILE.get()), 0, false, 100F, 0F, summoner);
        TurretWand wand = TurretWand.of(payload, 100F, 0L);
        wand.lockUntil(Long.MAX_VALUE);
        Turret turret = new Turret(helper.getLevel(), wand, summoner, null, expiry);
        turret.placeAt(center, new Vec3(0, 0, 1));
        helper.getLevel().addFreshEntity(turret);
        return turret;
    }

    // The given pig, turned to look south (+z), level.
    private static Pig facingSouth(Pig pig) {
        pig.setYRot(0F);
        pig.setXRot(0F);
        return pig;
    }

    // The strongest homing towards one kind of target.
    private static TrajectoryStats homing(HomingTarget kind) {
        return new TrajectoryStats(TrajectoryStats.MAX_HOMING_DEGREES, Set.of(kind), 0F, 0F, 0F);
    }

    // The single spell projectile around the given point, just after it was launched.
    private static Projectile launchedAt(GameTestHelper helper, Vec3 point) {
        List<Projectile> launched = helper.getLevel().getEntitiesOfClass(Projectile.class, new AABB(point, point).inflate(1));
        helper.assertTrue(launched.size() == 1, "expected one projectile, found " + launched.size());
        return launched.getFirst();
    }
}
