package com.arcana.mod.entity;

import org.jspecify.annotations.Nullable;

import com.arcana.mod.effectstats.SummonStats;
import com.arcana.mod.engine.CastResult;
import com.arcana.mod.engine.WandMirror;
import com.arcana.mod.interaction.MinecraftSpellWorld;
import com.arcana.mod.registry.ModEntities;
import com.arcana.mod.wand.SpellTrace;
import com.arcana.mod.wand.TurretWand;

import net.minecraft.SharedConstants;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

// Turret summoned by the Summon card through MinecraftSpellWorld, so it is part of the interaction
// module. It floats where it was summoned, facing a fixed direction, and casts the block captured
// after Summon with its own wand (TurretWand) whenever that wand's cooldown allows, for
// SummonStats.LIFETIME_SECONDS or until its wand fails. It cannot be hurt, pushed, targeted or hit
// by projectiles. While it lives, the wand that summoned it is locked. Drawn as a pink vex.
public class Turret extends LivingEntity {

    //> CREATION
    // Constructors and placement. Only the server has the wand, the summoner and the owner.

    private @Nullable TurretWand wand;
    // The wand that summoned the turret, locked while the turret lives
    private @Nullable WandMirror summoner;
    // The entity damage is attributed to (the player who cast the first Summon)
    private @Nullable Entity owner;
    private long expiryTick;

    public Turret(EntityType<? extends Turret> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.setInvulnerable(true);
    }

    // A turret of the registered type that casts with the given wand until the given game time,
    // not yet positioned nor added.
    public Turret(Level level, TurretWand wand, WandMirror summoner, @Nullable Entity owner, long expiryTick) {
        this(ModEntities.TURRET.get(), level);
        this.wand = wand;
        this.summoner = summoner;
        this.owner = owner;
        this.expiryTick = expiryTick;
    }

    // Attributes every living entity needs, registered with the entity type.
    public static AttributeSupplier.Builder createAttributes() {
        return LivingEntity.createLivingAttributes();
    }

    // Game ticks a turret lives.
    public static int lifetimeTicks() {
        return Math.round(SummonStats.LIFETIME_SECONDS * SharedConstants.TICKS_PER_SECOND);
    }

    // Puts the turret's center at the given point, facing the given direction.
    public void placeAt(Vec3 center, Vec3 facing) {
        float yRot = (float) (Mth.atan2(facing.z, facing.x) * Mth.RAD_TO_DEG) - 90.0F;
        float xRot = (float) -(Mth.atan2(facing.y, facing.horizontalDistance()) * Mth.RAD_TO_DEG);
        this.snapTo(center.x, center.y - this.getBbHeight() / 2, center.z, yRot, xRot);
        this.setYHeadRot(yRot);
        this.setYBodyRot(yRot);
    }

    // The point its spells start from: the center of its body.
    public Vec3 center() {
        return this.getBoundingBox().getCenter();
    }

    @Override
    public HumanoidArm getMainArm() {
        return HumanoidArm.RIGHT;
    }


    //> CASTING
    // Server side: one cast whenever its wand is ready, and the end of its life.

    // Casts with the turret as the caster and sends the trace to the owner, if the owner has the
    // trace enabled. It disappears when its time is over or its wand fails; one created without a
    // wand (by a command) disappears at once.
    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(Vec3.ZERO);
        if (!(this.level() instanceof ServerLevel level) || this.isRemoved()) return;

        long now = level.getGameTime();
        if (wand == null || wand.hasStopped() || now >= expiryTick) {
            this.discard();
            return;
        }
        if (wand.isReadyAt(now)) {
            CastResult result = wand.cast(MinecraftSpellWorld.fromTurret(level, this, owner), now);
            if (owner instanceof ServerPlayer player) {
                SpellTrace.sendIfTracing(player, "Turret: " + result, wand.lastTrace());
            }
            if (wand.hasStopped()) this.discard();
        }
    }

    // However the turret ends, the wand that summoned it is unlocked.
    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (summoner != null) summoner.lockUntil(this.level().getGameTime());
    }


    //> UNTOUCHABLE
    // Nothing hurts, pushes, targets or affects it. Projectiles pass through it because it is not
    // pickable. Only damage that bypasses invulnerability (the void, /kill) removes it.

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurtServer(level, source, amount);
    }

    @Override
    public boolean isPickable() { return false; }

    @Override
    public boolean isPushable() { return false; }

    @Override
    public boolean isAttackable() { return false; }

    @Override
    public boolean ignoreExplosion(Explosion explosion) { return true; }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) { return false; }

    @Override
    public boolean canBeSeenAsEnemy() { return false; }
}
