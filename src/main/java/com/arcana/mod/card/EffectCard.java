package com.arcana.mod.card;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import com.arcana.mod.engine.ExecutionContext;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

// Effect card: the only kind of card that acts on the world. When read, it takes every modifier in
// the stack, keeps the stat changes and tags it supports, pays the pending mana of the spell block
// and fires its EffectAction. Each fired effect uses up one effect credit of the cast.
public class EffectCard extends Card {

    //> ACTION
    // What the effect does in the world, given the stat changes it accepted. Returning false asks for
    // a wand failure, like Card.execute.

    @FunctionalInterface
    public interface EffectAction {
        boolean fire(ExecutionContext ctx, SpellModifier mods);
    }


    //> DEFINITION
    // Fixed at registration: an extra tooltip line, the stats and tags modifiers may apply and the
    // action.

    private final String effectDescription;
    private final Set<SpellStat> supportedStats;
    private final Set<SpellTag> supportedTags;
    private final EffectAction action;

    public EffectCard(Item.Properties properties, String cardName, String cardDescription,
                      int textureIndex, float manaCost, CardDelays delays, String effectDescription,
                      Set<SpellStat> supportedStats, Set<SpellTag> supportedTags, EffectAction action) {
        super(properties, Type.EFFECT, cardName, cardDescription, textureIndex, manaCost, delays);
        this.effectDescription = effectDescription;
        this.supportedStats = Set.copyOf(supportedStats);
        this.supportedTags = Set.copyOf(supportedTags);
        this.action = action;
    }

    public boolean supports(SpellStat stat) {
        return supportedStats.contains(stat);
    }

    public boolean supports(SpellTag tag) {
        return supportedTags.contains(tag);
    }

    public String getEffectDescription() { return effectDescription; }


    //> EXECUTION
    // Closes the spell block: modifiers, mana and the effect itself.

    // Consumes every modifier in the stack, pays the accumulated mana of the spell block
    // and fires the effect. Unsupported stat changes and tags are discarded, but the mana of their
    // cards is still paid. The effect's own result is returned, so an effect can make the wand fail.
    // With no effect credits left it reports a failure; the engine stops before that can happen, so
    // it is only a safeguard.
    @Override
    public boolean execute(ExecutionContext context) {
        if (context.getEffectCredits() <= 0) {
            return false;
        }

        List<ModCard> modifiers = context.drainModifiers();
        SpellModifier mods = new SpellModifier();
        for (ModCard mod : modifiers) {
            for (StatChange change : mod.getChanges()) {
                if (supports(change.stat())) {
                    mods.add(change);
                }
            }
            for (SpellTag tag : mod.getTags()) {
                if (supports(tag)) {
                    mods.addTag(tag);
                }
            }
        }

        float paid = context.payPendingManaCost();
        context.consumeEffectCredit();
        context.trace("  -> " + getCardName() + " fires"
                + (modifiers.isEmpty() ? "" : " with " + modifiers.stream().map(Card::getCardName).collect(Collectors.joining(", ")))
                + ", paying " + formatMana(paid) + " mana");

        return action.fire(context, mods);
    }


    //> TOOLTIP
    // Adds the effect description below the common card tooltip.

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context,
            TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        tooltip.accept(Component.literal(effectDescription).withStyle(ChatFormatting.DARK_GRAY));
    }
}
