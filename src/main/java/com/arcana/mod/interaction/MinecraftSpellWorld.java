package com.arcana.mod.interaction;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

import com.arcana.mod.effectstats.BlockStats;
import com.arcana.mod.effectstats.ExplosionStats;
import com.arcana.mod.effectstats.PotionStats;
import com.arcana.mod.effectstats.ProjectileKind;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.effectstats.SpellPotion;
import com.arcana.mod.effectstats.SummonStats;
import com.arcana.mod.engine.SpellPayload;
import com.arcana.mod.engine.WandMirror;
import com.arcana.mod.entity.Projectile;
import com.arcana.mod.entity.Turret;
import com.arcana.mod.wand.TurretWand;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// SpellWorld backed by a real level: the only place where spell effects call Minecraft's world API.
// One instance is created for each cast, bound to its origin: the caster of a wand use
// (fromCaster), the point where a spell expired, for its payload (atExpiry), or a turret (fromTurret).
public class MinecraftSpellWorld implements SpellWorld {

    //> ORIGIN
    // Where effects start and who they belong to. The source is the caster that queries look at;
    // the owner is the entity damage is attributed to (null if it is no longer loaded). Effects
    // with range move ahead along the facing direction. The anchor is the caster as projectiles
    // see it, for orbits, boomerangs and homing on the caster: the entity if it stays in the
    // world, and its position otherwise.

    // Sets the direction and speed of a projectile that has already been positioned, strayed from
    // the aim by the given inaccuracy (vanilla's units).
    @FunctionalInterface
    private interface Aim {
        void shoot(Projectile projectile, float speed, float inaccuracy);
    }

    // Launch point below the caster's eye height, in blocks.
    private static final double LAUNCH_OFFSET_BELOW_EYES = 0.1;
    // Random spread of every launch, before the projectile's own spread (same scale as vanilla
    // throwables).
    private static final float LAUNCH_INACCURACY = 1.0F;

    private final Level level;
    private final Entity source;
    private final @Nullable Entity owner;
    private final Vec3 launchPosition;
    private final Vec3 effectPosition;
    private final Vec3 facing;
    private final @Nullable BlockPos hitBlock;
    private final @Nullable Entity anchor;
    private final Vec3 anchorPosition;
    private final Aim aim;

    private MinecraftSpellWorld(Level level, Entity source, @Nullable Entity owner, Vec3 launchPosition,
                                Vec3 effectPosition, Vec3 facing, @Nullable BlockPos hitBlock,
                                @Nullable Entity anchor, Vec3 anchorPosition, Aim aim) {
        this.level = Objects.requireNonNull(level);
        this.source = Objects.requireNonNull(source);
        this.owner = owner;
        this.launchPosition = Objects.requireNonNull(launchPosition);
        this.effectPosition = Objects.requireNonNull(effectPosition);
        this.facing = Objects.requireNonNull(facing);
        this.hitBlock = hitBlock;
        this.anchor = anchor;
        this.anchorPosition = Objects.requireNonNull(anchorPosition);
        this.aim = Objects.requireNonNull(aim);
    }

    // A wand use: projectiles leave just below the caster's eyes where it is looking, carrying
    // the caster's own movement, and the other effects happen at its feet. Range moves them where
    // it is looking. The caster is the anchor.
    public static MinecraftSpellWorld fromCaster(Level level, LivingEntity caster) {
        Vec3 launch = new Vec3(caster.getX(), caster.getEyeY() - LAUNCH_OFFSET_BELOW_EYES, caster.getZ());
        return new MinecraftSpellWorld(level, caster, caster, launch, caster.position(), caster.getLookAngle(), null,
                caster, caster.position(),
                (projectile, speed, inaccuracy) -> projectile.shootFromRotation(
                        caster, caster.getXRot(), caster.getYRot(), 0.0F, speed, inaccuracy));
    }

