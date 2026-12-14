package com.arcana.mod.wand;

import java.util.List;

import com.arcana.mod.card.Card;
import com.arcana.mod.engine.CastResult;
import com.arcana.mod.engine.ExecutionContext;
import com.arcana.mod.engine.SpellEngine;
import com.arcana.mod.engine.SpellPayload;
import com.arcana.mod.engine.WandMirror;
import com.arcana.mod.interaction.SpellWorld;

// The wand a turret casts with: a copy of the summoning wand, independent from it, that holds only
// the block captured after Summon. Every cast reads that block from its start with the turret's own
// mana, which regenerates lazily with the copied stats, and counts as the end of a loop, so the
// turret fires at the pace of the wand's recharge plus the delays of its cards. It stops at its
// first failure. It is also the mirror of its own casts, so a turret that summons another one
// locks itself. Free of the Minecraft world, so the game tests run it with a recording world.
public final class TurretWand implements WandMirror {

    //> CREATION
    // The copied block and stats, and the state that changes with each cast.

    private final List<Card> slots;
    private final int startFocus;
    private final boolean startReversed;
    private final WandStats stats;
    // Only its mana and the tick it was stored are used: every cast starts at the block
    private WandState state;
    private long nextCastTick;
    private boolean stopped = false;
    // Set when the turret summons another one: it does not cast while that one lives
    private long lockedUntil = Long.MIN_VALUE;
    private List<String> lastTrace = List.of();

    private TurretWand(SpellPayload payload, WandStats stats, float mana, long gameTime) {
        this.slots = payload.slots();
        this.startFocus = payload.focus();
        this.startReversed = payload.reversed();
        this.stats = stats;
        this.state = new WandState(startFocus, startReversed, Math.min(mana, stats.maxMana()), gameTime, 0);
        this.nextCastTick = gameTime;
    }

    // A copy of the payload's wand that casts the payload's block, starting with the given mana at
    // the given game time, ready to cast right away.
    public static TurretWand of(SpellPayload payload, float mana, long gameTime) {
        WandMirror wand = payload.wand();
        WandStats stats = new WandStats(payload.slots().size(), payload.maxMana(), wand.manaRegenPerSecond(),
                wand.castDelayTicks(), wand.rechargeTicks());
        return new TurretWand(payload, stats, mana, gameTime);
    }


    //> CASTING
    // One cast whenever the cooldown of the previous one is over, until a failure.

    // Whether the turret may cast at the given game time: it has not failed, is not locked by a
    // turret it summoned, and its cooldown is over.
    public boolean isReadyAt(long gameTime) {
        return !stopped && !isLockedAt(gameTime) && gameTime >= nextCastTick;
    }

    public boolean hasStopped() { return stopped; }

    // Casts the block once in the given world and schedules the next cast. Since the block is the
    // whole wand, a cast that fires is the end of a loop: the cooldown is the longest of the cast
    // delay and the recharge. A failure stops the turret.
    public CastResult cast(SpellWorld world, long gameTime) {
        if (!isReadyAt(gameTime)) {
            throw new IllegalStateException("The turret is not ready to cast at game time " + gameTime);
        }

        ExecutionContext ctx = new ExecutionContext(slots, world, this, stats.maxMana(), state.manaAt(gameTime, stats),
                startFocus, startReversed, 0);
        CastResult result = SpellEngine.cast(ctx);

        state = new WandState(startFocus, startReversed, ctx.getMana(), gameTime, 0);
        CastResult loopResult = result == CastResult.CAST ? CastResult.CAST_END_OF_WAND : result;
        nextCastTick = gameTime + WandCooldown.cooldown(loopResult, stats, ctx.getCastDelayTicks(), ctx.getLoopRechargeTicks());
        stopped = result.isFailure();
        lastTrace = List.copyOf(ctx.getTrace());
        return result;
    }

    // Trace of the last cast, for /arcana trace.
    public List<String> lastTrace() { return lastTrace; }


    //> MIRROR
    // The turret's wand as its own payloads and cards see it.

    @Override
    public float manaAt(long gameTime) {
        return state.manaAt(gameTime, stats);
    }

    @Override
    public float manaRegenPerSecond() { return stats.manaRegen(); }

    @Override
    public int castDelayTicks() { return stats.castDelay(); }

    @Override
    public int rechargeTicks() { return stats.rechargeTime(); }

    @Override
    public boolean isLockedAt(long gameTime) {
        return gameTime < lockedUntil;
    }

    @Override
    public void lockUntil(long gameTime) {
        lockedUntil = gameTime;
    }
}
