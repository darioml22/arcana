package com.arcana.mod.card;

import com.arcana.mod.engine.ExecutionContext;

import net.minecraft.world.item.Item;

// Logic cards alter how the wand reads its cards (skipping, jumping, reversing, conditions...).
// Each one provides its own LogicAction, which manipulates the focus through the
// ExecutionContext API.
public class LogicCard extends Card {

    //> ACTION
    // What the card does to the reading of the wand.

    @FunctionalInterface
    public interface LogicAction {
        // Returns false if the wand should fail
        boolean apply(ExecutionContext ctx);
    }


    //> DEFINITION
    // A logic card holds nothing but its action.

    private final LogicAction action;

    public LogicCard(Item.Properties properties, String cardName, String cardDescription,
                     int textureIndex, float manaCost, CardDelays delays, LogicAction action) {
        super(properties, Type.LOGIC, cardName, cardDescription, textureIndex, manaCost, delays);
        this.action = action;
    }


    //> EXECUTION
    // Delegates to the action.

    @Override
    public boolean execute(ExecutionContext context) {
        return action.apply(context);
    }
}
