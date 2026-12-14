package com.arcana.mod.item;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.arcana.mod.card.Card;
import com.arcana.mod.engine.CastResult;
import com.arcana.mod.engine.ExecutionContext;
import com.arcana.mod.engine.SpellEngine;
import com.arcana.mod.interaction.MinecraftSpellWorld;
import com.arcana.mod.wand.LiveWandMirror;
import com.arcana.mod.wand.SpellTrace;
import com.arcana.mod.wand.WandCooldown;
import com.arcana.mod.wand.WandData;
import com.arcana.mod.wand.WandMirrors;
import com.arcana.mod.wand.WandState;
import com.arcana.mod.wand.WandStats;

import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

// The wand item. It keeps no state of its own: the loadout, stats and execution state live in the
// stack's data components (see WandData). Casting only happens on the server.
public class WandItem extends Item {

    //> CONSTRUCTION
    // Item properties are set at registration (see Arcanamod).

    public WandItem(Properties properties) {
        super(properties);
    }


    //> CASTING
    // One use of the wand: run the engine, save its state, apply a cooldown and report the result.

    // Volume and pitch of the extinguish sound played when the wand fails.
    private static final float FAILURE_SOUND_VOLUME = 0.6F;
    private static final float FAILURE_SOUND_PITCH = 1.4F;