    // The payload of an expiring spell: every effect starts at the given position, projectiles fly
    // in the given direction (also the direction of range), and the expiring spell is the caster.
    // Damage stays attributed to the spell's owner. If the spell expired against a block, that
    // block is given, for Break block. The expiring spell is about to disappear, so the anchor is
    // the point where it expired, with no entity.
    public static MinecraftSpellWorld atExpiry(Level level, Entity expiringSpell, @Nullable Entity owner,
                                               Vec3 position, Vec3 direction, @Nullable BlockPos hitBlock) {
        return new MinecraftSpellWorld(level, expiringSpell, owner, position, position, direction.normalize(),
                hitBlock, null, position,
                (projectile, speed, inaccuracy) -> projectile.shoot(direction.x, direction.y, direction.z, speed, inaccuracy));
    }

    // A turret's cast: every effect starts at the center of the turret and goes where it faces.
    // Damage is attributed to the turret's owner. The turret is the caster and the anchor.
    public static MinecraftSpellWorld fromTurret(Level level, Turret turret, @Nullable Entity owner) {
        Vec3 center = turret.center();
        Vec3 facing = turret.getLookAngle();
        return new MinecraftSpellWorld(level, turret, owner, center, center, facing, null, turret, turret.position(),
                (projectile, speed, inaccuracy) -> projectile.shoot(facing.x, facing.y, facing.z, speed, inaccuracy));
    }

    // The given starting point moved the given range ahead, through any block in the way.
    private Vec3 ahead(Vec3 start, float range) {
        return start.add(facing.scale(range));
    }


    //> EFFECTS
    // Spawning entities and explosions in the level.

    // The projectile leaves at its launch speed (below its top speed for a missile), strayed by
    // the launch inaccuracy plus its own spread, and is then anchored to the caster.
    @Override
    public void launchProjectile(ProjectileKind kind, ProjectileStats stats, Optional<SpellPayload> payload) {
        Projectile projectile = new Projectile(level, kind, stats, payload);
        projectile.setOwner(owner);
        projectile.setPos(ahead(launchPosition, stats.range()));
        aim.shoot(projectile, stats.launchSpeed(), LAUNCH_INACCURACY + stats.spreadDegrees());
        projectile.anchorTo(anchor, anchorPosition);

        level.addFreshEntity(projectile);
    }

    // The turret appears with its center at the launch point (moved ahead by range), facing the
    // origin's direction, and locks the summoning wand for its lifetime.
    @Override
    public void summonTurret(SummonStats stats, SpellPayload payload, float mana) {
        WandMirror summoner = payload.wand();
        long now = level.getGameTime();
        if (summoner.isLockedAt(now)) return;

        long expiry = now + Turret.lifetimeTicks();
        Turret turret = new Turret(level, TurretWand.of(payload, mana, now), summoner, owner, expiry);
        turret.placeAt(ahead(launchPosition, stats.range()), facing);
        if (level.addFreshEntity(turret)) {
            summoner.lockUntil(expiry);
        }
    }

