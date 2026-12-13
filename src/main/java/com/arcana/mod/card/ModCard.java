package com.arcana.mod.card;

import java.util.List;

import com.arcana.mod.engine.ExecutionContext;

import net.minecraft.world.item.Item;

// Modifier card: a list of stat changes that the next effect card applies. Which of them take
// effect depends on the stats that effect supports.
public class ModCard extends Card {

    //> DEFINITION
    // The stat changes this modifier applies, fixed at registration.

    private final List<StatChange> changes;

    public ModCard(Item.Properties properties, String cardName, String cardDescription,
                   int textureIndex, float manaCost, List<StatChange> changes) {
        super(properties, Type.MOD, cardName, cardDescription, textureIndex, manaCost);
        this.changes = List.copyOf(changes);
    }

    public List<StatChange> getChanges() { return changes; }


    //> EXECUTION
    // Being pushed onto the modifier stack is all a modifier does when read.

    // Modifiers never act on their own: they wait in the stack for the next effect card.
    @Override
    public boolean execute(ExecutionContext context) {
        context.pushModifier(this);
        return true;
    }
}