    // One right click = one SpellEngine.cast(): cards are read from the persisted focus until a
    // spell block fires, the wand reaches its end, or it fails. The resulting focus/mana are saved back.
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }

        WandStats stats = WandData.getStats(stack);
        WandState state = WandData.getState(stack);
        long now = level.getGameTime();
        // Payloads captured in this cast follow the wand through its mirror, which needs an id
        UUID wandId = WandData.ensureId(stack);
        LiveWandMirror mirror = WandMirrors.getOrCreate(wandId, state, stats);

        // A turret summoned by this wand has it: the wand does nothing until the turret ends
        if (mirror.isLockedAt(now)) {
            serverPlayer.sendSystemMessage(lockedLine(mirror.lockedUntil() - now), true);
            return InteractionResult.FAIL;
        }

        ExecutionContext ctx = new ExecutionContext(
                WandData.getLoadout(stack), MinecraftSpellWorld.fromCaster(level, player), mirror,
                stats.maxMana(), state.manaAt(now, stats), state.focus(), state.reversed(), state.loopRechargeTicks());

        CastResult result = SpellEngine.cast(ctx);

        WandData.setState(stack, new WandState(ctx.getFocus(), ctx.isReversed(), ctx.getMana(), now,
                WandCooldown.nextLoopRecharge(result, ctx.getLoopRechargeTicks())));

        // The result's flags and the delays the cards added choose the cooldown (see WandCooldown)
        int cooldown = WandCooldown.cooldown(result, stats, ctx.getCastDelayTicks(), ctx.getLoopRechargeTicks());
        if (cooldown > 0) {
            player.getCooldowns().addCooldown(stack, cooldown);
        }

        if (result.isFailure()) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, FAILURE_SOUND_VOLUME, FAILURE_SOUND_PITCH);
        }

        serverPlayer.sendSystemMessage(statusLine(result, ctx, stats), true);
        SpellTrace.sendIfTracing(serverPlayer, "Cast: " + result, ctx.getTrace());

        return InteractionResult.SUCCESS;
    }

    // Action bar line shown when the wand is locked by a turret, with the seconds left (rounded up).
    private static Component lockedLine(long ticksLeft) {
        long seconds = (ticksLeft + SharedConstants.TICKS_PER_SECOND - 1) / SharedConstants.TICKS_PER_SECOND;
        return Component.literal("Wand controlled by a turret (" + seconds + "s)").withStyle(ChatFormatting.GRAY);
    }

    // Action bar line shown after each use: what happened and the mana left.
    private static Component statusLine(CastResult result, ExecutionContext ctx, WandStats stats) {
        MutableComponent prefix = switch (result) {
            case EMPTY -> Component.literal("This wand has no cards").withStyle(ChatFormatting.GRAY);
            case FAILURE_NO_MANA -> Component.literal("Wand failure: not enough mana").withStyle(ChatFormatting.RED);
            case FAILURE_EXECUTION_LIMIT -> Component.literal("Wand failure: endless loop").withStyle(ChatFormatting.RED);
            case FAILURE_CARD -> Component.literal("Wand failure").withStyle(ChatFormatting.RED);
            case END_OF_WAND -> Component.literal("Recharging").withStyle(ChatFormatting.YELLOW);
            case CAST_END_OF_WAND -> Component.literal("Cast, recharging").withStyle(ChatFormatting.LIGHT_PURPLE);
            case CAST -> Component.literal("Cast").withStyle(ChatFormatting.LIGHT_PURPLE);
        };
        return prefix.append(Component.literal("  Mana " + Card.formatMana((float) Math.floor(ctx.getMana()))
                + "/" + Card.formatMana(stats.maxMana())).withStyle(ChatFormatting.AQUA));
    }


    //> ANIMATION
    // Client-side hand animation.

    // Changing the wand state on every cast must not replay the "re-equip" animation.
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }


    //> TOOLTIP
    // Stats, mana and slots of the wand. describeSlots() is also used by /arcana inspect.

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context,
            TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        WandStats stats = WandData.getStats(stack);
        WandState state = WandData.getState(stack);
        Level level = context.level();
        // Without a level regeneration can't be computed, so the stored value is shown
        float mana = state.manaAt(level != null ? level.getGameTime() : state.lastUpdateTick(), stats);

        tooltip.accept(Component.literal("Mana: " + Card.formatMana((float) Math.floor(mana)) + "/" + Card.formatMana(stats.maxMana())
                + " (+" + Card.formatMana(stats.manaRegen()) + "/s)").withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.literal("Cast delay: " + seconds(stats.castDelay()) + "  Recharge: " + seconds(stats.rechargeTime()))
                .withStyle(ChatFormatting.GRAY));

        List<String> ids = WandData.getCardIds(stack);
        tooltip.accept(Component.literal("Cards (" + ids.stream().filter(s -> !s.isBlank()).count() + "/" + stats.capacity() + "):")
                .withStyle(ChatFormatting.GRAY));
        for (Component line : describeSlots(stack)) {
            tooltip.accept(line);
        }
    }

    // One line per slot (padded to capacity), marking the focused slot and the reading direction.
    public static List<Component> describeSlots(ItemStack stack) {
        WandStats stats = WandData.getStats(stack);
        WandState state = WandData.getState(stack);
        List<String> ids = WandData.getCardIds(stack);
        int slots = Math.max(stats.capacity(), ids.size());

        List<Component> lines = new ArrayList<>();
        for (int i = 0; i < slots; i++) {
            String id = i < ids.size() ? ids.get(i) : WandData.EMPTY_SLOT;
            Card card = WandData.cardFromId(id);
            String marker = i == state.focus() ? (state.reversed() ? " < " : " > ") : "   ";

            MutableComponent line = Component.literal(marker + (i + 1) + ". ").withStyle(ChatFormatting.DARK_PURPLE);
            if (card != null) {
                line.append(Component.literal(card.getCardName()).withStyle(card.getCardType().color()));
            } else if (id.isBlank()) {
                line.append(Component.literal("[empty]").withStyle(ChatFormatting.DARK_GRAY));
            } else {
                line.append(Component.literal("[unknown: " + id + "]").withStyle(ChatFormatting.DARK_RED));
            }
            lines.add(line);
        }
        return lines;
    }

    // Formats a duration in ticks as seconds, e.g. 30 -> "1.50s".
    private static String seconds(int ticks) {
        return String.format("%.2fs", (float) ticks / SharedConstants.TICKS_PER_SECOND);
    }
}
