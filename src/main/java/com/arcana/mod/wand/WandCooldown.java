package com.arcana.mod.wand;

import com.arcana.mod.engine.CastResult;

import net.minecraft.SharedConstants;

// The cooldown a wand gets after a use, from how the cast ended, the wand's stats and the delays
// its cards added. It is apart from WandItem so the game tests can check it without an item.
public final class WandCooldown {

    //> LIMITS
    // Fixed cooldowns and bounds.

    // Cooldown in ticks after using a wand with no cards.
    public static final int EMPTY_WAND_COOLDOWN = 10;
    // Bound, either way, of the recharge the cards of a loop may accumulate: one hour. Only a
    // safety net against absurd loadouts.
    public static final int MAX_LOOP_RECHARGE_TICKS = 60 * 60 * SharedConstants.TICKS_PER_SECOND;

    private WandCooldown() {}


    //> COOLDOWN
    // Totals below 0 count as 0. When the loop ends (or the wand fails) the recharge applies,
    // never shorter than the cast delay; after a spell block, the cast delay.

    // Cooldown in ticks after a use. castDelayTicks are the cast delay the cards of this cast
    // added, and loopRechargeTicks the recharge the cards of the loop added, this cast included.
    public static int cooldown(CastResult result, WandStats stats, int castDelayTicks, int loopRechargeTicks) {
        int castDelay = Math.max(0, stats.castDelay() + castDelayTicks);
        if (result.triggersRecharge()) {
            int recharge = Math.max(0, stats.rechargeTime() + clampLoopRecharge(loopRechargeTicks));
            return Math.max(castDelay, recharge);
        }
        if (result.fired()) {
            return castDelay;
        }
        return EMPTY_WAND_COOLDOWN;
    }

    // Recharge to keep on the wand for the rest of the loop: none once the loop ended.
    public static int nextLoopRecharge(CastResult result, int loopRechargeTicks) {
        return result.triggersRecharge() ? 0 : clampLoopRecharge(loopRechargeTicks);
    }

    private static int clampLoopRecharge(int loopRechargeTicks) {
        return Math.clamp(loopRechargeTicks, -MAX_LOOP_RECHARGE_TICKS, MAX_LOOP_RECHARGE_TICKS);
    }
}
