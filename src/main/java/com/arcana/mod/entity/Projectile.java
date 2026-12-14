package com.arcana.mod.entity;

import java.util.Comparator;
import java.util.Optional;

import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import com.arcana.mod.effectstats.HomingTarget;
import com.arcana.mod.effectstats.ProjectileKind;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.effectstats.TrajectoryStats;
import com.arcana.mod.engine.CastResult;
import com.arcana.mod.engine.ExecutionContext;
import com.arcana.mod.engine.SpellEngine;
import com.arcana.mod.engine.SpellPayload;
import com.arcana.mod.interaction.MinecraftSpellWorld;
import com.arcana.mod.registry.ModEntities;
import com.arcana.mod.wand.SpellTrace;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// Spell projectile launched by the projectile effects (Projectile, Shotgun, Missile) through
// MinecraftSpellWorld, so it is part of the interaction module. It flies with the resolved gravity,
// accelerating up to its top speed if it has acceleration, and bends its path as its trajectory
// says (orbit, boomerang, homing, wave). It damages, ignites and gives potion effects to the
// entity it hits, and expires on any hit or when its lifetime runs out. Expiring casts its
// payload, if it has one (Trigger). It is drawn as its kind's item.
public class Projectile extends ThrowableItemProjectile {

    //> CREATION
    // Constructors and anchoring. Positioning and launching is done by MinecraftSpellWorld.

    // Base stats and no payload unless the projectile is created with them. Not saved: the entity
    // type is registered with noSave() (see ModEntities), so a payload is lost if its chunk unloads.
    // Only the server has them; the client gets what it needs to fly through the synched data.
    private ProjectileStats stats = ProjectileStats.PROJECTILE_BASE;
    private Optional<SpellPayload> payload = Optional.empty();

    public Projectile(EntityType<? extends Projectile> type, Level level) {
        super(type, level);
    }

    // A projectile of the registered type with the given kind, stats and payload, not yet
    // positioned nor added. It is born now, for its trajectory's clock.
    public Projectile(Level level, ProjectileKind kind, ProjectileStats stats, Optional<SpellPayload> payload) {
        this(ModEntities.PROJECTILE.get(), level);
        this.stats = stats;
        this.payload = payload;
        this.setItem(new ItemStack(itemFor(kind)));

        TrajectoryStats trajectory = stats.trajectory();
        this.entityData.set(DATA_GRAVITY, stats.gravity());
        this.entityData.set(DATA_ACCELERATION, stats.acceleration());
        this.entityData.set(DATA_TOP_SPEED, stats.speed());
        this.entityData.set(DATA_BIRTH_TIME, level.getGameTime());
        this.entityData.set(DATA_HOMING_DEGREES, trajectory.homingDegreesPerTick());
        this.entityData.set(DATA_WAVE_AMPLITUDE, trajectory.waveAmplitude());
        this.entityData.set(DATA_BOOMERANG_DEGREES, trajectory.boomerangDegreesPerTick());
        this.entityData.set(DATA_ORBIT_TICKS, Math.round(trajectory.orbitSeconds() * SharedConstants.TICKS_PER_SECOND));
    }

    // Binds an already launched projectile to its caster: the entity, if there is one that stays
    // in the world, and its position otherwise. Also fixes where its orbit starts: at the height it
    // was launched from relative to the caster, in the horizontal direction it was aimed at, and at
    // the speed it was launched with.
    public void anchorTo(@Nullable Entity anchor, Vec3 anchorPosition) {
        this.entityData.set(DATA_ANCHOR_ID, anchor == null ? NO_ENTITY : anchor.getId());
        BlockPos block = BlockPos.containing(anchorPosition);
        this.entityData.set(DATA_ANCHOR_BLOCK, block);
        this.entityData.set(DATA_ANCHOR_OFFSET, new Vector3f((float) (anchorPosition.x - block.getX()),
                (float) (anchorPosition.y - block.getY()), (float) (anchorPosition.z - block.getZ())));

        Vec3 velocity = this.getDeltaMovement();
        Vec3 aim = velocity.horizontalDistanceSqr() > 0 ? velocity : Vec3.directionFromRotation(0F, this.getYRot());
        this.entityData.set(DATA_ORBIT_START_ANGLE, (float) Math.atan2(aim.z, aim.x));
        this.entityData.set(DATA_ORBIT_HEIGHT, (float) (this.getY() - anchorPosition.y));
        this.entityData.set(DATA_LAUNCH_SPEED, (float) velocity.length());
    }


