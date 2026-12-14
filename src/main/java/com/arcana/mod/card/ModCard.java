package com.arcana.mod.card;

import java.util.List;
import java.util.Set;

import com.arcana.mod.engine.ExecutionContext;

import net.minecraft.world.item.Item;

// Modifier card: stat changes and tags that the next effect card applies. Which of them take
// effect depends on the stats and tags that effect supports.
public class ModCard extends Card {

    //> DEFINITION
    // The stat changes and tags this modifier applies, fixed at registration.

    private final List<StatChange> changes;
    private final Set<SpellTag> tags;

    public ModCard(Item.Properties properties, String cardName, String cardDescription,
                   int textureIndex, float manaCost, CardDelays delays, List<StatChange> changes) {
        this(properties, cardName, cardDescription, textureIndex, manaCost, delays, changes, Set.of());
    }

    public ModCard(Item.Properties properties, String cardName, String cardDescription,
                   int textureIndex, float manaCost, CardDelays delays, List<StatChange> changes, Set<SpellTag> tags) {
        super(properties, Type.MOD, cardName, cardDescription, textureIndex, manaCost, delays);
        this.changes = List.copyOf(changes);
        this.tags = Set.copyOf(tags);
    }

    public List<StatChange> getChanges() { return changes; }

    public Set<SpellTag> getTags() { return tags; }


    //> EXECUTION
    // Being pushed onto the modifier stack is all a modifier does when read.

    // Modifiers never act on their own: they wait in the stack for the next effect card.
    @Override
    public boolean execute(ExecutionContext context) {
        context.pushModifier(this);
        return true;
    }
}