    // Blocks are never destroyed (ExplosionInteraction.NONE), and fires are set if the explosion
    // has fire seconds. The explosion has no source entity, because vanilla never hurts an
    // explosion's source: that way it also hits the caster at whose feet it happens. The damage is
    // still attributed to the owner, scaled by the damage stat. Then every living entity within
    // vanilla's damage reach gets the potion effects.
    @Override
    public void explode(ExplosionStats stats) {
        Vec3 center = ahead(effectPosition, stats.range());
        DamageSource damage = level.damageSources().explosion(null, owner);
        level.explode(null, damage, new ScaledDamage(stats.damage()), center.x, center.y, center.z,
                stats.radius(), stats.fireSeconds() > 0F, Level.ExplosionInteraction.NONE);

        if (!stats.potions().isEmpty()) {
            double reach = stats.radius() * EXPLOSION_REACH_PER_RADIUS;
            AABB box = AABB.ofSize(center, reach * 2, reach * 2, reach * 2);
            for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> e.isAlive() && e.distanceToSqr(center) <= reach * reach)) {
                givePotions(entity, stats.potions(), owner);
            }
        }
    }


    //> EXPLOSION DAMAGE
    // Vanilla computes the damage of each entity from the radius and its distance; the damage stat
    // only scales it.

    // How far an explosion reaches entities, relative to its radius (vanilla: twice the radius).
    private static final double EXPLOSION_REACH_PER_RADIUS = 2.0;

    // Scales vanilla's damage by a multiplier. With 0, no entity is damaged at all, but vanilla
    // still pushes them.
    private static final class ScaledDamage extends ExplosionDamageCalculator {
        private final float multiplier;

        ScaledDamage(float multiplier) {
            this.multiplier = multiplier;
        }

        @Override
        public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
            return multiplier > 0F && super.shouldDamageEntity(explosion, entity);
        }

        @Override
        public float getEntityDamageAmount(Explosion explosion, Entity entity, float exposure) {
            return super.getEntityDamageAmount(explosion, entity, exposure) * multiplier;
        }
    }


    //> POTIONS
    // Potion effects given by explosions here and by spell projectiles when they hit.

    // Vanilla effect of each spell potion.
    private static final Map<SpellPotion, Holder<MobEffect>> VANILLA_EFFECTS = Map.of(
            SpellPotion.POISON, MobEffects.POISON,
            SpellPotion.SLOWNESS, MobEffects.SLOWNESS,
            SpellPotion.BLINDNESS, MobEffects.BLINDNESS,
            SpellPotion.REGENERATION, MobEffects.REGENERATION);

    // Gives every potion effect to the target, if it is a living entity, for the fixed duration
    // and at its level (vanilla amplifiers start at 0 for level 1). The source is the entity the
    // effect is attributed to, if any.
    public static void givePotions(Entity target, PotionStats potions, @Nullable Entity source) {
        if (!(target instanceof LivingEntity living)) return;

        int ticks = Math.round(PotionStats.DURATION_SECONDS * SharedConstants.TICKS_PER_SECOND);
        for (Map.Entry<SpellPotion, Integer> potion : potions.levels().entrySet()) {
            living.addEffect(new MobEffectInstance(VANILLA_EFFECTS.get(potion.getKey()), ticks, potion.getValue() - 1),
                    source);
        }
    }


    //> BLOCKS
    // Placing and breaking blocks where the effect happens.

    // Puts cobblestone in the block at the effect's point if that block can be replaced (air,
    // water, grass...). An entity in the way does not stop it: it ends up inside the block.
    @Override
    public void placeBlock(BlockStats stats) {
        BlockPos pos = BlockPos.containing(ahead(effectPosition, stats.range()));
        if (!mayModify(pos) || !level.getBlockState(pos).canBeReplaced()) return;

        BlockState cobblestone = Blocks.COBBLESTONE.defaultBlockState();
        level.setBlockAndUpdate(pos, cobblestone);
        SoundType sound = cobblestone.getSoundType();
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, sound.getVolume(), sound.getPitch());
    }

    // Breaks the block at the effect's point, or the block the expiring spell hit if it has no
    // range, dropping its items (and the contents of a container). Air, liquids and unbreakable
    // blocks are left alone.
    @Override
    public void breakBlock(BlockStats stats) {
        BlockPos pos = hitBlock != null && stats.range() == 0F
                ? hitBlock
                : BlockPos.containing(ahead(effectPosition, stats.range()));
        BlockState state = level.getBlockState(pos);
        if (!mayModify(pos) || state.isAir() || state.getBlock() instanceof LiquidBlock
                || state.getDestroySpeed(level, pos) < 0F) return;

        level.destroyBlock(pos, true, owner);
    }

    // A block may be changed if it is inside the world and its border and, when the spell has an
    // owner, the owner may interact with it (spawn protection for players).
    private boolean mayModify(BlockPos pos) {
        return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos)
                && (owner == null || level.mayInteract(owner, pos));
    }


    //> QUERIES
    // Read straight from the caster.

    @Override
    public boolean isCasterOnFire() {
        return source.isOnFire();
    }
}