    //> CLIENT SYNC
    // What the client needs to fly the projectile exactly like the server: its physics, its
    // trajectory and its anchor, set once when it is created and launched, and the homing target,
    // set only when it changes. The item drawn is synched by vanilla. The client starts from the
    // Projectile effect's base values until the server's arrive with the entity.

    // Entity id meaning "no entity".
    private static final int NO_ENTITY = -1;

    private static final EntityDataAccessor<Float> DATA_GRAVITY =
            SynchedEntityData.defineId(Projectile.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_ACCELERATION =
            SynchedEntityData.defineId(Projectile.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_TOP_SPEED =
            SynchedEntityData.defineId(Projectile.class, EntityDataSerializers.FLOAT);
    // Game time at creation: the trajectory's age is counted from it, so both sides agree on it.
    private static final EntityDataAccessor<Long> DATA_BIRTH_TIME =
            SynchedEntityData.defineId(Projectile.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> DATA_HOMING_DEGREES =
            SynchedEntityData.defineId(Projectile.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_HOMING_TARGET =
            SynchedEntityData.defineId(Projectile.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_WAVE_AMPLITUDE =
            SynchedEntityData.defineId(Projectile.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_BOOMERANG_DEGREES =
            SynchedEntityData.defineId(Projectile.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_ORBIT_TICKS =
            SynchedEntityData.defineId(Projectile.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ANCHOR_ID =
            SynchedEntityData.defineId(Projectile.class, EntityDataSerializers.INT);
    // The anchor's position as a block plus the offset inside it: a float alone loses precision
    // far from the world's origin.
    private static final EntityDataAccessor<BlockPos> DATA_ANCHOR_BLOCK =
            SynchedEntityData.defineId(Projectile.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Vector3fc> DATA_ANCHOR_OFFSET =
            SynchedEntityData.defineId(Projectile.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> DATA_ORBIT_START_ANGLE =
            SynchedEntityData.defineId(Projectile.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_ORBIT_HEIGHT =
            SynchedEntityData.defineId(Projectile.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_LAUNCH_SPEED =
            SynchedEntityData.defineId(Projectile.class, EntityDataSerializers.FLOAT);

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_GRAVITY, ProjectileStats.PROJECTILE_BASE.gravity());
        builder.define(DATA_ACCELERATION, ProjectileStats.PROJECTILE_BASE.acceleration());
        builder.define(DATA_TOP_SPEED, ProjectileStats.PROJECTILE_BASE.speed());
        builder.define(DATA_BIRTH_TIME, 0L);
        builder.define(DATA_HOMING_DEGREES, 0F);
        builder.define(DATA_HOMING_TARGET, NO_ENTITY);
        builder.define(DATA_WAVE_AMPLITUDE, 0F);
        builder.define(DATA_BOOMERANG_DEGREES, 0F);
        builder.define(DATA_ORBIT_TICKS, 0);
        builder.define(DATA_ANCHOR_ID, NO_ENTITY);
        builder.define(DATA_ANCHOR_BLOCK, BlockPos.ZERO);
        builder.define(DATA_ANCHOR_OFFSET, new Vector3f());
        builder.define(DATA_ORBIT_START_ANGLE, 0F);
        builder.define(DATA_ORBIT_HEIGHT, 0F);
        builder.define(DATA_LAUNCH_SPEED, 0F);
    }


    //> APPEARANCE AND PHYSICS
    // How the projectile looks, falls and accelerates.

    // Speed kept each tick in water, as in vanilla throwables (their value is not exposed).
    private static final float WATER_INERTIA = 0.8F;

    // Drawn when no kind was given (the client before the server's item arrives).
    @Override
    protected Item getDefaultItem() {
        return Items.FIRE_CHARGE;
    }

    // Item each kind is drawn as.
    private static Item itemFor(ProjectileKind kind) {
        return switch (kind) {
            case SPELL -> Items.FIRE_CHARGE;
            case PELLET -> Items.SNOWBALL;
            case MISSILE -> Items.NETHER_STAR;
        };
    }

    // No gravity while orbiting: the orbit fixes the position itself.
    @Override
    protected double getDefaultGravity() {
        return isOrbiting(age()) ? 0.0 : this.entityData.get(DATA_GRAVITY);
    }

    // No drag while orbiting, for the same reason.
    @Override
    protected float getAirDrag() {
        return isOrbiting(age()) ? 1F : super.getAirDrag();
    }

    // Share of its speed the projectile keeps this tick, as vanilla applies it after gravity.
    private float inertia() {
        return this.isInWater() ? WATER_INERTIA : getAirDrag();
    }

    // Gains speed along its direction until it reaches its top speed. Runs on both sides, from the
    // synched data, so the client flies it like the server does.
    private Vec3 accelerate(Vec3 velocity) {
        float acceleration = this.entityData.get(DATA_ACCELERATION);
        if (acceleration <= 0F) return velocity;

        double speed = velocity.length();
        float topSpeed = this.entityData.get(DATA_TOP_SPEED);
        if (speed <= 0 || speed >= topSpeed) return velocity;
        return velocity.scale(Math.min(speed + acceleration, topSpeed) / speed);
    }


    //> TRAJECTORY
    // How the path bends, computed the same way on both sides from the synched data and the age.
    // Each tick one movement steers the velocity, by priority: orbit, then boomerang once it
    // returns, then homing. The wave sways on top of any of them.

    // Direction the projectile advances in, without the wave's sway: what a payload inherits.
    private Vec3 advance = Vec3.ZERO;
    // Whether this side has already sent the projectile off along the orbit's tangent.
    private boolean leftOrbit = false;
    // Sideways offset of the wave already applied to the position, so each tick moves it to the
    // offset of its age. Unknown until the first tick: the server's projectile starts on its line
    // (0), while the client receives a position that already includes the server's offset.
    private double waveShown = Double.NaN;

    // Ticks since the projectile was created.
    private long age() {
        return this.level().getGameTime() - this.entityData.get(DATA_BIRTH_TIME);
    }

    private boolean isOrbiting(long age) {
        return age < this.entityData.get(DATA_ORBIT_TICKS);
    }

    // The anchor entity, if it is still in the world.
    private @Nullable Entity anchorEntity() {
        Entity anchor = this.level().getEntity(this.entityData.get(DATA_ANCHOR_ID));
        return anchor == null || anchor.isRemoved() ? null : anchor;
    }

    // Where the anchor was when the projectile was launched.
    private Vec3 anchorPosition() {
        BlockPos block = this.entityData.get(DATA_ANCHOR_BLOCK);
        Vector3fc offset = this.entityData.get(DATA_ANCHOR_OFFSET);
        return new Vec3(block.getX() + offset.x(), block.getY() + offset.y(), block.getZ() + offset.z());
    }

    // Point a boomerang returns to: the middle of its anchor entity, or the anchor's position.
    private Vec3 returnPoint() {
        Entity anchor = anchorEntity();
        return anchor != null ? anchor.getBoundingBox().getCenter() : anchorPosition();
    }

    // Turns the velocity: back towards the caster once a boomerang returns, or else towards the
    // homing target, if there is one.
    private Vec3 steer(Vec3 velocity, long age) {
        float boomerang = this.entityData.get(DATA_BOOMERANG_DEGREES);
        if (boomerang > 0F && age >= TrajectoryStats.BOOMERANG_DELAY_SECONDS * SharedConstants.TICKS_PER_SECOND) {
            return TrajectoryMath.rotateTowards(velocity, returnPoint().subtract(this.position()), boomerang);
        }

        float homing = this.entityData.get(DATA_HOMING_DEGREES);
        if (homing > 0F) {
            Entity target = homingTarget(velocity, age);
            if (target != null) {
                Vec3 towards = target.getBoundingBox().getCenter().subtract(this.position());
                return TrajectoryMath.rotateTowards(velocity, towards, homing);
            }
        }
        return velocity;
    }

    // The wave's part of this tick's movement: from the offset already shown to the offset at the
    // end of this tick. Vanilla scales the movement by the inertia before moving, so the step is
    // divided by it to land exactly on that offset.
    private Vec3 waveStep(Vec3 velocity, long age) {
        float amplitude = this.entityData.get(DATA_WAVE_AMPLITUDE);
        if (amplitude <= 0F) return Vec3.ZERO;

        if (Double.isNaN(waveShown)) {
            waveShown = this.level().isClientSide()
                    ? TrajectoryMath.waveOffset(amplitude, age, TrajectoryStats.WAVE_PERIOD_TICKS) : 0.0;
        }
        double next = TrajectoryMath.waveOffset(amplitude, age + 1, TrajectoryStats.WAVE_PERIOD_TICKS);
        double change = next - waveShown;
        waveShown = next;
        return TrajectoryMath.sideways(velocity).scale(change / inertia());
    }

    // Angle around the anchor at the given age: the orbit is flown at the projectile's own speed,
    // accelerating like it does in flight.
    private double orbitAngle(long age) {
        double distance = TrajectoryMath.distanceFlown(this.entityData.get(DATA_LAUNCH_SPEED),
                this.entityData.get(DATA_ACCELERATION), this.entityData.get(DATA_TOP_SPEED), age);
        return this.entityData.get(DATA_ORBIT_START_ANGLE) + distance / TrajectoryStats.ORBIT_RADIUS;
    }

    // Where the projectile is at the given age of its orbit, around wherever the anchor is now. The
    // wave sways it in and out of the circle.
    private Vec3 orbitPosition(long age) {
        Entity anchor = anchorEntity();
        Vec3 center = (anchor != null ? anchor.position() : anchorPosition())
                .add(0, this.entityData.get(DATA_ORBIT_HEIGHT), 0);
        double radius = TrajectoryStats.ORBIT_RADIUS + TrajectoryMath.waveOffset(
                this.entityData.get(DATA_WAVE_AMPLITUDE), age, TrajectoryStats.WAVE_PERIOD_TICKS);
        double angle = orbitAngle(age);
        return center.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
    }

    // Velocity along the orbit's tangent at the given age, at the projectile's speed then.
    private Vec3 orbitTangent(long age) {
        double angle = orbitAngle(age);
        double speed = TrajectoryMath.speedAfter(this.entityData.get(DATA_LAUNCH_SPEED),
                this.entityData.get(DATA_ACCELERATION), this.entityData.get(DATA_TOP_SPEED), age);
        return new Vec3(-Math.sin(angle), 0, Math.cos(angle)).scale(speed);
    }


    //> HOMING
    // Server-side choice of the homing target, synched to the client only when it changes.

    // Age of the last search for a target; the first search happens on the first tick.
    private long lastHomingSearch = -TrajectoryStats.HOMING_SEARCH_INTERVAL_TICKS;

    // The current target. The server keeps it while it stays valid, and otherwise searches again,
    // at most once every search interval. The client follows the server's choice.
    private @Nullable Entity homingTarget(Vec3 velocity, long age) {
        Entity current = this.level().getEntity(this.entityData.get(DATA_HOMING_TARGET));
        if (this.level().isClientSide()) {
            return current != null && current.isAlive() ? current : null;
        }
        if (isValidTarget(current)) return current;

        LivingEntity found = null;
        if (age - lastHomingSearch >= TrajectoryStats.HOMING_SEARCH_INTERVAL_TICKS) {
            lastHomingSearch = age;
            found = findHomingTarget(velocity);
        }
        this.entityData.set(DATA_HOMING_TARGET, found == null ? NO_ENTITY : found.getId());
        return found;
    }

    // The nearest valid target within the cone ahead of the projectile.
    private @Nullable LivingEntity findHomingTarget(Vec3 velocity) {
        return this.level().getEntitiesOfClass(LivingEntity.class,
                        this.getBoundingBox().inflate(TrajectoryStats.HOMING_RANGE),
                        entity -> isValidTarget(entity) && TrajectoryMath.isWithinCone(velocity,
                                entity.getBoundingBox().getCenter().subtract(this.position()),
                                TrajectoryStats.HOMING_CONE_HALF_ANGLE_DEGREES))
                .stream()
                .min(Comparator.comparingDouble(this::distanceToSqr))
                .orElse(null);
    }

    // A living entity within range that matches any of the homing kinds.
    private boolean isValidTarget(@Nullable Entity entity) {
        return entity instanceof LivingEntity living && living.isAlive()
                && this.distanceToSqr(living) <= TrajectoryStats.HOMING_RANGE * TrajectoryStats.HOMING_RANGE
                && stats.trajectory().homingTargets().stream().anyMatch(kind -> matches(kind, living));
    }

    // Whether the entity is of the given kind. Every kind but CASTER leaves out the owner.
    private boolean matches(HomingTarget kind, LivingEntity entity) {
        if (kind == HomingTarget.CASTER) return entity == anchorEntity();
        if (entity == this.getOwner()) return false;

        return switch (kind) {
            case UNDEAD -> entity.is(EntityTypeTags.UNDEAD);
            case PLAYERS -> entity instanceof Player player && !player.isSpectator();
            case ANIMALS -> entity instanceof Animal;
            case ALL -> !(entity instanceof ArmorStand) && entity.isAttackable() && !entity.isSpectator();
            case ARMOR_STANDS -> entity instanceof ArmorStand;
            case CASTER -> throw new IllegalStateException("CASTER is handled above");
        };
    }

    // Id of the current homing target, or -1 if it has none. Read by the game tests.
    public int getHomingTargetId() {
        return this.entityData.get(DATA_HOMING_TARGET);
    }


    //> TICK
    // Trajectory and acceleration on both sides, then the server-side countdown to expiry, using
    // the vanilla tick counter.

    // Sets this tick's movement and lets vanilla fly it (gravity, drag, hits). While orbiting, the
    // movement is whatever reaches the next point of the orbit; after it, the projectile leaves
    // along the tangent once. Otherwise it accelerates, steers, and sways with the wave, whose part
    // is taken out again after the move, so only the advance carries over to the next tick.
    // Finally it expires in its advance direction once it has lived its lifetime.
    @Override
    public void tick() {
        long age = age();
        Vec3 wave = Vec3.ZERO;
        if (isOrbiting(age)) {
            advance = orbitTangent(age + 1);
            this.setDeltaMovement(orbitPosition(age + 1).subtract(this.position()));
        } else {
            Vec3 velocity = this.getDeltaMovement();
            if (this.entityData.get(DATA_ORBIT_TICKS) > 0 && !leftOrbit) {
                velocity = orbitTangent(age);
                leftOrbit = true;
            }
            advance = steer(accelerate(velocity), age);
            wave = waveStep(advance, age);
            this.setDeltaMovement(advance.add(wave));
        }

        super.tick();
        if (this.isRemoved()) return;

        if (!wave.equals(Vec3.ZERO)) {
            this.setDeltaMovement(this.getDeltaMovement().subtract(wave.scale(inertia())));
        }
        if (this.level().isClientSide()) return;

        if (this.tickCount >= stats.lifetimeSeconds() * SharedConstants.TICKS_PER_SECOND) {
            expire(this.position(), advance, null);
        }
    }


    //> HITS
    // Server-side effects of hitting an entity or a block.

    // How far from a hit block's face a payload starts, so it is not born inside the block.
    private static final double BLOCK_FACE_OFFSET = 0.05;

    // Damages the target, attributed to the caster, sets it on fire and gives it the potion effects
    // if the stats say so. The target's invulnerability after a hit is skipped, so every spell
    // projectile counts, even several in the same tick (Shotgun's pellets). With no damage it is
    // not hurt at all: no hit animation and no push.
    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (this.level().isClientSide()) return;

        Entity target = result.getEntity();
        if (stats.damage() > 0F) {
            target.invulnerableTime = 0;
            target.hurt(this.damageSources().thrown(this, this.getOwner()), stats.damage());
        }
        if (stats.fireSeconds() > 0F) {
            target.igniteForSeconds(stats.fireSeconds());
        }
        MinecraftSpellWorld.givePotions(target, stats.potions(), this.getOwner());
    }

    // Any hit expires the projectile. Against an entity the payload keeps the projectile's advance
    // direction; against a block it bounces off the face that was hit.
    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (this.level().isClientSide() || this.isRemoved()) return;

        if (result instanceof BlockHitResult blockHit) {
            Vec3 normal = blockHit.getDirection().getUnitVec3();
            expire(result.getLocation().add(normal.scale(BLOCK_FACE_OFFSET)), reflect(advance, normal),
                    blockHit.getBlockPos());
        } else {
            expire(result.getLocation(), advance, null);
        }
    }

    // Mirrors a direction off a surface with the given unit normal.
    private static Vec3 reflect(Vec3 direction, Vec3 normal) {
        return direction.subtract(normal.scale(2 * direction.dot(normal)));
    }


    //> EXPIRY
    // The single way the projectile ends, whatever the reason.

    // Casts the payload from the given position and direction, then removes the projectile. The
    // block it hit, if any, goes to the payload too (Break block). A projectile with no speed has
    // no direction of its own, so its rotation is used instead.
    private void expire(Vec3 position, Vec3 direction, @Nullable BlockPos hitBlock) {
        Vec3 aim = direction.lengthSqr() > 0 ? direction : this.getLookAngle();
        payload.ifPresent(p -> castPayload(p, position, aim, hitBlock));
        this.discard();
    }

    // Casts the payload with this projectile as the caster and sends its trace to the owner, if
    // the owner has the trace enabled.
    private void castPayload(SpellPayload payload, Vec3 position, Vec3 direction, @Nullable BlockPos hitBlock) {
        ExecutionContext ctx = payload.createContext(
                MinecraftSpellWorld.atExpiry(this.level(), this, this.getOwner(), position, direction, hitBlock),
                this.level().getGameTime());
        CastResult result = SpellEngine.cast(ctx);

        if (this.getOwner() instanceof ServerPlayer player) {
            SpellTrace.sendIfTracing(player, "Payload: " + result, ctx.getTrace());
        }
    }
}
