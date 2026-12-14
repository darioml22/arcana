package com.arcana.mod.card;

import java.util.Objects;
import java.util.function.Consumer;

import com.arcana.mod.engine.ExecutionContext;

import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

// Base class for every card. A card is both an item (its in-world representation) and an
// instruction the SpellEngine can execute. Subclasses only differ in what execute() does, and the
// behaviour of each concrete card is passed in as a lambda (see ModCards).
public abstract class Card extends Item {

    //> CARD TYPE
    // The three card categories, each with the colour used for it in tooltips and chat.

    public enum Type {
        EFFECT(ChatFormatting.AQUA),
        LOGIC(ChatFormatting.RED),
        MOD(ChatFormatting.GREEN);

        private final ChatFormatting color;

        Type(ChatFormatting color) { this.color = color; }

        public ChatFormatting color() { return color; }
    }


    //> METADATA
    // Data shared by every card, fixed at registration. textureIndex is stored but not read yet.
    // delays are what the card adds to the cooldown of the wand that reads it (see CardDelays).

    private final Type cardType;
    private final String cardName;
    private final String cardDescription;
    private final int textureIndex;
    private final float manaCost;
    private final CardDelays delays;

    public Card(
            Item.Properties properties,
            Type cardType,
            String cardName,
            String cardDescription,
            int textureIndex,
            float manaCost,
            CardDelays delays
    ) {
        super(properties);
        this.cardType = cardType;
        this.cardName = cardName;
        this.cardDescription = cardDescription;
        this.textureIndex = textureIndex;
        this.manaCost = manaCost;
        this.delays = Objects.requireNonNull(delays);
    }

    public Type getCardType() { return cardType; }

    public String getCardName() { return cardName; }

    public String getDescription() { return cardDescription; }

    public int getTextureIndex() { return textureIndex; }

    public float getManaCost() { return manaCost; }

    public CardDelays getDelays() { return delays; }


    //> EXECUTION
    // The single entry point the engine calls when it reads this card.

    // Runs this card against the given context. The engine has already added this card's
    // mana cost to the context's pending cost (and checked it can be paid) before calling this.
    //
    // Returns false if the wand should fail, true otherwise
    public abstract boolean execute(ExecutionContext context);


    //> TOOLTIP
    // Hover text shared by every card: category, description, mana cost and, if any, its delays.

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context,
            TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal(cardType.name().charAt(0) + cardType.name().substring(1).toLowerCase() + " card")
                .withStyle(cardType.color()));
        tooltip.accept(Component.literal(cardDescription).withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.literal("Mana cost: " + formatMana(manaCost)).withStyle(ChatFormatting.BLUE));
        if (!delays.isNone()) {
            tooltip.accept(Component.literal("Cast delay: " + formatDelay(delays.castDelayTicks())
                    + "  Recharge: " + formatDelay(delays.rechargeTicks())).withStyle(ChatFormatting.GRAY));
        }
    }

    // Formats a mana value without decimals when it is a whole number ("5" instead of "5.0").
    public static String formatMana(float mana) {
        return mana == Math.floor(mana) ? String.valueOf((int) mana) : String.format("%.1f", mana);
    }

    // Formats a delay in ticks as signed seconds ("+0.15s", "-0.50s").
    public static String formatDelay(int ticks) {
        return String.format("%+.2fs", (float) ticks / SharedConstants.TICKS_PER_SECOND);
    }
}
